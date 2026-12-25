/** The closed list of results of a pair operation (FR-3). "No connection" is reported by the app, not here. */
export const RESULT_CODES = [
  "DONE",
  "NOT_POSSIBLE",
  "BLOCKED",
  "BUSY",
  "NO_PARTNER",
  "TOO_LARGE",
  "RECENT_LOGIN_REQUIRED",
] as const;

export type ResultCode = (typeof RESULT_CODES)[number];

/** What every operation answers. Expected results are data, not errors (D-4); they are also what gets stored for retries. */
export interface Result {
  result: ResultCode;
  retryAfterSeconds?: number;
  householdId?: string;
  inviteCode?: string;
  inviteExpiresAt?: string;
}

export type DonePayload = Pick<Result, "householdId" | "inviteCode" | "inviteExpiresAt">;

export const done = (payload: DonePayload = {}): Result => ({ result: "DONE", ...payload });
export const notPossible = (): Result => ({ result: "NOT_POSSIBLE" });
export const busy = (): Result => ({ result: "BUSY" });
export const noPartner = (): Result => ({ result: "NO_PARTNER" });
export const tooLarge = (): Result => ({ result: "TOO_LARGE" });
export const recentLoginRequired = (): Result => ({ result: "RECENT_LOGIN_REQUIRED" });

/** Seconds left of a block, rounded up and at least one, so the person never sees "0 seconds" while blocked. */
export const blocked = (secondsLeft: number): Result => ({
  result: "BLOCKED",
  retryAfterSeconds: Math.max(1, Math.ceil(secondsLeft)),
});
