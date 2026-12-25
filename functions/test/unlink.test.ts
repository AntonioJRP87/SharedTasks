import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { type DocumentData, Timestamp } from "firebase-admin/firestore";
import { unlink, unlinkedHouseholdId } from "../src/operations/unlink";
import { link } from "../src/operations/link";
import { inviteCode } from "../src/operations/inviteCode";
import { ensureHousehold } from "../src/operations/ensureHousehold";
import { copyTasks } from "../src/core/copy";
import { runOnce } from "../src/core/idempotency";
import { acquireAll } from "../src/core/locks";
import { FakeClock } from "./support/fakeClock";
import { clearAll, dump, testDb } from "./support/db";

const db = testDb();
let clock: FakeClock;
let shared: string; // the household of the pair

const at = Timestamp.fromDate(new Date("2026-12-01T08:00:00Z"));
const task = (title: string, responsible: string, extra: DocumentData = {}): DocumentData => ({
  title, responsible, status: "PENDING", createdBy: responsible === "BOTH" ? "ana" : responsible, createdAt: at, deletedAt: null, ...extra,
});
async function addTask(hid: string, id: string, data: DocumentData) {
  await db.doc(`households/${hid}/tasks/${id}`).set(data);
  await db.doc(`households/${hid}/tasks/${id}/activity/a1`).set({ kind: "CREATED", by: data.createdBy, at, detail: null });
  const count = (await db.doc(`households/${hid}/meta/count`).get()).data()!.visible as number;
  await db.doc(`households/${hid}/meta/count`).set({ visible: count + 1 });
}

beforeEach(async () => {
  await clearAll();
  clock = new FakeClock();
  const ben = await ensureHousehold(db, clock, "ben");
  await ensureHousehold(db, clock, "ana");
  shared = (await link(db, clock, "ana", ben.inviteCode!, "setup")).householdId!;
  await addTask(shared, "mineA", task("ana's", "ana"));
  await addTask(shared, "mineB", task("ben's", "ben"));
  await addTask(shared, "both", task("both", "BOTH"));
});

const pointer = async (uid: string) => (await db.doc(`memberships/${uid}`).get()).data()!.householdId as string;
const tasksOf = async (hid: string) => (await db.collection(`households/${hid}/tasks`).get()).docs.map((d) => d.id).sort();
const members = async (hid: string) => (await db.doc(`households/${hid}`).get()).data()!.members as string[];

test("each person ends alone in a household of their own (FR-21)", async () => {
  const result = await unlink(db, clock, "ana", "r1");

  assert.equal(result.result, "DONE");
  assert.equal(result.householdId, await pointer("ana"));
  assert.notEqual(await pointer("ana"), await pointer("ben"));
  assert.deepEqual(await members(await pointer("ana")), ["ana"]);
  assert.deepEqual(await members(await pointer("ben")), ["ben"]);
});

test("each keeps their own tasks and gets a copy of those of both with themselves as the only responsible (FR-21)", async () => {
  await unlink(db, clock, "ana", "r1");
  const [a, b] = [await pointer("ana"), await pointer("ben")];

  assert.deepEqual(await tasksOf(a), ["both", "mineA"]);
  assert.deepEqual(await tasksOf(b), ["both", "mineB"]);
  assert.equal((await db.doc(`households/${a}/tasks/both`).get()).data()!.responsible, "ana");
  assert.equal((await db.doc(`households/${b}/tasks/both`).get()).data()!.responsible, "ben");
  assert.equal((await db.doc(`households/${a}/tasks/mineA`).get()).data()!.responsible, "ana");
});

test("their history and activity come with each task, and the counters are right (FR-21)", async () => {
  await unlink(db, clock, "ben", "r1");
  for (const uid of ["ana", "ben"]) {
    const hid = await pointer(uid);
    assert.equal((await db.doc(`households/${hid}/tasks/both/activity/a1`).get()).exists, true);
    assert.deepEqual((await db.doc(`households/${hid}/meta/count`).get()).data(), { visible: 2 });
  }
});

test("the old household is retired, so nobody reaches it any more (FR-22)", async () => {
  await unlink(db, clock, "ana", "r1");
  assert.ok((await db.doc(`households/${shared}`).get()).data()!.retiredAt);
});

