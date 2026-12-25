import type { Auth } from "firebase-admin/auth";
import { type DocumentReference, type Firestore, Timestamp } from "firebase-admin/firestore";
import type { Clock } from "../core/clock";
import { householdKey, userKey } from "../core/locks";
import { finishDeletion } from "../operations/deleteAccount";

/** How long a deleted task can still be brought back (the undo window of the 005). Its purge starts when it ends. */
export const UNDO_WINDOW_SECONDS = 10;

/** An unpointed household that was not retired is kept this long before it counts as an orphan. */
export const ORPHAN_GRACE_SECONDS = 3600;

/** A block counter is kept this long after its block ended, then it is of no use. */
export const COUNTER_KEEP_SECONDS = 24 * 3600;

const CONCURRENCY = 8;

/** Lets a test make something happen, or fail, at an exact moment of the cleanup. */
export interface CleanupHooks {
  /** Before a deleted task is looked at again to be purged (a person may undo right here). */
  beforeTaskDelete?: (path: string) => Promise<void>;
  /** After the activity and notices of a task are gone and before the task itself is. */
  afterSubcollections?: (path: string) => Promise<void>;
  afterTaskDelete?: (path: string) => Promise<void>;
}

const before = (now: Date, seconds: number) => Timestamp.fromDate(new Date(now.getTime() - seconds * 1000));

/** Runs [work] over [items] a few at a time. Waits for the ones already running if one fails, then raises the first failure. */
async function inChunks<T>(items: T[], work: (item: T) => Promise<void>): Promise<void> {
  for (let i = 0; i < items.length; i += CONCURRENCY) {
    const settled = await Promise.allSettled(items.slice(i, i + CONCURRENCY).map(work));
    const failed = settled.find((s): s is PromiseRejectedResult => s.status === "rejected");
    if (failed) throw failed.reason;
  }
}

/** The lock is read at the moment it matters, not at the start of the run: an operation may have begun since. */
const isLocked = async (db: Firestore, clock: Clock, key: string): Promise<boolean> => {
  const lock = (await db.doc(`locks/${key}`).get()).data();
  return !!lock && (lock.expiresAt as Timestamp).toDate() > clock.now();
};

const isDue = (deletedAt: unknown, now: Date): boolean =>
  deletedAt instanceof Timestamp && deletedAt.toMillis() <= before(now, UNDO_WINDOW_SECONDS).toMillis();

/** FR-38: purge the tasks whose undo window is over. */
async function purgeDeletedTasks(db: Firestore, clock: Clock, hooks: CleanupHooks): Promise<void> {
  const due = await db.collectionGroup("tasks").where("deletedAt", "<=", before(clock.now(), UNDO_WINDOW_SECONDS)).get();
  await inChunks(due.docs, async (doc) => {
    const household = doc.ref.parent.parent;
    if (!household || (await isLocked(db, clock, householdKey(household.id)))) return;
    await purgeTask(db, clock, doc.ref, hooks);
  });
}

/**
 * Deletes the activity and notices first and the task last, in a transaction that checks again that it is still a
 * deleted one. A stop in the middle leaves a deleted task, invisible to people, that the next run finishes; it never
 * leaves a visible task without its history (FR-40).
 */
async function purgeTask(db: Firestore, clock: Clock, ref: DocumentReference, hooks: CleanupHooks): Promise<void> {
  await hooks.beforeTaskDelete?.(ref.path);
  const fresh = await ref.get();
  if (!fresh.exists || !isDue(fresh.data()!.deletedAt, clock.now())) return; // it was undone in the meantime

  await Promise.all([db.recursiveDelete(ref.collection("activity")), db.recursiveDelete(ref.collection("notices"))]);
  await hooks.afterSubcollections?.(ref.path);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (snap.exists && isDue(snap.data()!.deletedAt, clock.now())) tx.delete(ref);
  });
  await hooks.afterTaskDelete?.(ref.path);
}

/** FR-39: invite codes past their 24 hours. The copy shown to its owner stays: an expired code comes back as it is (FR-9). */
async function purgeExpiredInvites(db: Firestore, clock: Clock): Promise<void> {
  const expired = await db.collection("invites").where("expiresAt", "<=", Timestamp.fromDate(clock.now())).get();
  await inChunks(expired.docs, async (doc) => void (await doc.ref.delete()));
}

