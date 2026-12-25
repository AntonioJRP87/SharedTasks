import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { type DocumentData, Timestamp } from "firebase-admin/firestore";
import { type CopySource, copyTasks, rootOf, suffixedId } from "../src/core/copy";
import { clearAll, testDb } from "./support/db";

const db = testDb();
beforeEach(clearAll);

const at = Timestamp.fromDate(new Date("2026-12-01T08:00:00Z"));
const task = (title: string, extra: DocumentData = {}): DocumentData => ({
  title, responsible: "ana", status: "PENDING", createdBy: "ana", createdAt: at, deletedAt: null, ...extra,
});

async function seed(hid: string, tasks: Record<string, DocumentData>, withExtras = true) {
  for (const [id, data] of Object.entries(tasks)) {
    await db.doc(`households/${hid}/tasks/${id}`).set(data);
    if (withExtras) {
      await db.doc(`households/${hid}/tasks/${id}/activity/a1`).set({ kind: "CREATED", by: "ana", at, detail: null });
      await db.doc(`households/${hid}/tasks/${id}/notices/n1`).set({ person: "ana", kind: "DUE", dueKey: "d1", sentAt: at });
    }
  }
}
const ids = async (hid: string) => (await db.collection(`households/${hid}/tasks`).get()).docs.map((d) => d.id).sort();
const src = (householdId: string, tag: string, extra: Partial<CopySource> = {}): CopySource => ({ householdId, tag, ...extra });

test("a task is copied with all its fields, its activity and its notices, under the same id (FR-14)", async () => {
  await seed("a", { t1: task("ITV", { responsible: "BOTH" }) });

  const copied = await copyTasks(db, "new", [src("a", "ana")]);

  assert.equal(copied, 1);
  assert.deepEqual((await db.doc("households/new/tasks/t1").get()).data(), task("ITV", { responsible: "BOTH" }));
  assert.deepEqual((await db.doc("households/new/tasks/t1/activity/a1").get()).data(), { kind: "CREATED", by: "ana", at, detail: null });
  assert.equal((await db.doc("households/new/tasks/t1/notices/n1").get()).data()!.dueKey, "d1");
});

test("the tasks of every source end up in the new household (FR-14)", async () => {
  await seed("a", { t1: task("one"), t2: task("two") });
  await seed("b", { t3: task("three", { createdBy: "ben" }) });

  assert.equal(await copyTasks(db, "new", [src("a", "ana"), src("b", "ben")]), 3);
  assert.deepEqual(await ids("new"), ["t1", "t2", "t3"]);
});

test("a deleted task is not copied, nor its activity: it is treated as gone (FR-30)", async () => {
  await seed("a", { keep: task("keep"), gone: task("gone", { deletedAt: at }) });

  assert.equal(await copyTasks(db, "new", [src("a", "ana")]), 1);
  assert.deepEqual(await ids("new"), ["keep"]);
  assert.equal((await db.collection("households/new/tasks/gone/activity").get()).size, 0);
});

test("copying again after a cut leaves exactly the same, without duplicates (FR-33)", async () => {
  await seed("a", { t1: task("one"), t2: task("two") });
  await copyTasks(db, "new", [src("a", "ana")]);
  await copyTasks(db, "new", [src("a", "ana")]);

  assert.deepEqual(await ids("new"), ["t1", "t2"]);
  assert.equal((await db.collection("households/new/tasks/t1/activity").get()).size, 1);
  assert.deepEqual((await db.doc("households/new/meta/count").get()).data(), { visible: 2 });
});

test("when two sources have the same id, none is lost or overwritten: the later one gets a stable suffix (FR-14)", async () => {
  await seed("a", { same: task("mine") });
  await seed("b", { same: task("theirs", { createdBy: "ben" }) });

  await copyTasks(db, "new", [src("a", "ana"), src("b", "ben")]);

  const all = await ids("new");
  assert.equal(all.length, 2);
  assert.equal((await db.doc("households/new/tasks/same").get()).data()!.title, "mine");
  assert.equal((await db.doc(`households/new/tasks/${suffixedId("same", "ben")}`).get()).data()!.title, "theirs");
  assert.equal((await db.doc(`households/new/tasks/${suffixedId("same", "ben")}/activity/a1`).get()).exists, true);

  await copyTasks(db, "new", [src("a", "ana"), src("b", "ben")]);
  assert.deepEqual(await ids("new"), all);
});

