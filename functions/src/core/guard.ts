import type { Clock } from "./clock";
import { type Result, recentLoginRequired } from "./results";

/** The part of the session the guard needs. Never taken from the request data (FR-1). */
export interface SessionAuth {
  uid: string;
  token: { auth_time?: number };
}

/** Raised when there is no session; the callable layer turns it into an `unauthenticated` error (FR-2). */
export class UnauthenticatedError extends Error {
  constructor() {
    super("unauthenticated");
  }
}

/** A login at most this old counts as recent (FR-25). */
export const RECENT_LOGIN_SECONDS = 5 * 60;

/**
 * Checks the session. Returns the user, or the result to answer with when a recent login is needed and missing.
 * Without a session it throws, before anything has been read or written (FR-2).
 */
export function guard(
  auth: SessionAuth | undefined,
  clock: Clock,
  needsRecentLogin: boolean,
): { uid: string } | { result: Result } {
  if (!auth || !auth.uid) throw new UnauthenticatedError();
  if (needsRecentLogin) {
    const authTime = auth.token.auth_time;
    const nowSeconds = Math.floor(clock.now().getTime() / 1000);
    if (authTime === undefined || nowSeconds - authTime > RECENT_LOGIN_SECONDS) {
      return { result: recentLoginRequired() };
    }
  }
  return { uid: auth.uid };
}

/** Runs [body] only for a valid session (and a recent login when needed). Nothing runs otherwise. */
export async function withGuard(
  auth: SessionAuth | undefined,
  clock: Clock,
  needsRecentLogin: boolean,
  body: (uid: string) => Promise<Result>,
): Promise<Result> {
  const checked = guard(auth, clock, needsRecentLogin);
  if ("result" in checked) return checked.result;
  return body(checked.uid);
}
