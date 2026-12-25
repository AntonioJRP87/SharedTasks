import { test } from "node:test";
import assert from "node:assert/strict";
import { RESULT_CODES, blocked, busy, done, noPartner, notPossible, recentLoginRequired, tooLarge } from "../src/core/results";

test("the closed list of results has exactly the seven the spec defines", () => {
  assert.deepEqual([...RESULT_CODES].sort(), [
    "BLOCKED", "BUSY", "DONE", "NOT_POSSIBLE", "NO_PARTNER", "RECENT_LOGIN_REQUIRED", "TOO_LARGE",
  ]);
});

test("every constructor gives its own code and nothing else by default", () => {
  assert.deepEqual(notPossible(), { result: "NOT_POSSIBLE" });
  assert.deepEqual(busy(), { result: "BUSY" });
  assert.deepEqual(noPartner(), { result: "NO_PARTNER" });
  assert.deepEqual(tooLarge(), { result: "TOO_LARGE" });
  assert.deepEqual(recentLoginRequired(), { result: "RECENT_LOGIN_REQUIRED" });
  assert.deepEqual(done(), { result: "DONE" });
});

test("a blocked result says how many seconds are left, rounded up and never below one", () => {
  assert.deepEqual(blocked(90.2), { result: "BLOCKED", retryAfterSeconds: 91 });
  assert.deepEqual(blocked(0), { result: "BLOCKED", retryAfterSeconds: 1 });
});

test("a done result carries only the household and the code data it is given", () => {
  assert.deepEqual(done({ householdId: "h1" }), { result: "DONE", householdId: "h1" });
  assert.deepEqual(
    done({ inviteCode: "ABCD2345", inviteExpiresAt: "2026-12-17T10:00:00.000Z" }),
    { result: "DONE", inviteCode: "ABCD2345", inviteExpiresAt: "2026-12-17T10:00:00.000Z" },
  );
});

test("all the results that mean the operation did not happen have no payload that could leak anything", () => {
  for (const r of [notPossible(), busy(), noPartner(), tooLarge(), recentLoginRequired()]) {
    assert.deepEqual(Object.keys(r), ["result"]);
  }
});
