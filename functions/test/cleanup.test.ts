import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { Timestamp } from "firebase-admin/firestore";
import { cleanup } from "../src/cleanup/cleanup";
import { deleteAccount } from "../src/operations/deleteAccount";
import { ensureHousehold } from "../src/operations/ensureHousehold";
import { link } from "../src/operations/link";
import { householdKey, userKey } from "../src/core/locks";
import { FakeClock } from "./support/fakeClock";
import { clearAccounts, clearAll, testAuth, testDb } from "./support/db";

const db = testDb();
const auth = testAuth();
let clock: FakeClock;
let shared: string;

const ts = (offsetSeconds: number) => Timestamp.fromDate(new Date(clock.now().getTime() + offsetSeconds * 1000));
const at = Timestamp.fromDate(new Date("2026-12-01T08:00:00Z"));

async function addTask(hid: string, id: string, deletedAt: Timestamp | null) {
  await db.doc(`households/${hid}/tasks/${id}`).set({ title: id, responsible: "ana", status: "PENDING", createdBy: "ana", createdAt: at, deletedAt });
  await db.doc(`households/${hid}/tasks/${id}/activity/a1`).set({ kind: "CREATED", by: "ana", at, detail: null });
  await db.doc(`households/${hid}/tasks/${id}/notices/n1`).set({ person: "ana", kind: "DUE", dueKey: "d", sentAt: at });
}
const exists = async (path: string) => (await db.doc(path).get()).exists;
const count = async (path: string) => (await db.collection(path).get()).size;
const lock = (key: string, offsetSeconds = 60) => db.doc(`locks/${key}`).set({ holder: "someone", expiresAt: ts(offsetSeconds) });
const run = (hooks = {}) => cleanup(db, auth, clock, hooks);
const identityExists = (uid: string) => auth.getUser(uid).then(() => true, () => false);

beforeEach(async () => {
  await clearAll();
  await clearAccounts();
  clock = new FakeClock();
  for (const uid of ["ana", "ben"]) await auth.createUser({ uid });
  const ben = await ensureHousehold(db, clock, "ben");
  await ensureHousehold(db, clock, "ana");
  shared = (await link(db, clock, "ana", ben.inviteCode!, "setup")).householdId!;
  // the households the link retired are deleted by the cleanup itself: start without them
  await run();
});

// ——— a) deleted tasks (FR-38) ———

test("a deleted task whose undo window is over is deleted with its activity and notices (FR-38)", async () => {
  await addTask(shared, "gone", ts(-11));
  await run();
  assert.equal(await exists(`households/${shared}/tasks/gone`), false);
  assert.equal(await count(`households/${shared}/tasks/gone/activity`), 0);
  assert.equal(await count(`households/${shared}/tasks/gone/notices`), 0);
});

test("the window is exactly 10 seconds: at 10 it is deleted, at 9 it is not (FR-38, FR-40)", async () => {
  await addTask(shared, "at10", ts(-10));
  await addTask(shared, "at9", ts(-9));
  await run();
  assert.equal(await exists(`households/${shared}/tasks/at10`), false);
  assert.equal(await exists(`households/${shared}/tasks/at9`), true);
  assert.equal(await count(`households/${shared}/tasks/at9/activity`), 1);
});

test("a task that is not deleted is never touched, however old (FR-40)", async () => {
  await addTask(shared, "alive", null);
  await db.doc(`households/${shared}/tasks/legacy`).set({ title: "no field at all", createdAt: at });
  await run();
  assert.equal(await exists(`households/${shared}/tasks/alive`), true);
  assert.equal(await count(`households/${shared}/tasks/alive/activity`), 1);
  assert.equal(await exists(`households/${shared}/tasks/legacy`), true);
});

test("a deleted task is deleted at most one hour after its window ends: the next hourly run takes it (FR-38)", async () => {
  await addTask(shared, "late", ts(-5)); // window ends in 5 s
  await run();
  assert.equal(await exists(`households/${shared}/tasks/late`), true);
  clock.advance(3600);
  await run();
  assert.equal(await exists(`households/${shared}/tasks/late`), false);
});

test("nothing of a household with a live lock is touched; once the lock is gone it is (FR-40)", async () => {
  await addTask(shared, "gone", ts(-60));
  await lock(householdKey(shared));
  await run();
  assert.equal(await exists(`households/${shared}/tasks/gone`), true);

  clock.advance(61); // the lock lapses by itself
  await run();
  assert.equal(await exists(`households/${shared}/tasks/gone`), false);
});

