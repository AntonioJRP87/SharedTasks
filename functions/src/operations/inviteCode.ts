import { type Firestore, Timestamp } from "firebase-admin/firestore";
import type { Clock } from "../core/clock";
import { expiryOf, generateCode } from "../core/codes";
import { type HouseholdOptions, ensureHousehold, writeInvite } from "../core/households";
import { type Result, busy, done, notPossible } from "../core/results";

const MAX_CODE_ATTEMPTS = 10;

/**
 * "My code" (FR-5, FR-6) and "a new code" (FR-8). Asking never renews by itself: an expired code comes back as it is,
 * already expired, until the person asks for a new one (FR-9). While linked there is no code to give (FR-10). It does not
 * look at the failed attempts: asking for your own code is allowed even when blocked from linking (FR-11).
 */
export async function inviteCode(
  db: Firestore,
  clock: Clock,
  uid: string,
  regenerate: boolean,
  options: HouseholdOptions = {},
): Promise<Result> {
  const ensured = await ensureHousehold(db, clock, uid, options);
  if (ensured.busy) return busy();
  const newCode = options.newCode ?? generateCode;

  return db.runTransaction(async (tx): Promise<Result> => {
    const now = clock.now();
    const [household, mine] = await tx.getAll(db.doc(`households/${ensured.householdId}`), db.doc(`users/${uid}/private/invite`));
    if ((household.data()!.members as string[]).length > 1) return notPossible();

    const current = mine.data();
    let code = current?.code as string | undefined;
    let expiresAt = (current?.expiresAt as Timestamp | undefined)?.toDate();

    if (regenerate || !code) {
      let fresh = "";
      for (let attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
        const candidate = newCode();
        if (!(await tx.get(db.doc(`invites/${candidate}`))).exists) {
          fresh = candidate;
          break;
        }
      }
      if (!fresh) throw new Error("could not draw a free invite code");
      if (code) tx.delete(db.doc(`invites/${code}`));
      writeInvite(tx, db, uid, fresh, now);
      code = fresh;
      expiresAt = expiryOf(now);
    }
    return done({ householdId: ensured.householdId, inviteCode: code, inviteExpiresAt: expiresAt!.toISOString() });
  });
}
