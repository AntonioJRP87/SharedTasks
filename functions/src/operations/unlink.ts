import type { DocumentData, Firestore } from "firebase-admin/firestore";
import type { Clock } from "../core/clock";
import { hashCode } from "../core/codes";
import { copyTasks } from "../core/copy";
import { flip } from "../core/flip";
import { ensureHousehold } from "../core/households";
import { acquireAll, householdKey, release, userKey } from "../core/locks";
import { type Result, busy, done, noPartner } from "../core/results";

/** The household each person gets is named after the request, so a retry reuses what was already copied (FR-33, FR-35). */
export const unlinkedHouseholdId = (uid: string, requestId: string, person: string): string =>
  `h_${hashCode(`${uid}__${requestId}__${person}`)}`;

/** Lets a test make something happen at an exact moment of the operation. */
export interface UnlinkHooks {
  beforeSwitch?: () => Promise<void>;
}

/** What a person keeps: their own tasks as they are, and a copy of those of both with themselves as the only responsible. */
const keptBy = (person: string) => (task: DocumentData): DocumentData | null => {
  if (task.responsible === person) return task;
  if (task.responsible === "BOTH") return { ...task, responsible: person };
  return null;
};

const membersOf = async (db: Firestore, householdId: string): Promise<string[]> =>
  ((await db.doc(`households/${householdId}`).get()).data()?.members as string[] | undefined) ?? [];

/**
 * Splits the pair in two households, one for each, each with what it was responsible for and a copy of the tasks of
 * both (FR-21, FR-22). It is unilateral and writes nothing that could notify the other person (FR-22); no code is made
 * until it is asked for (FR-10). Without a partner nothing changes (FR-23).
 */
export async function unlink(db: Firestore, clock: Clock, uid: string, requestId: string, hooks: UnlinkHooks = {}): Promise<Result> {
  const ensured = await ensureHousehold(db, clock, uid);
  if (ensured.busy) return busy();
  const oldId = ensured.householdId;

  const myNewId = unlinkedHouseholdId(uid, requestId, uid);
  if (oldId === myNewId) return done({ householdId: myNewId }); // the switch was done and the answer got lost

  const before = await membersOf(db, oldId);
  if (before.length !== 2) return noPartner();
  const partner = before.find((member) => member !== uid)!;

  const holder = `${uid}__${requestId}`;
  const newIds: Record<string, string> = { [uid]: myNewId, [partner]: unlinkedHouseholdId(uid, requestId, partner) };
  // The households being built are locked too: the hourly cleanup must not take them for orphans (FR-39, FR-40).
  const keys = [userKey(uid), userKey(partner), householdKey(oldId), householdKey(newIds[uid]), householdKey(newIds[partner])];
  if (!(await acquireAll(db, clock, keys, holder))) return busy();

  try {
    const members = await membersOf(db, oldId);
    if (members.length !== 2 || !members.includes(partner)) return noPartner();

    // Both copies at once (NFR-1). Both are waited for even if one fails: the locks must not be freed while the
    // other is still writing.
    const copies = await Promise.allSettled(
      [uid, partner].map((person) => copyTasks(db, newIds[person], [{ householdId: oldId, tag: person, transformTask: keptBy(person) }])),
    );
    const failed = copies.find((copy) => copy.status === "rejected");
    if (failed) throw failed.reason;

    await hooks.beforeSwitch?.();

    const switched = await flip(db, clock, {
      expectPointers: [{ uid, householdId: oldId }, { uid: partner, householdId: oldId }],
      expectExisting: [],
      newPointers: [{ uid, householdId: newIds[uid] }, { uid: partner, householdId: newIds[partner] }],
      newHouseholds: [
        { householdId: newIds[uid], members: [uid] },
        { householdId: newIds[partner], members: [partner] },
      ],
      deleteDocs: [],
      retireHouseholds: [oldId],
    });
    // The pair changed while the households were being built: nothing was switched.
    if (!switched) return noPartner();

    return done({ householdId: newIds[uid] });
  } finally {
    await release(db, keys, holder);
  }
}