test("the task is undone just before it is deleted: it stays, with all its history (FR-40)", async () => {
  await addTask(shared, "undone", ts(-60));
  await run({ beforeTaskDelete: async (path: string) => { await db.doc(path).update({ deletedAt: null }); } });
  assert.equal(await exists(`households/${shared}/tasks/undone`), true);
  assert.equal(await count(`households/${shared}/tasks/undone/activity`), 1);
  assert.equal(await count(`households/${shared}/tasks/undone/notices`), 1);
});

test("the task is undone after its history was deleted but before it is: the task itself is never deleted (FR-40)", async () => {
  await addTask(shared, "undone", ts(-60));
  await run({ afterSubcollections: async () => { await db.doc(`households/${shared}/tasks/undone`).update({ deletedAt: null }); } });
  assert.equal(await exists(`households/${shared}/tasks/undone`), true);
});

test("a run that stops half way leaves no task half deleted, and the next run finishes (FR-40)", async () => {
  for (const id of ["a", "b", "c"]) await addTask(shared, id, ts(-60));
  let seen = 0;
  await assert.rejects(
    run({ afterTaskDelete: async () => { if (++seen === 1) throw new Error("boom"); } }),
    /boom/,
  );
  // every task is either completely gone or still a deleted one waiting for the next run
  for (const doc of (await db.collection(`households/${shared}/tasks`).get()).docs) {
    assert.notEqual(doc.data().deletedAt, null, doc.id);
  }

  await run();
  assert.equal(await count(`households/${shared}/tasks`), 0);
  assert.equal((await db.collectionGroup("activity").get()).size, 0);
  assert.equal((await db.collectionGroup("notices").get()).size, 0);
});

test("a run that stops inside a task, after its activity is deleted, is finished by the next one (FR-40)", async () => {
  await addTask(shared, "x", ts(-60));
  await assert.rejects(run({ afterSubcollections: async () => { throw new Error("boom"); } }), /boom/);
  assert.equal(await exists(`households/${shared}/tasks/x`), true); // still deleted-marked, invisible
  await run();
  assert.equal(await exists(`households/${shared}/tasks/x`), false);
});

test("a step that fails does not stop the other steps, and the failure is still reported (FR-40)", async () => {
  await addTask(shared, "gone", ts(-60));
  await db.doc("invites/OLDCODE1").set({ ownerUid: "zed", createdAt: ts(-90000), expiresAt: ts(-3600) });
  await assert.rejects(run({ beforeTaskDelete: async () => { throw new Error("boom"); } }), /boom/);
  assert.equal(await exists("invites/OLDCODE1"), false);
});

test("running twice in a row changes nothing the second time", async () => {
  await addTask(shared, "gone", ts(-60));
  await run();
  const first = (await db.collectionGroup("tasks").get()).size;
  await run();
  assert.equal((await db.collectionGroup("tasks").get()).size, first);
});

// ——— b) invites (FR-39) ———

test("expired invite codes are deleted, valid ones are kept (FR-39)", async () => {
  await db.doc("invites/OLDCODE1").set({ ownerUid: "zed", createdAt: ts(-90000), expiresAt: ts(-3600) });
  await db.doc("invites/EDGECODE").set({ ownerUid: "zed", createdAt: ts(-86400), expiresAt: ts(0) });
  await db.doc("invites/NEWCODE1").set({ ownerUid: "zed", createdAt: ts(0), expiresAt: ts(3600) });
  await run();
  assert.equal(await exists("invites/OLDCODE1"), false);
  assert.equal(await exists("invites/EDGECODE"), false);
  assert.equal(await exists("invites/NEWCODE1"), true);
});

// ——— c) orphans (FR-39) ———

test("a household that nobody points to, once retired, is deleted with all its content (FR-39)", async () => {
  await db.doc("households/old").set({ members: ["x"], retiredAt: ts(-10) });
  await addTask("old", "t", null);
  await run();
  assert.equal(await exists("households/old"), false);
  assert.equal(await count("households/old/tasks"), 0);
});

test("a household somebody still points to is never deleted, even when marked retired (FR-39, FR-40)", async () => {
  await addTask(shared, "t", null);
  await db.doc(`households/${shared}`).update({ retiredAt: ts(-10) });
  await run();
  assert.equal(await exists(`households/${shared}`), true);
  assert.equal(await exists(`households/${shared}/tasks/t`), true);
});

test("content left without a household document (a switch that never happened) is deleted, unless it is locked (FR-39)", async () => {
  await addTask("h_dead", "t", null);
  await addTask("h_building", "t", null);
  await lock(householdKey("h_building"));
  await run();
  assert.equal(await exists("households/h_dead/tasks/t"), false);
  assert.equal(await exists("households/h_building/tasks/t"), true);
});

test("an unpointed household that is not retired is kept for the first hour and deleted after it (FR-39)", async () => {
  await db.doc("households/stray").set({ members: ["x"], createdAt: ts(-60) });
  await run();
  assert.equal(await exists("households/stray"), true);
  clock.advance(3600);
  await run();
  assert.equal(await exists("households/stray"), false);
});

