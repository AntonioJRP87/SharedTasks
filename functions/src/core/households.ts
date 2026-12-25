import { type Firestore, Timestamp } from "firebase-admin/firestore";
import type { Clock } from "./clock";
import { expiryOf, generateCode } from "./codes";

export interface HouseholdOptions {
  /** Where new codes come from. The tests hand in a fixed list to force a collision. */
  newCode?: () => string;
}

export type Ensured = { busy: true } | { busy: false; householdId: string };

const MAX_CODE_ATTEMPTS = 10;

/**
 * Gives the person her household of one if she has none, with its counter, its pointer and a first invite code, all in
 * one transaction (FR-5). If she already has one nothing is created or changed (FR-6). While her account is being
 * deleted nothing is created (FR-33).
 */
export async function ensureHousehold(db: Firestore, clock: Clock, uid: string, options: HouseholdOptions = {}): Promise<Ensured> {
  const newCode = options.newCode ?? generateCode;
  return db.runTransaction(async (tx): Promise<Ensured> => {
    const now = clock.now();
    const [pending, membership] = await tx.getAll(db.doc(`pendingDeletions/${uid}`), db.doc(`memberships/${uid}`));
    if (pending.exists) return { busy: true };
    if (membership.exists) return { busy: false, householdId: membership.data()!.householdId as string };

    let code = "";
    for (let attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
      const candidate = newCode();
      if (!(await tx.get(db.doc(`invites/${candidate}`))).exists) {
        code = candidate;
        break;
      }
    }
    if (!code) throw new Error("could not draw a free invite code");

    const householdId = uid;
    tx.set(db.doc(`households/${householdId}`), { members: [uid], createdAt: Timestamp.fromDate(now) });
    tx.set(db.doc(`households/${householdId}/meta/count`), { visible: 0 });
    tx.set(db.doc(`memberships/${uid}`), { householdId });
    writeInvite(tx, db, uid, code, now);
    return { busy: false, householdId };
  });
}

/** Writes the code in the two places it lives: for its owner to read and for the lookup when someone types it. */
export function writeInvite(tx: FirebaseFirestore.Transaction, db: Firestore, uid: string, code: string, now: Date): void {
  const expiresAt = Timestamp.fromDate(expiryOf(now));
  tx.set(db.doc(`invites/${code}`), { ownerUid: uid, createdAt: Timestamp.fromDate(now), expiresAt });
  tx.set(db.doc(`users/${uid}/private/invite`), { code, expiresAt });
}
