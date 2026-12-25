import { type Firestore, Timestamp } from "firebase-admin/firestore";
import { blockedSecondsLeft, isCodeBlocked, recordFailure, resetAccount } from "../core/attempts";
import type { Clock } from "../core/clock";
import { hashCode, isValidAt, normalizeCode } from "../core/codes";
import { copyTasks } from "../core/copy";
import { flip } from "../core/flip";
import { ensureHousehold } from "../core/households";
import { acquireAll, codeKey, householdKey, release, userKey } from "../core/locks";
import { type Result, blocked, busy, done, notPossible, tooLarge } from "../core/results";

export const MAX_TASKS_PER_HOUSEHOLD = 500;

/** Only letters and digits can be a code; anything else is read from a dummy document so the work done is the same. */
const CODE_TEXT = /^[A-Z0-9]{1,64}$/;
const NOTHING = "_none";

/**
 * The household a link makes is named after the request, so a retry reuses what was already copied (FR-33, FR-35).
 * It includes the person, since request ids are only unique per person.
 */
export const linkedHouseholdId = (uid: string, requestId: string): string => `h_${hashCode(`${uid}__${requestId}`)}`;

/** Lets a test make something happen at an exact moment of the operation. */
export interface LinkHooks {
  beforeSwitch?: () => Promise<void>;
}

interface Home {
  members: string[];
  visible: number;
}

async function readHome(db: Firestore, id: string): Promise<Home | null> {
  const [home, count] = await Promise.all([db.doc(`households/${id}`).get(), db.doc(`households/${id}/meta/count`).get()]);
  if (!home.exists) return null;
  return { members: (home.data()!.members as string[]) ?? [], visible: (count.data()?.visible as number) ?? 0 };
}

/**
 * Links the person with the owner of the code she typed, in one new household of two (FR-14). Whatever the reason it is
 * not possible, the same reads are done and the same answer given (FR-16, NFR-2). The failed attempts are counted
 * (FR-17, FR-18), a blocked person is answered before anything else (FR-19), and all the work is done under locks (FR-36).
 */
export async function link(
  db: Firestore,
  clock: Clock,
  uid: string,
  text: string,
  requestId: string,
  hooks: LinkHooks = {},
): Promise<Result> {
  const ensured = await ensureHousehold(db, clock, uid);
  if (ensured.busy) return busy();
  const mineId = ensured.householdId;

  const newId = linkedHouseholdId(uid, requestId);
  if (mineId === newId) return done({ householdId: newId }); // the switch was done and the answer got lost

  const secondsLeft = await blockedSecondsLeft(db, clock, uid);
  if (secondsLeft > 0) return blocked(secondsLeft);

  const code = normalizeCode(text);
  const key = hashCode(code);
  const codeBlocked = await isCodeBlocked(db, clock, key);
  const invite = (await db.doc(`invites/${CODE_TEXT.test(code) ? code : "_invalid"}`).get()).data();
  const ownerUid = invite?.ownerUid as string | undefined;
  const ownerPointer = await db.doc(`memberships/${ownerUid ?? NOTHING}`).get();
  const theirsId = ownerPointer.exists ? (ownerPointer.data()!.householdId as string) : undefined;

  const holder = `${uid}__${requestId}`;
  // The household being built is locked too: the hourly cleanup must not take it for an orphan (FR-39, FR-40).
  const keys = [userKey(uid), codeKey(key), householdKey(mineId), householdKey(newId)];
  if (ownerUid) keys.push(userKey(ownerUid));
  if (theirsId) keys.push(householdKey(theirsId));
  if (!(await acquireAll(db, clock, keys, holder))) return busy();

  try {
    const now = clock.now();
    const [mine, theirs, myInvite] = await Promise.all([
      readHome(db, mineId),
      readHome(db, theirsId ?? NOTHING),
      db.doc(`users/${uid}/private/invite`).get(),
    ]);

    const alreadyLinked = (mine?.members.length ?? 0) > 1;
    const possible =
      !codeBlocked &&
      invite !== undefined &&
      isValidAt((invite.expiresAt as Timestamp).toDate(), now) &&
      ownerUid !== uid &&
      !alreadyLinked &&
      mine?.members.length === 1 &&
      theirs?.members.length === 1 &&
      theirs.members[0] === ownerUid;
    if (!possible || !mine || !theirs || !ownerUid || !theirsId) {
      if (!alreadyLinked) await recordFailure(db, clock, uid, key);
      return notPossible();
    }

    if (mine.visible + theirs.visible > MAX_TASKS_PER_HOUSEHOLD) return tooLarge();

    await copyTasks(db, newId, [
      { householdId: theirsId, tag: ownerUid },
      { householdId: mineId, tag: uid },
    ]);

    await hooks.beforeSwitch?.();

    const myOldCode = myInvite.data()?.code as string | undefined;
    const switched = await flip(db, clock, {
      expectPointers: [{ uid, householdId: mineId }, { uid: ownerUid, householdId: theirsId }],
      expectExisting: [`invites/${code}`],
      newPointers: [{ uid, householdId: newId }, { uid: ownerUid, householdId: newId }],
      newHouseholds: [{ householdId: newId, members: [ownerUid, uid] }],
      deleteDocs: [
        `invites/${code}`,
        `users/${ownerUid}/private/invite`,
        `users/${uid}/private/invite`,
        ...(myOldCode ? [`invites/${myOldCode}`] : []),
      ],
      retireHouseholds: [mineId, theirsId],
    });
    // Something changed while it was being built (e.g. the code was renewed): the code no longer stands.
    if (!switched) return notPossible();

    await resetAccount(db, uid);
    return done({ householdId: newId });
  } finally {
    await release(db, keys, holder);
  }
}