test("a household with a live lock is not deleted as an orphan (FR-40)", async () => {
  await db.doc("households/old").set({ members: ["x"], retiredAt: ts(-10) });
  await lock(householdKey("old"));
  await run();
  assert.equal(await exists("households/old"), true);
});

// ——— d) pending deletions (FR-33) ———

test("an account deletion that stopped half way is finished: identity, data and tombstone (FR-33)", async () => {
  await db.doc("users/ana").set({ name: "Ana" });
  await assert.rejects(
    deleteAccount(db, auth, clock, "ana", "r1", { after: async (s) => { if (s === "switched") throw new Error("boom"); } }),
    /boom/,
  );
  assert.equal(await exists("pendingDeletions/ana"), true);

  await run();
  assert.equal(await exists("pendingDeletions/ana"), false);
  assert.equal(await identityExists("ana"), false);
  assert.equal(await exists("users/ana"), false);
});

test("a deletion that is running right now (its person is locked) is left to it (FR-40)", async () => {
  await db.doc("pendingDeletions/ana").set({ requestId: "x", startedAt: ts(-5), householdId: null });
  await lock(userKey("ana"));
  await run();
  assert.equal(await exists("pendingDeletions/ana"), true);
  assert.equal(await identityExists("ana"), true);
});

// ——— e) bookkeeping ———

test("stored results, locks and block counters are deleted when they are over; live ones stay", async () => {
  await db.doc("operations/u__old").set({ state: "DONE", expiresAt: ts(-1) });
  await db.doc("operations/u__new").set({ state: "DONE", expiresAt: ts(3600) });
  await db.doc("locks/u_old").set({ holder: "x", expiresAt: ts(-1) });
  await db.doc("locks/u_new").set({ holder: "x", expiresAt: ts(30) });
  await db.doc("attempts_accounts/old").set({ failures: 5, blockedUntil: ts(-86400 - 1), updatedAt: ts(-90000) });
  await db.doc("attempts_accounts/recent").set({ failures: 5, blockedUntil: ts(-86400 + 60), updatedAt: ts(-86000) });
  await db.doc("attempts_accounts/blocked").set({ failures: 5, blockedUntil: ts(600), updatedAt: ts(0) });
  await db.doc("attempts_accounts/counting").set({ failures: 3, blockedUntil: null, updatedAt: ts(-200000) });
  await db.doc("attempts_codes/old").set({ failures: 20, blockedUntil: ts(-86400 - 1), updatedAt: ts(-90000) });
  await run();

  assert.equal(await exists("operations/u__old"), false);
  assert.equal(await exists("operations/u__new"), true);
  assert.equal(await exists("locks/u_old"), false);
  assert.equal(await exists("locks/u_new"), true);
  assert.equal(await exists("attempts_accounts/old"), false);
  assert.equal(await exists("attempts_accounts/recent"), true);
  assert.equal(await exists("attempts_accounts/blocked"), true);
  assert.equal(await exists("attempts_accounts/counting"), true);
  assert.equal(await exists("attempts_codes/old"), false);
});

// ——— f) counters ———

test("the task counter is put right when it drifted, counting only tasks that are not deleted (FR-39)", async () => {
  await addTask(shared, "a", null);
  await addTask(shared, "b", null);
  await addTask(shared, "c", ts(-5)); // deleted, still inside its window
  await db.doc(`households/${shared}/meta/count`).set({ visible: 7 });
  await run();
  assert.deepEqual((await db.doc(`households/${shared}/meta/count`).get()).data(), { visible: 2 });
});

test("a counter that is right is not rewritten, and a household with a live lock is not reconciled", async () => {
  await addTask(shared, "a", null);
  await db.doc(`households/${shared}/meta/count`).set({ visible: 1 });
  const before = (await db.doc(`households/${shared}/meta/count`).get()).updateTime!.toMillis();
  await run();
  assert.equal((await db.doc(`households/${shared}/meta/count`).get()).updateTime!.toMillis(), before);

  await db.doc(`households/${shared}/meta/count`).set({ visible: 9 });
  await lock(householdKey(shared));
  await run();
  assert.equal((await db.doc(`households/${shared}/meta/count`).get()).data()!.visible, 9);
});

test("a household without counter gets one (FR-39)", async () => {
  await addTask(shared, "a", null);
  await db.doc(`households/${shared}/meta/count`).delete();
  await run();
  assert.deepEqual((await db.doc(`households/${shared}/meta/count`).get()).data(), { visible: 1 });
});

test("the cleanup leaves no lock behind", async () => {
  await addTask(shared, "gone", ts(-60));
  await run();
  assert.equal((await db.collection("locks").get()).size, 0);
});
