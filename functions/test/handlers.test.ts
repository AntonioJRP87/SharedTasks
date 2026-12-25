import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { HttpsError } from "firebase-functions/v2/https";
import { makeHandlers } from "../src/handlers";
import type { SessionAuth } from "../src/core/guard";
import { FakeClock } from "./support/fakeClock";
import { clearAccounts, clearAll, dump, testAuth, testDb } from "./support/db";

const db = testDb();
const auth = testAuth();
let clock: FakeClock;
let handlers: ReturnType<typeof makeHandlers>;

/** A session as the callable layer gives it. `recent` is whether she logged in within the last 5 minutes. */
const session = (uid: string, recent = true): SessionAuth => ({
  uid,
  token: { auth_time: Math.floor(clock.now().getTime() / 1000) - (recent ? 10 : 3600) },
});
const as = (uid: string, data: unknown = {}, recent = true) => ({ auth: session(uid, recent), data });
const failsWith = (expected: string) => (error: unknown) => error instanceof HttpsError && error.code === expected;

beforeEach(async () => {
  await clearAll();
  await clearAccounts();
  clock = new FakeClock();
  handlers = makeHandlers({ db, auth, clock });
  for (const uid of ["ana", "ben"]) await auth.createUser({ uid });
});

// ——— session (FR-1, FR-2) ———

for (const name of ["ensureHousehold", "inviteCode", "link", "unlink", "deleteAccount"] as const) {
  test(`${name}: without a session it fails as unauthenticated and writes nothing (FR-2)`, async () => {
    await assert.rejects(handlers[name]({ auth: undefined, data: { requestId: "r1", code: "ABCDEFGH" } }), failsWith("unauthenticated"));
    assert.deepEqual(await dump(db, []), {});
  });
}

for (const name of ["ensureHousehold", "inviteCode", "link", "unlink", "deleteAccount"] as const) {
  test(`${name}: a request id that is missing or not valid is rejected as invalid-argument and writes nothing`, async () => {
    const bad: unknown[] = [{ code: "ABCDEFGH" }, { code: "ABCDEFGH", requestId: "" }, { code: "ABCDEFGH", requestId: 5 }, { code: "ABCDEFGH", requestId: "has space" }, null, "text"];
    for (const data of bad) await assert.rejects(handlers[name]({ auth: session("ana"), data }), failsWith("invalid-argument"));
    assert.deepEqual(await dump(db, []), {});
  });
}

// ——— ensureHousehold (FR-5, FR-6) ———

test("ensureHousehold: gives the household and the code, and a retry with the same id gives the same (FR-5, FR-35)", async () => {
  const first = await handlers.ensureHousehold(as("ana", { requestId: "r1" }));
  assert.equal(first.result, "DONE");
  assert.equal(first.householdId, "ana");
  assert.match(first.inviteCode!, /^[A-Z2-9]{8}$/);

  assert.deepEqual(await handlers.ensureHousehold(as("ana", { requestId: "r1" })), first);
  assert.deepEqual(await handlers.ensureHousehold(as("ana", { requestId: "r2" })), first);
});

test("what is stored for retries holds no invite code (the plan: results keep no codes)", async () => {
  await handlers.ensureHousehold(as("ana", { requestId: "r1" }));
  await handlers.inviteCode(as("ana", { requestId: "r2", regenerate: true }));
  for (const doc of (await db.collection("operations").get()).docs) {
    assert.equal(JSON.stringify(doc.data()).includes("inviteCode"), false, doc.id);
    assert.equal(doc.data().result.inviteExpiresAt, undefined, doc.id);
  }
  assert.equal((await db.collection("operations").get()).size, 2);
});

test("the person is the one of the session, never one named in the data (FR-1)", async () => {
  const result = await handlers.ensureHousehold(as("ana", { requestId: "r1", uid: "ben", ownerUid: "ben" }));
  assert.equal(result.householdId, "ana");
  assert.equal((await db.doc("memberships/ben").get()).exists, false);
});

// ——— inviteCode (FR-8) ———

test("inviteCode: asking gives the same code, asking for a new one changes it, and its retry does not change it again (FR-6, FR-8, FR-35)", async () => {
  const mine = await handlers.ensureHousehold(as("ana", { requestId: "r1" }));

  assert.equal((await handlers.inviteCode(as("ana", { requestId: "r2" }))).inviteCode, mine.inviteCode);

  const fresh = await handlers.inviteCode(as("ana", { requestId: "r3", regenerate: true }));
  assert.equal(fresh.result, "DONE");
  assert.notEqual(fresh.inviteCode, mine.inviteCode);

  const retry = await handlers.inviteCode(as("ana", { requestId: "r3", regenerate: true }));
  assert.equal(retry.inviteCode, fresh.inviteCode);
  assert.equal((await db.doc(`invites/${mine.inviteCode}`).get()).exists, false);
});

test("inviteCode: regenerate must be a boolean when present", async () => {
  await assert.rejects(handlers.inviteCode(as("ana", { requestId: "r1", regenerate: "yes" })), failsWith("invalid-argument"));
});

