import { type Firestore, Timestamp } from "firebase-admin/firestore";
import type { Clock } from "./clock";

/** Failed attempts in a row that block a person (FR-17). */
export const ACCOUNT_FAILURE_LIMIT = 5;
/** Failed attempts, from anyone, that block one typed text (FR-18). */
export const CODE_FAILURE_LIMIT = 20;
/** How long a block lasts. */
export const BLOCK_SECONDS = 15 * 60;

interface Counter {
  failures: number;
  blockedUntil: Timestamp | null;
}

const accounts = (db: Firestore) => db.collection("attempts_accounts");
const codes = (db: Firestore) => db.collection("attempts_codes");

const blockedUntilDate = (counter: Counter | undefined): Date | null => counter?.blockedUntil?.toDate() ?? null;

/**
 * The counter after one more failure (FR-19):
 * - while the block lasts nothing changes: failures during a block neither count nor extend it;
 * - when the block has ended the count starts again from zero;
 * - reaching the limit starts a block of 15 minutes.
 */
function afterFailure(previous: Counter | undefined, limit: number, now: Date): Counter {
  const until = blockedUntilDate(previous);
  if (previous && until && until > now) return previous;
  const failures = (until && until <= now ? 0 : (previous?.failures ?? 0)) + 1;
  const blockedUntil = failures >= limit ? Timestamp.fromDate(new Date(now.getTime() + BLOCK_SECONDS * 1000)) : null;
  return { failures, blockedUntil };
}

const secondsLeft = (counter: Counter | undefined, now: Date): number => {
  const until = blockedUntilDate(counter);
  return until && until > now ? Math.ceil((until.getTime() - now.getTime()) / 1000) : 0;
};

/** Seconds a person is still blocked from trying to link, or 0. The blocked request is not counted (FR-19). */
export async function blockedSecondsLeft(db: Firestore, clock: Clock, uid: string): Promise<number> {
  const snap = await accounts(db).doc(uid).get();
  return secondsLeft(snap.data() as Counter | undefined, clock.now());
}

/** True while a typed text, existing or not, is blocked (FR-18). */
export async function isCodeBlocked(db: Firestore, clock: Clock, codeHash: string): Promise<boolean> {
  const snap = await codes(db).doc(codeHash).get();
  return secondsLeft(snap.data() as Counter | undefined, clock.now()) > 0;
}

/**
 * Counts one failed attempt of a person on a typed text, in one transaction. The counters live in the database so
 * they cannot be skipped by changing device, reinstalling or signing out (FR-20). A failure on a blocked text does not
 * count for the text but does count for the person.
 */
export async function recordFailure(db: Firestore, clock: Clock, uid: string, codeHash: string): Promise<void> {
  const accountRef = accounts(db).doc(uid);
  const codeRef = codes(db).doc(codeHash);
  await db.runTransaction(async (tx) => {
    const now = clock.now();
    const [account, code] = await tx.getAll(accountRef, codeRef);
    const nextAccount = afterFailure(account.data() as Counter | undefined, ACCOUNT_FAILURE_LIMIT, now);
    const nextCode = afterFailure(code.data() as Counter | undefined, CODE_FAILURE_LIMIT, now);
    const stamp = { updatedAt: Timestamp.fromDate(now) };
    tx.set(accountRef, { ...nextAccount, ...stamp });
    tx.set(codeRef, { ...nextCode, ...stamp });
  });
}

/** A successful link puts the failures of the person back to zero (FR-19). */
export async function resetAccount(db: Firestore, uid: string): Promise<void> {
  await accounts(db).doc(uid).delete();
}
