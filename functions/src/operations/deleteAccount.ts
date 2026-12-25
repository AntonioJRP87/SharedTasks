import type { Auth } from "firebase-admin/auth";
import { FieldPath, type DocumentData, type Firestore, Timestamp } from "firebase-admin/firestore";
import type { Clock } from "../core/clock";
import { hashCode } from "../core/codes";
import { deleteTree } from "../core/bulk";
import { copyTasks } from "../core/copy";
import { flip } from "../core/flip";
import { acquireAll, householdKey, release, userKey } from "../core/locks";
import { type Result, busy, done } from "../core/results";

/** What replaces the person who left in what is kept (`PersonId.REMOVED` of the domain). */
const REMOVED = "removed";

/** The household the partner keeps; named after the request so a retry reuses what was already copied. */
export const keptHouseholdId = (uid: string, requestId: string, partner: string): string =>
  `h_${hashCode(`${uid}__${requestId}__${partner}`)}`;

export type DeletionStep = "switched" | "identity" | "data";

/** Lets a test make something fail at an exact moment of the operation. */
export interface DeleteHooks {
  afterLocks?: () => Promise<void>;
  before?: () => Promise<void>;
  after?: (step: DeletionStep) => Promise<void>;
}

const membersOf = async (db: Firestore, householdId: string): Promise<string[]> =>
  ((await db.doc(`households/${householdId}`).get()).data()?.members as string[] | undefined) ?? [];

/** What the partner keeps: their own tasks and a copy of those of both with them as the only responsible, without the person who left. */
const keptBy = (partner: string, leaving: string) => (task: DocumentData): DocumentData | null => {
  const clean = (value: unknown) => (value === leaving ? REMOVED : value);
  if (task.responsible !== partner && task.responsible !== "BOTH") return null;
  return { ...task, responsible: partner, createdBy: clean(task.createdBy), doneBy: clean(task.doneBy) };
};
const cleanActivity = (leaving: string) => (entry: DocumentData): DocumentData => ({
  ...entry,
  by: entry.by === leaving ? REMOVED : entry.by,
  detail: entry.detail === leaving ? null : entry.detail,
});
const withoutNoticesTo = (leaving: string) => (notice: DocumentData): DocumentData | null => (notice.person === leaving ? null : notice);

/**
 * Deletes the account. The partner is made safe first (a new household with their tasks and a copy of those of both,
 * with nothing that identifies the person who left), in one switch that also takes away the person's access and leaves
 * a tombstone. From there on what is left can be repeated without risk, so a failure is finished by the retry or by the
 * hourly cleanup (FR-33). The recent login is checked by the guard before this runs (FR-25).
 */
export async function deleteAccount(
  db: Firestore,
  auth: Auth,
  clock: Clock,
  uid: string,
  requestId: string,
  hooks: DeleteHooks = {},
): Promise<Result> {
  if ((await db.doc(`pendingDeletions/${uid}`).get()).exists) {
    await finishDeletion(db, auth, uid, hooks);
    return done();
  }

  const oldId = (await db.doc(`memberships/${uid}`).get()).data()?.householdId as string | undefined;
  const partner = oldId ? (await membersOf(db, oldId)).find((member) => member !== uid) : undefined;

  const holder = `${uid}__${requestId}`;
  const keys = [userKey(uid)];
  if (partner) keys.push(userKey(partner));
  if (oldId) keys.push(householdKey(oldId));
  // The household being built is locked too: the hourly cleanup must not take it for an orphan (FR-39, FR-40).
  if (partner) keys.push(householdKey(keptHouseholdId(uid, requestId, partner)));
  if (!(await acquireAll(db, clock, keys, holder))) return busy();

  try {
    await hooks.afterLocks?.();
    // Re-read under the locks: the pair may have changed while waiting.
    const lockedId = (await db.doc(`memberships/${uid}`).get()).data()?.householdId as string | undefined;
    const lockedPartner = lockedId ? (await membersOf(db, lockedId)).find((member) => member !== uid) : undefined;
    if (lockedId !== oldId || lockedPartner !== partner) return busy();

    await hooks.before?.();

    const tombstone = { path: `pendingDeletions/${uid}`, data: { requestId, startedAt: Timestamp.fromDate(clock.now()), householdId: oldId ?? null } };
    let switched = true;
    if (!oldId) {
      await db.doc(tombstone.path).set(tombstone.data);
    } else if (!partner) {
      switched = await flip(db, clock, {
        expectPointers: [{ uid, householdId: oldId }],
        expectExisting: [],
        newPointers: [],
        newHouseholds: [],
        deleteDocs: [`memberships/${uid}`],
        createDocs: [tombstone],
        retireHouseholds: [oldId],
      });
    } else {
      const newId = keptHouseholdId(uid, requestId, partner);
      await copyTasks(db, newId, [{
        householdId: oldId,
        tag: partner,
        transformTask: keptBy(partner, uid),
        transformActivity: cleanActivity(uid),
        transformNotice: withoutNoticesTo(uid),
      }]);
      switched = await flip(db, clock, {
        expectPointers: [{ uid, householdId: oldId }, { uid: partner, householdId: oldId }],
        expectExisting: [],
        newPointers: [{ uid: partner, householdId: newId }],
        newHouseholds: [{ householdId: newId, members: [partner] }],
        deleteDocs: [`memberships/${uid}`],
        createDocs: [tombstone],
        retireHouseholds: [oldId],
      });
    }
    if (!switched) return busy();
    await hooks.after?.("switched");

    await finishDeletion(db, auth, uid, hooks);
    return done();
  } finally {
    await release(db, keys, holder);
  }
}

/**
 * The part of the deletion that can be repeated: the identity, then her data, then the tombstone. It never deletes a
 * household somebody still points to. Used by the retry and by the hourly cleanup.
 */
export async function finishDeletion(db: Firestore, auth: Auth, uid: string, hooks: DeleteHooks = {}): Promise<void> {
  const tombstone = db.doc(`pendingDeletions/${uid}`);
  const snap = await tombstone.get();
  if (!snap.exists) return;
  const tombstoneHousehold = snap.data()!.householdId as string | null;

  try {
    await auth.deleteUser(uid);
  } catch (error) {
    if ((error as { code?: string }).code !== "auth/user-not-found") throw error;
  }
  await hooks.after?.("identity");

  await deleteTree(db, db.doc(`users/${uid}`));
  const invites = await db.collection("invites").where("ownerUid", "==", uid).get();
  await Promise.all(invites.docs.map((doc) => doc.ref.delete()));
  await db.doc(`attempts_accounts/${uid}`).delete();
  const operations = await db
    .collection("operations")
    .where(FieldPath.documentId(), ">=", `${uid}__`)
    .where(FieldPath.documentId(), "<", `${uid}__\uf8ff`)
    .get();
  await Promise.all(operations.docs.map((doc) => doc.ref.delete()));

  const homes = new Set((await db.collection("households").where("members", "array-contains", uid).get()).docs.map((d) => d.id));
  if (tombstoneHousehold) homes.add(tombstoneHousehold);
  for (const id of homes) {
    const pointed = await db.collection("memberships").where("householdId", "==", id).limit(1).get();
    if (pointed.empty) await deleteTree(db, db.doc(`households/${id}`));
  }
  await hooks.after?.("data");

  await tombstone.delete();
}
