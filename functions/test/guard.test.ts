import { test } from "node:test";
import assert from "node:assert/strict";
import { UnauthenticatedError, guard, withGuard } from "../src/core/guard";
import { FakeClock } from "./support/fakeClock";

const clock = new FakeClock(new Date("2026-12-16T10:00:00Z"));
const secondsAgo = (s: number) => Math.floor(clock.now().getTime() / 1000) - s;
const session = (authTime?: number) => ({ uid: "ana", token: { auth_time: authTime } });

test("without a session the request is rejected as unauthenticated (FR-2)", () => {
  assert.throws(() => guard(undefined, clock, false), UnauthenticatedError);
});

test("without a session the body of the operation never runs, so nothing is written (FR-2)", async () => {
  let ran = 0;
  await assert.rejects(withGuard(undefined, clock, false, async () => { ran++; return { result: "DONE" as const }; }), UnauthenticatedError);
  assert.equal(ran, 0);
});

test("the user is only ever the one of the session (FR-1)", () => {
  assert.deepEqual(guard(session(secondsAgo(10)), clock, false), { uid: "ana" });
});

test("a session without uid counts as no session", () => {
  assert.throws(() => guard({ uid: "", token: {} }, clock, false), UnauthenticatedError);
});

test("a login 4 minutes 59 seconds ago is recent enough (FR-25)", () => {
  assert.deepEqual(guard(session(secondsAgo(299)), clock, true), { uid: "ana" });
});

test("a login exactly 5 minutes ago is still recent enough", () => {
  assert.deepEqual(guard(session(secondsAgo(300)), clock, true), { uid: "ana" });
});

test("a login 5 minutes 1 second ago is not recent: the operation asks for a recent login (FR-25)", () => {
  assert.deepEqual(guard(session(secondsAgo(301)), clock, true), { result: { result: "RECENT_LOGIN_REQUIRED" } });
});

test("a session with no login time is not recent", () => {
  assert.deepEqual(guard(session(undefined), clock, true), { result: { result: "RECENT_LOGIN_REQUIRED" } });
});

test("an old login is fine when the operation does not need a recent one", () => {
  assert.deepEqual(guard(session(secondsAgo(86400)), clock, false), { uid: "ana" });
});

test("a recent login is judged with the system clock, not with the time of the request data", () => {
  const later = new FakeClock(new Date("2026-12-16T10:10:00Z"));
  assert.deepEqual(guard(session(secondsAgo(10)), later, true), { result: { result: "RECENT_LOGIN_REQUIRED" } });
});

test("when a recent login is missing the body does not run and the result is returned", async () => {
  let ran = 0;
  const result = await withGuard(session(secondsAgo(999)), clock, true, async () => { ran++; return { result: "DONE" as const }; });
  assert.deepEqual(result, { result: "RECENT_LOGIN_REQUIRED" });
  assert.equal(ran, 0);
});

test("with a valid session the body runs with the user of the session", async () => {
  const result = await withGuard(session(secondsAgo(10)), clock, true, async (uid) => ({ result: "DONE" as const, householdId: uid }));
  assert.deepEqual(result, { result: "DONE", householdId: "ana" });
});