// ——— link (FR-14) ———

test("link: links with the code typed, and a retry gives the same answer without doing it again (FR-14, FR-35)", async () => {
  const ben = await handlers.ensureHousehold(as("ben", { requestId: "b1" }));
  await handlers.ensureHousehold(as("ana", { requestId: "a1" }));

  const first = await handlers.link(as("ana", { requestId: "r1", code: ben.inviteCode }));
  assert.equal(first.result, "DONE");
  assert.deepEqual(await handlers.link(as("ana", { requestId: "r1", code: ben.inviteCode })), first);

  const pointers = [(await db.doc("memberships/ana").get()).data(), (await db.doc("memberships/ben").get()).data()];
  assert.deepEqual(pointers[0], pointers[1]);
  assert.equal(pointers[0]!.householdId, first.householdId);
});

test("link: a wrong code is NOT_POSSIBLE, and the code must be text (FR-16)", async () => {
  await handlers.ensureHousehold(as("ana", { requestId: "a1" }));
  assert.deepEqual(await handlers.link(as("ana", { requestId: "r1", code: "WRONGCOD" })), { result: "NOT_POSSIBLE" });
  await assert.rejects(handlers.link(as("ana", { requestId: "r2", code: 12 })), failsWith("invalid-argument"));
  await assert.rejects(handlers.link(as("ana", { requestId: "r3", code: "X".repeat(200) })), failsWith("invalid-argument"));
});

test("link: after five failures it answers BLOCKED with the seconds left, as data (FR-17)", async () => {
  await handlers.ensureHousehold(as("ana", { requestId: "a1" }));
  for (let i = 0; i < 5; i++) await handlers.link(as("ana", { requestId: `f${i}`, code: "WRONGCOD" }));
  const blocked = await handlers.link(as("ana", { requestId: "next", code: "WRONGCOD" }));
  assert.equal(blocked.result, "BLOCKED");
  assert.ok(blocked.retryAfterSeconds! > 0);
});

// ——— unlink (FR-21) ———

test("unlink: splits the pair; a retry gives the same answer; alone it says there is no partner (FR-21, FR-23, FR-35)", async () => {
  const ben = await handlers.ensureHousehold(as("ben", { requestId: "b1" }));
  await handlers.ensureHousehold(as("ana", { requestId: "a1" }));
  await handlers.link(as("ana", { requestId: "l1", code: ben.inviteCode }));

  const first = await handlers.unlink(as("ana", { requestId: "u1" }));
  assert.equal(first.result, "DONE");
  assert.deepEqual(await handlers.unlink(as("ana", { requestId: "u1" })), first);
  assert.notEqual((await db.doc("memberships/ana").get()).data()!.householdId, (await db.doc("memberships/ben").get()).data()!.householdId);

  assert.deepEqual(await handlers.unlink(as("ana", { requestId: "u2" })), { result: "NO_PARTNER" });
});

// ——— deleteAccount (FR-25) ———

test("deleteAccount: without a recent login it answers RECENT_LOGIN_REQUIRED and changes nothing (FR-25)", async () => {
  await handlers.ensureHousehold(as("ana", { requestId: "a1" }));
  const before = await dump(db, []);

  assert.deepEqual(await handlers.deleteAccount(as("ana", { requestId: "d1" }, false)), { result: "RECENT_LOGIN_REQUIRED" });

  assert.deepEqual(await dump(db, []), before);
  assert.equal(await auth.getUser("ana").then(() => true, () => false), true);
});

test("deleteAccount: with a recent login it deletes everything, identity included, and keeps nothing under her id (FR-26 to FR-28)", async () => {
  await handlers.ensureHousehold(as("ana", { requestId: "a1" }));

  assert.deepEqual(await handlers.deleteAccount(as("ana", { requestId: "d1" })), { result: "DONE" });

  assert.equal(await auth.getUser("ana").then(() => true, () => false), false);
  for (const path of Object.keys(await dump(db, []))) assert.equal(path.includes("ana"), false, path);
  assert.equal((await db.collection("operations").get()).size, 0);
});

test("deleteAccount: asking again after it is done is harmless: nothing is left and nothing new stays (FR-33)", async () => {
  await handlers.ensureHousehold(as("ana", { requestId: "a1" }));
  await handlers.deleteAccount(as("ana", { requestId: "d1" }));
  assert.deepEqual(await handlers.deleteAccount(as("ana", { requestId: "d1" })), { result: "DONE" });
  assert.deepEqual(await dump(db, []), {});
});

// ——— logging (NFR-3) ———

test("a failure inside an operation reaches the caller as an internal error with no detail", async () => {
  const broken = makeHandlers({ db, auth, clock: { now: () => { throw new Error("secret detail ana"); } } });
  await assert.rejects(broken.ensureHousehold(as("ana", { requestId: "r1" })), (error: unknown) =>
    error instanceof HttpsError && error.code === "internal" && !error.message.includes("secret"));
});
