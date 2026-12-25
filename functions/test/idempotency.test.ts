import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { InvalidRequestError, OPERATION_RESULT_KEEP_HOURS, isValidRequestId, runOnce } from "../src/core/idempotency";
import { blocked, busy, done, noPartner, notPossible, tooLarge } from "../src/core/results";
import { FakeClock } from "./support/fakeClock";
import { clearAll, testDb } from "./support/db";

const db = testDb();
let clock: FakeClock;
beforeEach(async () => {
  await clearAll();
  clock = new FakeClock();
});

test("a request id is a short text of letters, digits, dashes and underscores", () => {
  assert.equal(isValidRequestId("req-1_A"), true);
  for (const bad of ["", "a/b", "a b", "x".repeat(129), "ñ"]) assert.equal(isValidRequestId(bad), false, bad);
});

test("an invalid request id is rejected before anything runs", async () => {
  let ran = 0;
  await assert.rejects(runOnce(db, clock, "ana", "a/b", async () => { ran++; return done(); }), InvalidRequestError);
  assert.equal(ran, 0);
});

test("a new request runs its body once and gives its result (FR-4)", async () => {
  let ran = 0;
  const result = await runOnce(db, clock, "ana", "r1", async () => { ran++; return done({ householdId: "h1" }); });
  assert.deepEqual(result, { result: "DONE", householdId: "h1" });
  assert.equal(ran, 1);
});

test("a retry of a finished operation returns the first result without running it again (FR-35)", async () => {
  let ran = 0;
  const body = async () => { ran++; return done({ householdId: `h${ran}` }); };

  const first = await runOnce(db, clock, "ana", "r1", body);
  const retry = await runOnce(db, clock, "ana", "r1", body);

  assert.deepEqual(retry, first);
  assert.equal(ran, 1);
});

test("the stored result wins even if the state is different now (FR-35)", async () => {
  await runOnce(db, clock, "ana", "r1", async () => done());
  const retry = await runOnce(db, clock, "ana", "r1", async () => noPartner());
  assert.deepEqual(retry, { result: "DONE" });
});

test("the same request id from another person is another request", async () => {
  await runOnce(db, clock, "ana", "r1", async () => done({ householdId: "ana-home" }));
  const other = await runOnce(db, clock, "ben", "r1", async () => done({ householdId: "ben-home" }));
  assert.deepEqual(other, { result: "DONE", householdId: "ben-home" });
});

test("a different request id is evaluated from scratch", async () => {
  await runOnce(db, clock, "ana", "r1", async () => notPossible());
  let ran = 0;
  await runOnce(db, clock, "ana", "r2", async () => { ran++; return done(); });
  assert.equal(ran, 1);
});

test("final results (done, not possible, no partner, too large) are stored for retries", async () => {
  for (const [id, result] of [["a", done()], ["b", notPossible()], ["c", noPartner()], ["d", tooLarge()]] as const) {
    await runOnce(db, clock, "ana", id, async () => result);
    const retry = await runOnce(db, clock, "ana", id, async () => { throw new Error("must not run"); });
    assert.deepEqual(retry, result);
  }
});

test("a busy or blocked answer is not stored: the same request can be evaluated again", async () => {
  for (const [id, first] of [["a", busy()], ["b", blocked(30)]] as const) {
    await runOnce(db, clock, "ana", id, async () => first);
    const again = await runOnce(db, clock, "ana", id, async () => done());
    assert.deepEqual(again, { result: "DONE" }, id);
  }
});

test("a request still running answers busy and does not run its body twice (FR-36)", async () => {
  let release!: () => void;
  const gate = new Promise<void>((resolve) => { release = resolve; });
  let ran = 0;
  const first = runOnce(db, clock, "ana", "r1", async () => { ran++; await gate; return done(); });
  await new Promise((resolve) => setTimeout(resolve, 200));

  const second = await runOnce(db, clock, "ana", "r1", async () => { ran++; return done(); });
  release();

  assert.deepEqual(second, { result: "BUSY" });
  assert.deepEqual(await first, { result: "DONE" });
  assert.equal(ran, 1);
});

test("a request that was running when its function died can be taken over once its lease ends", async () => {
  let release!: () => void;
  const gate = new Promise<void>((resolve) => { release = resolve; });
  const stuck = runOnce(db, clock, "ana", "r1", async () => { await gate; return done(); });
  await new Promise((resolve) => setTimeout(resolve, 200));
  assert.deepEqual(await runOnce(db, clock, "ana", "r1", async () => done()), { result: "BUSY" });

  clock.advance(61);
  const takeover = await runOnce(db, clock, "ana", "r1", async () => done({ householdId: "second" }));
  release();
  await stuck;

  assert.deepEqual(takeover, { result: "DONE", householdId: "second" });
});

test("if the body fails the request is not left running: the retry runs it again", async () => {
  await assert.rejects(runOnce(db, clock, "ana", "r1", async () => { throw new Error("boom"); }), /boom/);
  const retry = await runOnce(db, clock, "ana", "r1", async () => done({ householdId: "ok" }));
  assert.deepEqual(retry, { result: "DONE", householdId: "ok" });
});

test("the result is kept for at least 24 hours (FR-35)", async () => {
  await runOnce(db, clock, "ana", "r1", async () => done({ householdId: "h1" }));
  clock.advance(24 * 3600 + 60);
  const retry = await runOnce(db, clock, "ana", "r1", async () => { throw new Error("must not run"); });
  assert.deepEqual(retry, { result: "DONE", householdId: "h1" });
});

test("after 48 hours the stored result is no longer used", async () => {
  assert.equal(OPERATION_RESULT_KEEP_HOURS, 48);
  await runOnce(db, clock, "ana", "r1", async () => done({ householdId: "old" }));
  clock.advance(48 * 3600 + 60);
  const again = await runOnce(db, clock, "ana", "r1", async () => done({ householdId: "new" }));
  assert.deepEqual(again, { result: "DONE", householdId: "new" });
});
