import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { Timestamp } from "firebase-admin/firestore";
import { ensureHousehold } from "../src/operations/ensureHousehold";
import { inviteCode } from "../src/operations/inviteCode";
import { recordFailure } from "../src/core/attempts";
import { CODE_ALPHABET } from "../src/core/codes";
import { FakeClock } from "./support/fakeClock";
import { clearAll, testDb } from "./support/db";

const db = testDb();
let clock: FakeClock;
beforeEach(async () => {
  await clearAll();
  clock = new FakeClock();
});

const data = async (path: string) => (await db.doc(path).get()).data();
const count = async (collection: string) => (await db.collection(collection).get()).size;

test("the first request creates the household of one person with its counter and pointer (FR-5)", async () => {
  const result = await ensureHousehold(db, clock, "ana");

  assert.equal(result.result, "DONE");
  assert.equal(result.householdId, "ana");
  assert.deepEqual((await data("households/ana"))!.members, ["ana"]);
  assert.deepEqual(await data("households/ana/meta/count"), { visible: 0 });
  assert.deepEqual(await data("memberships/ana"), { householdId: "ana" });
});

test("and it creates her invite code, valid for 24 hours, stored for her and for the lookup (FR-5, FR-7)", async () => {
  const result = await ensureHousehold(db, clock, "ana");

  assert.equal(result.inviteCode!.length, 8);
  assert.equal(result.inviteExpiresAt, "2026-12-17T10:00:00.000Z");
  const mine = await data("users/ana/private/invite");
  assert.equal(mine!.code, result.inviteCode);
  assert.equal((mine!.expiresAt as Timestamp).toDate().toISOString(), "2026-12-17T10:00:00.000Z");
  const lookup = await data(`invites/${result.inviteCode}`);
  assert.equal(lookup!.ownerUid, "ana");
  assert.equal((lookup!.expiresAt as Timestamp).toDate().toISOString(), "2026-12-17T10:00:00.000Z");
});

test("repeating the request, even much later, returns the same household and code and creates nothing (FR-6)", async () => {
  const first = await ensureHousehold(db, clock, "ana");
  clock.advance(3600);
  const again = await ensureHousehold(db, clock, "ana");

  assert.deepEqual(again, first);
  assert.equal(await count("households"), 1);
  assert.equal(await count("invites"), 1);
  assert.equal(await count("memberships"), 1);
});

test("the same request from two devices at once gives one household and one code (FR-6)", async () => {
  const results = await Promise.all(Array.from({ length: 5 }, () => ensureHousehold(db, clock, "ana")));

  assert.equal(new Set(results.map((r) => r.inviteCode)).size, 1);
  assert.equal(await count("households"), 1);
  assert.equal(await count("invites"), 1);
});

test("two people get two different households and codes", async () => {
  const ana = await ensureHousehold(db, clock, "ana");
  const ben = await ensureHousehold(db, clock, "ben");

  assert.notEqual(ana.householdId, ben.householdId);
  assert.notEqual(ana.inviteCode, ben.inviteCode);
});

test("a code that is already taken by someone else is never reused: another one is drawn (FR-7)", async () => {
  const ana = await ensureHousehold(db, clock, "ana");
  const codes = [ana.inviteCode!, ana.inviteCode!, "ZZZZ2222"];
  const ben = await ensureHousehold(db, clock, "ben", { newCode: () => codes.shift()! });

  assert.equal(ben.inviteCode, "ZZZZ2222");
  assert.equal((await data(`invites/${ana.inviteCode}`))!.ownerUid, "ana");
});

test("while the account is being deleted the answer is busy and nothing is created (FR-33)", async () => {
  await db.doc("pendingDeletions/ana").set({ requestId: "r", startedAt: Timestamp.now() });

  assert.deepEqual(await ensureHousehold(db, clock, "ana"), { result: "BUSY" });
  assert.equal(await count("households"), 0);
  assert.equal(await count("memberships"), 0);
});

test("asking for the code returns the valid one and changes nothing (FR-6)", async () => {
  const created = await ensureHousehold(db, clock, "ana");
  clock.advance(7200);

  const result = await inviteCode(db, clock, "ana", false);

  assert.deepEqual(result, { result: "DONE", householdId: "ana", inviteCode: created.inviteCode, inviteExpiresAt: created.inviteExpiresAt });
});

