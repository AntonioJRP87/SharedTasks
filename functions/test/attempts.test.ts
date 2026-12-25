import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import {
  ACCOUNT_FAILURE_LIMIT, BLOCK_SECONDS, CODE_FAILURE_LIMIT,
  blockedSecondsLeft, isCodeBlocked, recordFailure, resetAccount,
} from "../src/core/attempts";
import { FakeClock } from "./support/fakeClock";
import { clearAll, testDb } from "./support/db";

const db = testDb();
let clock: FakeClock;
beforeEach(async () => {
  await clearAll();
  clock = new FakeClock();
});

const fail = async (uid: string, code: string, times = 1) => {
  for (let i = 0; i < times; i++) await recordFailure(db, clock, uid, code);
};

test("the limits are 5 failures for a person and 20 for a typed text, each blocking for 15 minutes", () => {
  assert.equal(ACCOUNT_FAILURE_LIMIT, 5);
  assert.equal(CODE_FAILURE_LIMIT, 20);
  assert.equal(BLOCK_SECONDS, 900);
});

test("a person who never failed is not blocked", async () => {
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 0);
  assert.equal(await isCodeBlocked(db, clock, "h1"), false);
});

test("four failures in a row do not block (FR-17)", async () => {
  await fail("ana", "x", 4);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 0);
});

test("the fifth failure in a row blocks the person for 15 minutes (FR-17)", async () => {
  await fail("ana", "x", 5);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 900);
});

test("the time left goes down with the clock and reaches zero after 15 minutes", async () => {
  await fail("ana", "x", 5);
  clock.advance(600);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 300);
  clock.advance(299);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 1);
  clock.advance(1);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 0);
});

test("failures during a block neither count nor extend it (FR-19)", async () => {
  await fail("ana", "x", 5);
  clock.advance(300);
  await fail("ana", "x", 10);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 600);
  clock.advance(600);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 0);
});

test("when the block ends the person starts again from zero (FR-19)", async () => {
  await fail("ana", "x", 5);
  clock.advance(900);
  await fail("ana", "x", 4);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 0);
  await fail("ana", "x", 1);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 900);
});

test("a successful link puts the failures of the person back to zero (FR-19)", async () => {
  await fail("ana", "x", 4);
  await resetAccount(db, "ana");
  await fail("ana", "x", 4);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 0);
});

test("the failures are of each person alone", async () => {
  await fail("ana", "x", 5);
  assert.equal(await blockedSecondsLeft(db, clock, "ben"), 0);
});

test("20 failures on the same text from different people block that text for 15 minutes (FR-18)", async () => {
  for (let i = 0; i < 19; i++) await fail(`u${i}`, "same", 1);
  assert.equal(await isCodeBlocked(db, clock, "same"), false);
  await fail("u19", "same", 1);
  assert.equal(await isCodeBlocked(db, clock, "same"), true);
  assert.equal(await isCodeBlocked(db, clock, "other"), false);
});

test("a blocked text is free again after 15 minutes and counts from zero (FR-19)", async () => {
  for (let i = 0; i < 20; i++) await fail(`u${i}`, "same", 1);
  clock.advance(899);
  assert.equal(await isCodeBlocked(db, clock, "same"), true);
  clock.advance(1);
  assert.equal(await isCodeBlocked(db, clock, "same"), false);
  for (let i = 0; i < 19; i++) await fail(`v${i}`, "same", 1);
  assert.equal(await isCodeBlocked(db, clock, "same"), false);
});

test("failures on a blocked text do not extend its block, but they still count against the person (FR-18, FR-19)", async () => {
  for (let i = 0; i < 20; i++) await fail(`u${i}`, "same", 1);
  clock.advance(500);
  await fail("late", "same", 3);
  assert.equal(await blockedSecondsLeft(db, clock, "late"), 0);
  await fail("late", "same", 2);
  assert.equal(await blockedSecondsLeft(db, clock, "late"), 900);
  clock.advance(400);
  assert.equal(await isCodeBlocked(db, clock, "same"), false);
});

test("the counters live in the database, so they cannot be skipped by changing device or reinstalling (FR-20)", async () => {
  await fail("ana", "typed", 5);
  const account = await db.collection("attempts_accounts").doc("ana").get();
  const code = await db.collection("attempts_codes").doc("typed").get();
  assert.equal(account.data()!.failures, 5);
  assert.equal(code.data()!.failures, 5);
});

test("at the same time, only the failures before the block count (FR-19)", async () => {
  await Promise.all(Array.from({ length: 12 }, () => recordFailure(db, clock, "ana", "x")));
  const account = await db.collection("attempts_accounts").doc("ana").get();
  assert.equal(account.data()!.failures, 5);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 900);
});

test("well after a block has ended the time left is zero, never negative", async () => {
  await fail("ana", "x", 5);
  clock.advance(5000);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 0);
});

test("a fraction of a second left counts as a whole second, so a blocked person is never told zero", async () => {
  await fail("ana", "x", 5);
  clock.advance(899.4);
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 1);
});