test("a repeating chain keeps together when its root collides: every task of that source is renamed (FR-14)", async () => {
  await seed("a", { "r1__1": task("a1") });
  await seed("b", { "r1__1": task("b1"), "r1__2": task("b2") });

  await copyTasks(db, "new", [src("a", "ana"), src("b", "ben")]);

  const renamed = suffixedId("r1__1", "ben");
  assert.deepEqual(await ids("new"), [renamed, suffixedId("r1__2", "ben"), "r1__1"].sort());
  assert.equal(rootOf(renamed) === rootOf(suffixedId("r1__2", "ben")), true);
  assert.equal(rootOf(renamed) !== rootOf("r1__1"), true);
});

test("ids that do not collide are left as they are, even if both sources have tasks", async () => {
  await seed("a", { x: task("x") });
  await seed("b", { y: task("y") });

  await copyTasks(db, "new", [src("a", "ana"), src("b", "ben")]);
  assert.deepEqual(await ids("new"), ["x", "y"]);
});

test("the root of an id is what comes before the period number", () => {
  assert.equal(rootOf("abc__3"), "abc");
  assert.equal(rootOf("abc"), "abc");
  assert.equal(rootOf("a__b__12"), "a__b");
  assert.equal(suffixedId("abc__3", "ben"), "abc-ben__3");
  assert.equal(suffixedId("abc", "ben"), "abc-ben");
});

test("a source can rewrite a task or leave it out, and clean its activity (FR-21, FR-26)", async () => {
  await seed("a", { mine: task("mine"), both: task("both", { responsible: "BOTH" }), his: task("his", { responsible: "ben" }) });

  const copied = await copyTasks(db, "new", [src("a", "ana", {
    transformTask: (t) => (t.responsible === "ben" ? null : { ...t, responsible: "ana" }),
    transformActivity: (a) => ({ ...a, by: null }),
  })]);

  assert.equal(copied, 2);
  assert.deepEqual(await ids("new"), ["both", "mine"]);
  assert.equal((await db.doc("households/new/tasks/both").get()).data()!.responsible, "ana");
  assert.equal((await db.doc("households/new/tasks/both/activity/a1").get()).data()!.by, null);
  assert.equal((await db.doc("households/his").get()).exists, false);
});

test("the counter of the new household is the number of tasks copied (FR-12)", async () => {
  await seed("a", { t1: task("one"), t2: task("two"), gone: task("gone", { deletedAt: at }) });
  await copyTasks(db, "new", [src("a", "ana")]);
  assert.deepEqual((await db.doc("households/new/meta/count").get()).data(), { visible: 2 });

  await copyTasks(db, "empty", [src("nothing", "x")]);
  assert.deepEqual((await db.doc("households/empty/meta/count").get()).data(), { visible: 0 });
});

test("copying builds the household invisibly: no pointer, no member list, and the source is untouched (FR-33)", async () => {
  await seed("a", { t1: task("one") });
  await db.doc("memberships/ana").set({ householdId: "a" });
  await db.doc("households/a").set({ members: ["ana"] });

  await copyTasks(db, "new", [src("a", "ana")]);

  assert.deepEqual((await db.doc("memberships/ana").get()).data(), { householdId: "a" });
  assert.equal((await db.doc("households/new").get()).exists, false);
  assert.deepEqual((await db.doc("households/a").get()).data(), { members: ["ana"] });
  assert.deepEqual(await ids("a"), ["t1"]);
});

test("more tasks than fit in one batch are all copied", async () => {
  const many: Record<string, DocumentData> = {};
  for (let i = 0; i < 260; i++) many[`t${i}`] = task(`task ${i}`);
  await seed("a", many);

  assert.equal(await copyTasks(db, "new", [src("a", "ana")]), 260);
  assert.equal((await ids("new")).length, 260);
  assert.equal((await db.collectionGroup("activity").where("kind", "==", "CREATED").get()).size, 520);
});

test("a source can leave out some notices, e.g. those addressed to a person who left (FR-28)", async () => {
  await seed("a", { t1: task("one") });
  await db.doc("households/a/tasks/t1/notices/n2").set({ person: "ben", kind: "DUE", dueKey: "d1", sentAt: at });

  await copyTasks(db, "new", [src("a", "ana", { transformNotice: (n) => (n.person === "ben" ? null : n) })]);

  const notices = await db.collection("households/new/tasks/t1/notices").get();
  assert.deepEqual(notices.docs.map((d) => d.id), ["n1"]);
});
