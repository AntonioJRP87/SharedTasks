import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { LOCK_LEASE_SECONDS, acquireAll, codeKey, householdKey, release, userKey } from "../src/core/locks";
import { FakeClock } from "./support/fakeClock";
import { clearAll, testDb } from "./support/db";

const db = testDb();
let clock: FakeClock;
beforeEach(async () => {
  await clearAll();
  clock = new FakeClock();
});

test("keys tell apart a person, a code and a household", () => {
  assert.equal(userKey("ana"), "u_ana");
  assert.equal(codeKey("ab12"), "c_ab12");
  assert.equal(householdKey("h1"), "h_h1");
});

test("all the locks are taken together (FR-36)", async () => {
  assert.equal(await acquireAll(db, clock, [userKey("ana"), userKey("ben"), householdKey("h1")], "r1"), true);
  const stored = await db.collection("locks").get();
  assert.deepEqual(stored.docs.map((d) => d.id).sort(), ["h_h1", "u_ana", "u_ben"]);
});

test("if one lock is held by another request, none is taken and the answer is busy (FR-36)", async () => {
  await acquireAll(db, clock, [userKey("ben")], "r1");

  assert.equal(await acquireAll(db, clock, [userKey("ana"), userKey("ben")], "r2"), false);

  const stored = await db.collection("locks").get();
  assert.deepEqual(stored.docs.map((d) => d.id), ["u_ben"]);
});

test("the same request can take its own locks again (a retry)", async () => {
  await acquireAll(db, clock, [userKey("ana")], "r1");
  assert.equal(await acquireAll(db, clock, [userKey("ana"), householdKey("h1")], "r1"), true);
});

test("a lock expires by itself after 60 seconds if its holder died", async () => {
  assert.equal(LOCK_LEASE_SECONDS, 60);
  await acquireAll(db, clock, [userKey("ana")], "r1");

  clock.advance(59);
  assert.equal(await acquireAll(db, clock, [userKey("ana")], "r2"), false);
  clock.advance(2);
  assert.equal(await acquireAll(db, clock, [userKey("ana")], "r2"), true);
});

test("releasing frees the locks of that request only", async () => {
  await acquireAll(db, clock, [userKey("ana"), userKey("ben")], "r1");
  await release(db, [userKey("ana"), userKey("ben")], "someone-else");
  assert.equal((await db.collection("locks").get()).size, 2);

  await release(db, [userKey("ana"), userKey("ben")], "r1");
  assert.equal((await db.collection("locks").get()).size, 0);
  assert.equal(await acquireAll(db, clock, [userKey("ana")], "r2"), true);
});

test("repeated keys are taken once", async () => {
  assert.equal(await acquireAll(db, clock, [userKey("ana"), userKey("ana")], "r1"), true);
  assert.equal((await db.collection("locks").get()).size, 1);
});

test("two requests with crossed keys do not block each other forever: exactly one wins", async () => {
  const [a, b] = await Promise.all([
    acquireAll(db, clock, [userKey("ana"), userKey("ben")], "r1"),
    acquireAll(db, clock, [userKey("ben"), userKey("ana")], "r2"),
  ]);
  assert.deepEqual([a, b].sort(), [false, true]);
});

test("many requests for the same key at once: exactly one wins", async () => {
  const results = await Promise.all(
    Array.from({ length: 8 }, (_, i) => acquireAll(db, clock, [codeKey("abcd")], `r${i}`)),
  );
  assert.equal(results.filter(Boolean).length, 1);
});

test("requests for different keys do not disturb each other", async () => {
  const results = await Promise.all([
    acquireAll(db, clock, [userKey("ana")], "r1"),
    acquireAll(db, clock, [userKey("carl")], "r2"),
  ]);
  assert.deepEqual(results, [true, true]);
});