test("a person without a household gets it created first when she asks for the code (FR-5)", async () => {
  const result = await inviteCode(db, clock, "ana", false);

  assert.equal(result.result, "DONE");
  assert.equal(result.inviteCode!.length, 8);
  assert.equal(await count("households"), 1);
});

test("asking for a new code replaces the old one at that very moment (FR-8)", async () => {
  const created = await ensureHousehold(db, clock, "ana");
  clock.advance(60);

  const renewed = await inviteCode(db, clock, "ana", true);

  assert.notEqual(renewed.inviteCode, created.inviteCode);
  assert.equal(renewed.inviteExpiresAt, "2026-12-17T10:01:00.000Z");
  assert.equal((await db.doc(`invites/${created.inviteCode}`).get()).exists, false);
  assert.equal((await data(`invites/${renewed.inviteCode}`))!.ownerUid, "ana");
  assert.equal((await data("users/ana/private/invite"))!.code, renewed.inviteCode);
  assert.equal(await count("invites"), 1);
});

test("renewing twice at once leaves exactly one valid code (FR-8)", async () => {
  await ensureHousehold(db, clock, "ana");
  await Promise.all([inviteCode(db, clock, "ana", true), inviteCode(db, clock, "ana", true)]);

  assert.equal(await count("invites"), 1);
  const mine = (await data("users/ana/private/invite"))!.code;
  assert.equal((await data(`invites/${mine}`))!.ownerUid, "ana");
});

test("an expired code is not renewed by itself: the same one comes back, already expired (FR-9)", async () => {
  const created = await ensureHousehold(db, clock, "ana");
  clock.advance(25 * 3600);

  const result = await inviteCode(db, clock, "ana", false);

  assert.equal(result.inviteCode, created.inviteCode);
  assert.equal(result.inviteExpiresAt, created.inviteExpiresAt);
  assert.equal(await count("invites"), 1);
});

test("once asked for, an expired code is renewed (FR-9)", async () => {
  const created = await ensureHousehold(db, clock, "ana");
  clock.advance(25 * 3600);

  const renewed = await inviteCode(db, clock, "ana", true);

  assert.notEqual(renewed.inviteCode, created.inviteCode);
  assert.equal(renewed.inviteExpiresAt, "2026-12-18T11:00:00.000Z");
});

test("while linked, asking for the code or a new one is not possible and nothing changes (FR-10)", async () => {
  await ensureHousehold(db, clock, "ana");
  await db.doc("households/ana").update({ members: ["ana", "ben"] });
  const before = await data("users/ana/private/invite");

  assert.deepEqual(await inviteCode(db, clock, "ana", false), { result: "NOT_POSSIBLE" });
  assert.deepEqual(await inviteCode(db, clock, "ana", true), { result: "NOT_POSSIBLE" });
  assert.deepEqual(await data("users/ana/private/invite"), before);
});

test("after unlinking, with no code, she gets a new one when she asks (FR-10)", async () => {
  await ensureHousehold(db, clock, "ana");
  await db.doc("users/ana/private/invite").delete();
  const lookups = await db.collection("invites").get();
  await Promise.all(lookups.docs.map((d) => d.ref.delete()));

  const result = await inviteCode(db, clock, "ana", false);

  assert.equal(result.result, "DONE");
  assert.equal(result.inviteCode!.length, 8);
  assert.equal(await count("invites"), 1);
});

test("the code can be asked for even when the person is blocked from linking (FR-11)", async () => {
  await ensureHousehold(db, clock, "ana");
  for (let i = 0; i < 5; i++) await recordFailure(db, clock, "ana", "x");

  assert.equal((await inviteCode(db, clock, "ana", false)).result, "DONE");
  assert.equal((await inviteCode(db, clock, "ana", true)).result, "DONE");
});

test("while the account is being deleted, asking for the code is busy (FR-33)", async () => {
  await ensureHousehold(db, clock, "ana");
  await db.doc("pendingDeletions/ana").set({ requestId: "r", startedAt: Timestamp.now() });

  assert.deepEqual(await inviteCode(db, clock, "ana", false), { result: "BUSY" });
});

test("the codes that come out use the alphabet", async () => {
  const result = await ensureHousehold(db, clock, "ana");
  for (const ch of result.inviteCode!) assert.ok(CODE_ALPHABET.includes(ch));
});
