import { type Firestore, Timestamp } from "firebase-admin/firestore";
import type { Clock } from "./clock";
import { type Result, busy } from "./results";

/** How long the result of a finished operation is kept (the spec asks for at least 24 hours, FR-35). */
export const OPERATION_RESULT_KEEP_HOURS = 48;

/** How long a running request is considered alive. After it, another attempt may take it over. */
export const RUNNING_LEASE_SECONDS = 60;

/** Raised for a request id that is not valid; the callable layer turns it into an `invalid-argument` error. */
export class InvalidRequestError extends Error {
  constructor() {
    super("invalid request id");
  }
}

/** A request id is made by the app and repeated on retries (FR-4). Kept to a safe set so it can be part of a document id. */
export const isValidRequestId = (id: string): boolean => /^[A-Za-z0-9_-]{1,128}$/.test(id);

type Begin = { kind: "NEW" } | { kind: "REPLAY"; result: Result } | { kind: "RUNNING" };

const plus = (date: Date, seconds: number) => Timestamp.fromDate(new Date(date.getTime() + seconds * 1000));

// A busy or blocked answer is not a finished operation: nothing happened, so it must be possible to ask again.
const isFinal = (result: Result) => result.result !== "BUSY" && result.result !== "BLOCKED";

const operationRef = (db: Firestore, uid: string, requestId: string) =>
  db.collection("operations").doc(`${uid}__${requestId}`);

async function begin(db: Firestore, clock: Clock, uid: string, requestId: string): Promise<Begin> {
  const ref = operationRef(db, uid, requestId);
  return db.runTransaction(async (tx): Promise<Begin> => {
    const now = clock.now();
    const snap = await tx.get(ref);
    if (snap.exists) {
      const data = snap.data()!;
      const alive = (data.expiresAt as Timestamp).toDate() > now;
      if (alive && data.state === "DONE") return { kind: "REPLAY", result: data.result as Result };
      if (alive && data.state === "RUNNING" && (data.leaseUntil as Timestamp).toDate() > now) return { kind: "RUNNING" };
    }
    tx.set(ref, {
      state: "RUNNING",
      createdAt: Timestamp.fromDate(now),
      leaseUntil: plus(now, RUNNING_LEASE_SECONDS),
      expiresAt: plus(now, OPERATION_RESULT_KEEP_HOURS * 3600),
    });
    return { kind: "NEW" };
  });
}

/** How a result is kept for retries, when it must not be kept as it is. */
export interface StoreOptions {
  /** What is written: the result without what must not be kept (e.g. an invite code). */
  store?: (result: Result) => Result;
  /** What a retry answers: the stored result plus what was left out, read again from where it lives. */
  restore?: (stored: Result) => Promise<Result>;
}

/**
 * Runs an operation once per request id. A retry of a finished operation returns the stored result without running
 * the body again (FR-35); one that is still running answers busy (FR-36). If the body fails, the request is released
 * so the retry can run it again: the operations are written to be safe to repeat.
 */
export async function runOnce(
  db: Firestore,
  clock: Clock,
  uid: string,
  requestId: string,
  body: () => Promise<Result>,
  options: StoreOptions = {},
): Promise<Result> {
  if (!isValidRequestId(requestId)) throw new InvalidRequestError();
  const started = await begin(db, clock, uid, requestId);
  if (started.kind === "REPLAY") return options.restore ? options.restore(started.result) : started.result;
  if (started.kind === "RUNNING") return busy();

  const ref = operationRef(db, uid, requestId);
  let result: Result;
  try {
    result = await body();
  } catch (error) {
    await ref.delete();
    throw error;
  }
  if (isFinal(result)) {
    const now = clock.now();
    await ref.set({
      state: "DONE",
      result: options.store ? options.store(result) : result,
      createdAt: Timestamp.fromDate(now),
      expiresAt: plus(now, OPERATION_RESULT_KEEP_HOURS * 3600),
    });
  } else {
    await ref.delete();
  }
  return result;
}
