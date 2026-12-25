import type { Auth } from "firebase-admin/auth";
import type { Firestore, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import type { Clock } from "./core/clock";
import { type SessionAuth, UnauthenticatedError, withGuard } from "./core/guard";
import { InvalidRequestError, runOnce } from "./core/idempotency";
import { log } from "./core/log";
import type { Result } from "./core/results";
import { deleteAccount } from "./operations/deleteAccount";
import { ensureHousehold } from "./operations/ensureHousehold";
import { inviteCode } from "./operations/inviteCode";
import { link } from "./operations/link";
import { unlink } from "./operations/unlink";

export interface Deps {
  db: Firestore;
  auth: Auth;
  clock: Clock;
}

/** What the callable layer gives a handler: the session (never taken from the data, FR-1) and the data sent by the app. */
export interface CallRequest {
  auth?: SessionAuth;
  data: unknown;
}

/** The data is not what the function expects. */
class BadRequestError extends Error {}

/** A typed code is short; anything this long is not a code and is not worth reading from the database. */
const MAX_CODE_TEXT = 64;

function fields(data: unknown): Record<string, unknown> {
  if (typeof data !== "object" || data === null || Array.isArray(data)) throw new BadRequestError();
  return data as Record<string, unknown>;
}

const requestIdOf = (data: unknown): string => {
  const id = fields(data).requestId;
  if (typeof id !== "string") throw new BadRequestError();
  return id;
};

/** Expected results are data; only these three situations are errors (FR-2, D-4). Nothing else about a failure leaves the server. */
function toHttpsError(error: unknown): HttpsError {
  if (error instanceof HttpsError) return error;
  if (error instanceof UnauthenticatedError) return new HttpsError("unauthenticated", "unauthenticated");
  if (error instanceof InvalidRequestError || error instanceof BadRequestError) return new HttpsError("invalid-argument", "invalid argument");
  return new HttpsError("internal", "internal");
}

/** Times the call, writes the one allowed log line (NFR-3) and turns a failure into the error the app understands. */
async function observed(kind: string, call: () => Promise<Result>): Promise<Result> {
  const started = performance.now();
  try {
    const result = await call();
    log({ kind, result: result.result, durationMs: Math.round(performance.now() - started) });
    return result;
  } catch (error) {
    log({ kind, result: "ERROR", durationMs: Math.round(performance.now() - started) });
    throw toHttpsError(error);
  }
}

/** The invite code is not kept with the stored result: it is read again from where it lives when a retry needs it. */
const withoutCode = ({ inviteCode: _code, inviteExpiresAt: _expires, ...rest }: Result): Result => rest;

export function makeHandlers({ db, auth, clock }: Deps) {
  const restoreCode = (uid: string) => async (stored: Result): Promise<Result> => {
    const invite = (await db.doc(`users/${uid}/private/invite`).get()).data();
    if (!invite || stored.result !== "DONE") return stored;
    return { ...stored, inviteCode: invite.code as string, inviteExpiresAt: (invite.expiresAt as Timestamp).toDate().toISOString() };
  };
  const once = (uid: string, data: unknown, body: () => Promise<Result>, keepsCode = false) =>
    runOnce(db, clock, uid, requestIdOf(data), body, keepsCode ? { store: withoutCode, restore: restoreCode(uid) } : {});

  return {
    ensureHousehold: (request: CallRequest) =>
      observed("ensureHousehold", () =>
        withGuard(request.auth, clock, false, (uid) => once(uid, request.data, () => ensureHousehold(db, clock, uid), true)),
      ),

    inviteCode: (request: CallRequest) =>
      observed("inviteCode", () =>
        withGuard(request.auth, clock, false, (uid) => {
          const regenerate = fields(request.data).regenerate ?? false;
          if (typeof regenerate !== "boolean") throw new BadRequestError();
          return once(uid, request.data, () => inviteCode(db, clock, uid, regenerate), true);
        }),
      ),

    link: (request: CallRequest) =>
      observed("link", () =>
        withGuard(request.auth, clock, false, (uid) => {
          const text = fields(request.data).code;
          if (typeof text !== "string" || text.length > MAX_CODE_TEXT) throw new BadRequestError();
          return once(uid, request.data, () => link(db, clock, uid, text, requestIdOf(request.data)));
        }),
      ),

    unlink: (request: CallRequest) =>
      observed("unlink", () =>
        withGuard(request.auth, clock, false, (uid) =>
          once(uid, request.data, () => unlink(db, clock, uid, requestIdOf(request.data))),
        ),
      ),

    /**
     * Not kept with `runOnce`: the stored result would be a document named after the person, which is what is being
     * deleted (FR-28). It does not need it: a finished deletion leaves nothing, so asking again is harmless, and one
     * that stopped is finished by the same call (FR-33).
     */
    deleteAccount: (request: CallRequest) =>
      observed("deleteAccount", () =>
        withGuard(request.auth, clock, true, async (uid) => {
          const requestId = requestIdOf(request.data);
          if (!/^[A-Za-z0-9_-]{1,128}$/.test(requestId)) throw new InvalidRequestError();
          return deleteAccount(db, auth, clock, uid, requestId);
        }),
      ),
  };
}