test("nothing is written that could notify the partner: only households and pointers change (FR-22)", async () => {
  const before = await dump(db);
  await unlink(db, clock, "ana", "r1");
  const after = await dump(db);

  const changed = Object.keys(after).filter((p) => JSON.stringify(after[p]) !== JSON.stringify(before[p]));
  const removed = Object.keys(before).filter((p) => !(p in after));
  assert.deepEqual(removed, []);
  for (const path of changed) assert.match(path, /^(households|memberships)\//, path);
  assert.equal(Object.keys(after).some((p) => p.startsWith("users/ben/") && !(p in before)), false);
});

test("without a partner it says so and changes nothing (FR-23)", async () => {
  await unlink(db, clock, "ana", "r1");
  const before = await dump(db);

  assert.deepEqual(await unlink(db, clock, "ana", "r2"), { result: "NO_PARTNER" });
  assert.deepEqual(await dump(db), before);
});

test("a person who never had a household gets one and is told she has no partner (FR-5, FR-23)", async () => {
  assert.deepEqual(await unlink(db, clock, "newbie", "r1"), { result: "NO_PARTNER" });
});

test("a deleted task, still inside its undo window, is not kept by anyone (FR-30)", async () => {
  await addTask(shared, "gone", task("gone", "BOTH", { deletedAt: at }));
  await unlink(db, clock, "ana", "r1");
  for (const uid of ["ana", "ben"]) assert.equal((await tasksOf(await pointer(uid))).includes("gone"), false);
});

test("each new household has no invite code: it is only made when it is asked for (FR-10)", async () => {
  await unlink(db, clock, "ana", "r1");
  assert.equal((await db.collection("invites").get()).size, 0);
});

test("the same request again returns the same result and changes nothing (FR-35)", async () => {
  const first = await runOnce(db, clock, "ana", "r1", () => unlink(db, clock, "ana", "r1"));
  const before = await dump(db);
  const retry = await runOnce(db, clock, "ana", "r1", () => unlink(db, clock, "ana", "r1"));
  assert.deepEqual(retry, first);
  assert.deepEqual(await dump(db), before);
});

test("if the function died right after the switch, the retry says DONE, not 'no partner' (FR-35)", async () => {
  const first = await unlink(db, clock, "ana", "r1");
  assert.deepEqual(await unlink(db, clock, "ana", "r1"), first);
});

test("a retry after the copies were made but before the switch keeps each task once (FR-33)", async () => {
  const [mine, his] = [unlinkedHouseholdId("ana", "r1", "ana"), unlinkedHouseholdId("ana", "r1", "ben")];
  await copyTasks(db, mine, [{ householdId: shared, tag: "ana", transformTask: (t) => (t.responsible === "ben" ? null : { ...t, responsible: "ana" }) }]);

  await unlink(db, clock, "ana", "r1");

  assert.equal(await pointer("ana"), mine);
  assert.equal(await pointer("ben"), his);
  assert.deepEqual(await tasksOf(mine), ["both", "mineA"]);
});

test("a failure before the switch leaves everything as it was, and the retry finishes it (FR-33)", async () => {
  const before = await dump(db, ["attempts_accounts", "attempts_codes", "locks", "operations"]);
  await assert.rejects(unlink(db, clock, "ana", "r1", { beforeSwitch: async () => { throw new Error("boom"); } }), /boom/);

  assert.equal(await pointer("ana"), shared);
  assert.equal(await pointer("ben"), shared);
  assert.deepEqual(await members(shared), (before[`households/${shared}`] as { members: string[] }).members);
  assert.equal((await db.doc(`households/${shared}`).get()).data()!.retiredAt, undefined);
  assert.equal((await db.collection("locks").get()).size, 0);

  assert.equal((await unlink(db, clock, "ana", "r1")).result, "DONE");
});

test("if the pair changed while it was being built, nothing is switched and it says there is no partner (FR-33, FR-37)", async () => {
  const answer = await unlink(db, clock, "ana", "r1", {
    beforeSwitch: async () => { await db.doc("memberships/ben").set({ householdId: "elsewhere" }); },
  });
  assert.deepEqual(answer, { result: "NO_PARTNER" });
  assert.equal(await pointer("ana"), shared);
});

test("if another operation holds the pair, it is busy and nothing changes (FR-36)", async () => {
  await acquireAll(db, clock, ["u_ben"], "someone-else");
  const before = await dump(db);
  assert.deepEqual(await unlink(db, clock, "ana", "r1"), { result: "BUSY" });
  assert.deepEqual(await dump(db), before);
});

test("the locks are released at the end, also when there is no partner", async () => {
  await unlink(db, clock, "ana", "r1");
  await unlink(db, clock, "ana", "r2");
  assert.equal((await db.collection("locks").get()).size, 0);
});

test("both unlinking at the same time: one does it, the other is busy or finds no partner, and nobody is in two households (FR-37)", async () => {
  const results = await Promise.all([unlink(db, clock, "ana", "ra"), unlink(db, clock, "ben", "rb")]);

  assert.equal(results.filter((r) => r.result === "DONE").length, 1);
  assert.ok(results.every((r) => ["DONE", "BUSY", "NO_PARTNER"].includes(r.result)));
  assert.notEqual(await pointer("ana"), await pointer("ben"));
  const live = (await db.collection("households").get()).docs.filter((d) => !d.data().retiredAt);
  assert.equal(live.length, 2);
  for (const home of live) assert.equal(home.data().members.length, 1);
});

test("while the account is being deleted, unlinking is busy (FR-33)", async () => {
  await db.doc("pendingDeletions/ana").set({ requestId: "x", startedAt: Timestamp.now() });
  assert.deepEqual(await unlink(db, clock, "ana", "r1"), { result: "BUSY" });
});

test("they can link again right away, without any wait (FR-24)", async () => {
  await unlink(db, clock, "ana", "r1");
  const code = (await inviteCode(db, clock, "ben", false)).inviteCode!;
  const result = await link(db, clock, "ana", code, "again");
  assert.equal(result.result, "DONE");
  assert.deepEqual((await members(result.householdId!)).sort(), ["ana", "ben"]);
});

test("unlinking and linking again keeps the tasks steady: after the first round copies belong to one person each (FR-24)", async () => {
  for (let cycle = 0; cycle < 3; cycle++) {
    await unlink(db, clock, "ana", `u${cycle}`);
    const code = (await inviteCode(db, clock, "ben", false)).inviteCode!;
    const result = await link(db, clock, "ana", code, `l${cycle}`);
    assert.equal(result.result, "DONE");
    assert.deepEqual((await db.doc(`households/${result.householdId}/meta/count`).get()).data(), { visible: 4 });
  }
});

test("a household of tasks of both that would be over 500 once linked again is refused when linking, so no household passes 500 (FR-24, FR-12, FR-13)", async () => {
  const writer = db.bulkWriter();
  for (let i = 0; i < 300; i++) void writer.set(db.doc(`households/${shared}/tasks/bulk${i}`), task(`bulk ${i}`, "BOTH"));
  await writer.close();
  await db.doc(`households/${shared}/meta/count`).set({ visible: 303 });

  await unlink(db, clock, "ana", "u1");
  const visible = async (uid: string) => (await db.doc(`households/${await pointer(uid)}/meta/count`).get()).data()!.visible as number;
  assert.deepEqual([await visible("ana"), await visible("ben")], [302, 302]);

  const code = (await inviteCode(db, clock, "ben", false)).inviteCode!;
  assert.deepEqual(await link(db, clock, "ana", code, "l1"), { result: "TOO_LARGE" });
  assert.deepEqual([await visible("ana"), await visible("ben")], [302, 302]);
});

test("two different pairs using the same request id get different households (FR-35)", async () => {
  const eve = await ensureHousehold(db, clock, "eve");
  await ensureHousehold(db, clock, "dan");
  await link(db, clock, "dan", eve.inviteCode!, "setup2");

  const a = await unlink(db, clock, "ana", "same");
  const d = await unlink(db, clock, "dan", "same");

  assert.equal(a.result, "DONE");
  assert.equal(d.result, "DONE");
  assert.notEqual(a.householdId, d.householdId);
  assert.notEqual(await pointer("ana"), await pointer("dan"));
});

test("if the partner left while it waited for the locks, there is no partner and nothing changes (FR-23)", async () => {
  // the partner pointer is gone by the time the locks are taken: simulated by shrinking the household first
  await db.doc(`households/${shared}`).update({ members: ["ana"] });
  const before = await dump(db);
  assert.deepEqual(await unlink(db, clock, "ana", "r1"), { result: "NO_PARTNER" });
  assert.deepEqual(await dump(db), before);
});

const lockIds = async () => (await db.collection("locks").get()).docs.map((d) => d.id);

test("both households being built are locked until the switch, so the cleanup cannot take them for orphans (FR-39, FR-40)", async () => {
  let during: string[] = [];
  await unlink(db, clock, "ana", "r1", { beforeSwitch: async () => { during = await lockIds(); } });

  for (const person of ["ana", "ben"]) assert.ok(during.includes(`h_${unlinkedHouseholdId("ana", "r1", person)}`), person);
  assert.deepEqual(await lockIds(), []);
});