/**
 * FR-39: households nobody points to. Either retired by an operation, or content left by a switch that never happened
 * (it has no household document), or one that has been unpointed for over an hour. A household an operation is building
 * is locked and is left alone, as is any household somebody points to.
 */
async function purgeOrphanHouseholds(db: Firestore, clock: Clock): Promise<void> {
  const refs = await db.collection("households").listDocuments(); // also lists ids that only have content below them
  await inChunks(refs, async (ref) => {
    if ((await db.collection("memberships").where("householdId", "==", ref.id).limit(1).get()).size > 0) return;
    const data = (await ref.get()).data();
    const createdAt = (data?.createdAt as Timestamp | undefined)?.toMillis();
    const orphan =
      !data || data.retiredAt != null || (createdAt !== undefined && createdAt <= before(clock.now(), ORPHAN_GRACE_SECONDS).toMillis());
    if (!orphan || (await isLocked(db, clock, householdKey(ref.id)))) return;
    await db.recursiveDelete(ref);
  });
}

/** FR-33: account deletions that stopped half way. A deletion that is running right now holds its person's lock. */
async function finishPendingDeletions(db: Firestore, auth: Auth, clock: Clock): Promise<void> {
  const pending = await db.collection("pendingDeletions").get();
  await inChunks(pending.docs, async (doc) => {
    if (await isLocked(db, clock, userKey(doc.id))) return;
    await finishDeletion(db, auth, doc.id);
  });
}

/** Stored results, locks and block counters that are over. */
async function purgeBookkeeping(db: Firestore, clock: Clock): Promise<void> {
  const now = clock.now();
  const stamp = Timestamp.fromDate(now);
  const old = before(now, COUNTER_KEEP_SECONDS);
  const queries = [
    db.collection("operations").where("expiresAt", "<=", stamp),
    db.collection("locks").where("expiresAt", "<=", stamp),
    db.collection("attempts_accounts").where("blockedUntil", "<=", old),
    db.collection("attempts_codes").where("blockedUntil", "<=", old),
  ];
  for (const query of queries) {
    const docs = await query.get();
    await inChunks(docs.docs, async (doc) => void (await doc.ref.delete()));
  }
}

/** FR-39: the visible-task counter of each household, put right when it drifted (the clients keep it with increments). */
async function reconcileCounters(db: Firestore, clock: Clock): Promise<void> {
  const refs = await db.collection("households").listDocuments();
  await inChunks(refs, async (ref) => {
    if (await isLocked(db, clock, householdKey(ref.id))) return;
    await db.runTransaction(async (tx) => {
      const home = await tx.get(ref);
      if (!home.exists || home.data()!.retiredAt != null) return;
      const countRef = ref.collection("meta").doc("count");
      const [tasks, count] = await Promise.all([tx.get(ref.collection("tasks")), tx.get(countRef)]);
      const visible = tasks.docs.filter((task) => task.data().deletedAt == null).length;
      if (!count.exists || count.data()!.visible !== visible) tx.set(countRef, { visible });
    });
  });
}

/**
 * The hourly cleanup (FR-38 to FR-40). Every step can be repeated and picks up where an interrupted run stopped, and a
 * failing step does not stop the others: the failure is raised at the end so the run is reported as failed.
 * It never touches a task that is not deleted, a deleted one still inside its window, or a household with a lock.
 */
export async function cleanup(db: Firestore, auth: Auth, clock: Clock, hooks: CleanupHooks = {}): Promise<void> {
  const steps = [
    () => purgeDeletedTasks(db, clock, hooks),
    () => purgeExpiredInvites(db, clock),
    () => purgeOrphanHouseholds(db, clock),
    () => finishPendingDeletions(db, auth, clock),
    () => purgeBookkeeping(db, clock),
    () => reconcileCounters(db, clock),
  ];
  const failures: unknown[] = [];
  for (const step of steps) {
    try {
      await step();
    } catch (error) {
      failures.push(error);
    }
  }
  if (failures.length > 0) throw failures[0];
}
