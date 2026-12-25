import { type Firestore, Timestamp } from "firebase-admin/firestore";
import type { Clock } from "./clock";

/** A lock that nobody released (its function died) frees itself after this time. Operations take 10 s or less (NFR-1). */
export const LOCK_LEASE_SECONDS = 60;

export const userKey = (uid: string) => `u_${uid}`;
export const codeKey = (hash: string) => `c_${hash}`;
export const householdKey = (householdId: string) => `h_${householdId}`;

/**
 * Takes every lock in one transaction, or none of them (FR-36). Taking them together means two requests with crossed
 * keys cannot wait for each other. A lock already held by the same request does not count as taken by another.
 * Returns false when another request holds any of them: the operation answers busy and nothing changed.
 */
export async function acquireAll(db: Firestore, clock: Clock, keys: string[], holder: string): Promise<boolean> {
  const refs = [...new Set(keys)].sort().map((key) => db.collection("locks").doc(key));
  return db.runTransaction(async (tx) => {
    const now = clock.now();
    const snaps = await tx.getAll(...refs);
    const taken = snaps.some((snap) => {
      if (!snap.exists) return false;
      const data = snap.data()!;
      return data.holder !== holder && (data.expiresAt as Timestamp).toDate() > now;
    });
    if (taken) return false;
    const expiresAt = Timestamp.fromDate(new Date(now.getTime() + LOCK_LEASE_SECONDS * 1000));
    for (const ref of refs) tx.set(ref, { holder, expiresAt });
    return true;
  });
}

/** Frees the locks that [holder] holds. Locks of other requests are left alone. */
export async function release(db: Firestore, keys: string[], holder: string): Promise<void> {
  const refs = [...new Set(keys)].map((key) => db.collection("locks").doc(key));
  await db.runTransaction(async (tx) => {
    const snaps = await tx.getAll(...refs);
    snaps.forEach((snap) => {
      if (snap.exists && snap.data()!.holder === holder) tx.delete(snap.ref);
    });
  });
}
