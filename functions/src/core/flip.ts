import { type Firestore, Timestamp } from "firebase-admin/firestore";
import type { Clock } from "./clock";

export interface FlipSpec {
  /** The pointers as they were read before building. If any differs now, nothing is switched. */
  expectPointers: { uid: string; householdId: string }[];
  /** Documents that must still exist (e.g. the invite that was typed). */
  expectExisting: string[];
  newPointers: { uid: string; householdId: string }[];
  /** The new households become visible by getting their member list. */
  newHouseholds: { householdId: string; members: string[] }[];
  /** Invites, pointers and the like that stop existing with the switch. */
  deleteDocs: string[];
  /** Documents that start existing with the switch (e.g. the tombstone of an account being deleted). */
  createDocs?: { path: string; data: Record<string, unknown> }[];
  /** Old households, marked so the hourly cleanup deletes them. Nobody reaches them any more once pointers move. */
  retireHouseholds: string[];
}

/**
 * Whether what this flip would create is already there. The store can apply a commit and still report a failure, and
 * the transaction then runs again over its own result: that is a switch done, not a refusal. Only this request creates
 * its new households (their ids carry it, and copying writes no member list) and its tombstone.
 */
async function alreadySwitched(db: Firestore, tx: FirebaseFirestore.Transaction, spec: FlipSpec): Promise<boolean> {
  const homes = spec.newHouseholds;
  const created = spec.createDocs ?? [];
  if (homes.length + created.length === 0) return false;
  const snaps = await tx.getAll(...homes.map((h) => db.doc(`households/${h.householdId}`)), ...created.map((d) => db.doc(d.path)));
  return (
    homes.every((home, i) => (snaps[i].data()?.members as string[] | undefined)?.join() === home.members.join()) &&
    created.every((doc, i) => snaps[homes.length + i].data()?.requestId === doc.data.requestId)
  );
}

/**
 * The only write that changes what people see: pointers, member lists and invites switch in one transaction, after
 * re-reading the conditions. If anything changed since it was read, nothing is written and the household built is left
 * orphaned for the cleanup (FR-33, FR-37). Returns whether the switch happened.
 */
export async function flip(db: Firestore, clock: Clock, spec: FlipSpec): Promise<boolean> {
  return db.runTransaction(async (tx) => {
    const pointerRefs = spec.expectPointers.map((p) => db.doc(`memberships/${p.uid}`));
    const existingRefs = spec.expectExisting.map((path) => db.doc(path));
    const snaps = await tx.getAll(...pointerRefs, ...existingRefs);

    const pointerSnaps = snaps.slice(0, pointerRefs.length);
    const unchanged =
      pointerSnaps.every((snap, i) => snap.exists && snap.data()!.householdId === spec.expectPointers[i].householdId) &&
      snaps.slice(pointerRefs.length).every((snap) => snap.exists);
    if (!unchanged) return alreadySwitched(db, tx, spec);

    const now = Timestamp.fromDate(clock.now());
    for (const home of spec.newHouseholds) {
      tx.set(db.doc(`households/${home.householdId}`), { members: home.members, createdAt: now }, { merge: true });
    }
    for (const p of spec.newPointers) tx.set(db.doc(`memberships/${p.uid}`), { householdId: p.householdId });
    for (const path of spec.deleteDocs) tx.delete(db.doc(path));
    for (const doc of spec.createDocs ?? []) tx.set(db.doc(doc.path), doc.data);
    for (const id of spec.retireHouseholds) tx.set(db.doc(`households/${id}`), { retiredAt: now }, { merge: true });
    return true;
  });
}
