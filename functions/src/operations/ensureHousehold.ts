import type { Firestore, Timestamp } from "firebase-admin/firestore";
import type { Clock } from "../core/clock";
import { type HouseholdOptions, ensureHousehold as ensure } from "../core/households";
import { type Result, busy, done } from "../core/results";

/** Gives the household and the invite code, creating what is missing (FR-5) and returning what exists otherwise (FR-6). */
export async function ensureHousehold(db: Firestore, clock: Clock, uid: string, options: HouseholdOptions = {}): Promise<Result> {
  const ensured = await ensure(db, clock, uid, options);
  if (ensured.busy) return busy();
  const invite = (await db.doc(`users/${uid}/private/invite`).get()).data();
  return done({
    householdId: ensured.householdId,
    ...(invite ? { inviteCode: invite.code as string, inviteExpiresAt: (invite.expiresAt as Timestamp).toDate().toISOString() } : {}),
  });
}
