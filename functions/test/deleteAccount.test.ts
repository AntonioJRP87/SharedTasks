import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { type DocumentData, Timestamp } from "firebase-admin/firestore";
import { deleteAccount, finishDeletion, keptHouseholdId } from "../src/operations/deleteAccount";
import { ensureHousehold } from "../src/operations/ensureHousehold";
import { link } from "../src/operations/link";
import { acquireAll } from "../src/core/locks";
import { FakeClock } from "./support/fakeClock";
import { clearAccounts, clearAll, dump, testAuth, testDb } from "./support/db";

const db = testDb();
const auth = testAuth();
let clock: FakeClock;
let shared: string;

const at = Timestamp.fromDate(new Date("2026-12-01T08:00:00Z"));
const task = (title: string, responsible: string, extra: DocumentData = {}): DocumentData => ({
  title, responsible, status: "PENDING", createdBy: responsible === "BOTH" ? "ana" : responsible, createdAt: at,
  doneBy: null, doneAt: null, deletedAt: null, ...extra,
});
async function addTask(hid: string, id: string, data: DocumentData, activity: DocumentData[] = []) {
  await db.doc(`households/${hid}/tasks/${id}`).set(data);
  await db.doc(`households/${hid}/tasks/${id}/activity/a0`).set({ kind: "CREATED", by: data.createdBy, at, detail: null });
  for (const [i, line] of activity.entries()) await db.doc(`households/${hid}/tasks/${id}/activity/a${i + 1}`).set(line);
  await db.doc(`households/${hid}/tasks/${id}/notices/na`).set({ person: "ana", kind: "DUE", dueKey: "d", sentAt: at });
  await db.doc(`households/${hid}/tasks/${id}/notices/nb`).set({ person: "ben", kind: "DUE", dueKey: "d", sentAt: at });
  const count = (await db.doc(`households/${hid}/meta/count`).get()).data()!.visible as number;
  await db.doc(`households/${hid}/meta/count`).set({ visible: count + 1 });
}

/** What the hourly cleanup (T10) does to the households a link retired. */
async function purgeRetired() {
  for (const home of (await db.collection("households").get()).docs) if (home.data().retiredAt) await db.recursiveDelete(home.ref);
}
const pointer = async (uid: string) => (await db.doc(`memberships/${uid}`).get()).data()?.householdId as string | undefined;
const tasksOf = async (hid: string) => (await db.collection(`households/${hid}/tasks`).get()).docs.map((d) => d.id).sort();
const identityExists = async (uid: string) => auth.getUser(uid).then(() => true, () => false);

beforeEach(async () => {
  await clearAll();
  await clearAccounts();
  clock = new FakeClock();
  for (const uid of ["ana", "ben"]) await auth.createUser({ uid });
  const ben = await ensureHousehold(db, clock, "ben");
  await ensureHousehold(db, clock, "ana");
  shared = (await link(db, clock, "ana", ben.inviteCode!, "setup")).householdId!;
  for (const uid of ["ana", "ben"]) {
    await db.doc(`users/${uid}`).set({ name: `Name ${uid}`, color: "TEAL" });
    await db.doc(`users/${uid}/private/preferences`).set({ enabled: true });
    await db.doc(`users/${uid}/devices/d1`).set({ token: `token-${uid}`, platform: "ANDROID" });
  }
  await addTask(shared, "mineA", task("ana's", "ana"));
  await addTask(shared, "mineB", task("ben's", "ben", { doneBy: "ana", doneAt: at }), [
    { kind: "DONE", by: "ana", at, detail: null },
    { kind: "REASSIGNED", by: "ben", at, detail: "ana" },
    { kind: "REASSIGNED", by: "ben", at, detail: "ben" },
  ]);
  await addTask(shared, "both", task("both", "BOTH"));
  await purgeRetired();
});

test("the partner keeps their own tasks and a copy of those of both with them as the only responsible (FR-26)", async () => {
  const result = await deleteAccount(db, auth, clock, "ana", "r1");

  assert.deepEqual(result, { result: "DONE" });
  const home = (await pointer("ben"))!;
  assert.notEqual(home, shared);
  assert.deepEqual((await db.doc(`households/${home}`).get()).data()!.members, ["ben"]);
  assert.deepEqual(await tasksOf(home), ["both", "mineB"]);
  assert.equal((await db.doc(`households/${home}/tasks/both`).get()).data()!.responsible, "ben");
  assert.deepEqual((await db.doc(`households/${home}/meta/count`).get()).data(), { visible: 2 });
});

test("the tasks only she was responsible for are gone (FR-26)", async () => {
  await deleteAccount(db, auth, clock, "ana", "r1");
  const all = (await db.collectionGroup("tasks").get()).docs.map((d) => d.data().title);
  assert.equal(all.includes("ana's"), false);
});

test("in what is kept, nothing says who left: author, who did it, activity lines, details and notices (FR-26, FR-28)", async () => {
  await deleteAccount(db, auth, clock, "ana", "r1");
  const home = (await pointer("ben"))!;

  const both = (await db.doc(`households/${home}/tasks/both`).get()).data()!;
  assert.equal(both.createdBy, "removed");
  const done = (await db.doc(`households/${home}/tasks/mineB`).get()).data()!;
  assert.equal(done.doneBy, "removed");
  assert.equal((await db.doc(`households/${home}/tasks/mineB/activity/a1`).get()).data()!.by, "removed");
  assert.equal((await db.doc(`households/${home}/tasks/mineB/activity/a2`).get()).data()!.detail, null);
  assert.equal((await db.doc(`households/${home}/tasks/mineB/activity/a3`).get()).data()!.detail, "ben");
  assert.equal((await db.doc(`households/${home}/tasks/mineB/activity/a2`).get()).data()!.by, "ben");
  assert.deepEqual((await db.collection(`households/${home}/tasks/mineB/notices`).get()).docs.map((d) => d.id), ["nb"]);
});

test("no data anywhere is left that identifies her: not a document, not a value (FR-28)", async () => {
  await deleteAccount(db, auth, clock, "ana", "r1");
  const everything = await dump(db, []);
  for (const [path, data] of Object.entries(everything)) {
    assert.equal(path.includes("ana"), false, path);
    assert.equal(JSON.stringify(data).includes('"ana"'), false, path);
    assert.equal(JSON.stringify(data).includes("token-ana"), false, path);
  }
});

test("her access identity is deleted, so she cannot come back with it, and registering again starts from zero (FR-27)", async () => {
  await deleteAccount(db, auth, clock, "ana", "r1");

  assert.equal(await identityExists("ana"), false);
  assert.equal(await identityExists("ben"), true);
  await auth.createUser({ uid: "ana" });
  const again = await ensureHousehold(db, clock, "ana");
  assert.deepEqual(await tasksOf(again.householdId!), []);
});

test("her profile, preferences, devices and invite are deleted so no notices go to her devices (FR-28)", async () => {
  await deleteAccount(db, auth, clock, "ana", "r1");
  for (const path of ["users/ana", "users/ana/private/preferences", "users/ana/devices/d1", "memberships/ana", "attempts_accounts/ana"]) {
    assert.equal((await db.doc(path).get()).exists, false, path);
  }
  assert.equal((await db.collection("invites").where("ownerUid", "==", "ana").get()).size, 0);
  assert.equal((await db.doc("users/ben/devices/d1").get()).exists, true);
});

test("the stored results of her earlier requests are deleted, and nobody else's (FR-28)", async () => {
  await db.doc("operations/ana__old").set({ kind: "link", state: "DONE" });
  await db.doc("operations/ana__older").set({ kind: "link", state: "DONE" });
  await db.doc("operations/anabel__x").set({ kind: "link", state: "DONE" });
  await db.doc("operations/ben__x").set({ kind: "link", state: "DONE" });

  await deleteAccount(db, auth, clock, "ana", "r1");

  const left = (await db.collection("operations").get()).docs.map((d) => d.id).sort();
  assert.deepEqual(left, ["anabel__x", "ben__x"]);
});

test("the old shared household is deleted with all its content (FR-26)", async () => {
  await deleteAccount(db, auth, clock, "ana", "r1");
  assert.equal((await db.doc(`households/${shared}`).get()).exists, false);
  assert.equal((await db.collection(`households/${shared}/tasks`).get()).size, 0);
});

test("a task deleted but still inside its undo window is not kept (FR-30)", async () => {
  await addTask(shared, "gone", task("gone", "BOTH", { deletedAt: at }));
  await deleteAccount(db, auth, clock, "ana", "r1");
  assert.equal((await tasksOf((await pointer("ben"))!)).includes("gone"), false);
});

test("without a partner everything of hers is deleted, with no household or task left over (FR-29)", async () => {
  await auth.createUser({ uid: "solo" });
  const solo = await ensureHousehold(db, clock, "solo");
  await addTask(solo.householdId!, "t1", task("solo's", "solo"));
  await db.doc("users/solo").set({ name: "Solo", color: "TEAL" });
  const before = await dump(db, []);

  assert.deepEqual(await deleteAccount(db, auth, clock, "solo", "r1"), { result: "DONE" });

  const after = await dump(db, []);
  for (const path of Object.keys(after)) if (!(path in before)) assert.fail(`new document ${path}`);
  for (const path of Object.keys(after)) assert.equal(path.includes("solo"), false, path);
  assert.equal(await identityExists("solo"), false);
  assert.equal((await db.doc("pendingDeletions/solo").get()).exists, false);
});

test("a person with nothing in the database still gets her identity deleted (FR-27)", async () => {
  await auth.createUser({ uid: "ghost" });
  assert.deepEqual(await deleteAccount(db, auth, clock, "ghost", "r1"), { result: "DONE" });
  assert.equal(await identityExists("ghost"), false);
});

for (const step of ["switched", "identity", "data"] as const) {
  test(`a failure after '${step}' leaves her out of everything and the retry finishes the deletion (FR-33)`, async () => {
    await assert.rejects(
      deleteAccount(db, auth, clock, "ana", "r1", { after: async (s) => { if (s === step) throw new Error("boom"); } }),
      /boom/,
    );

    // the partner is already safe and she has no access to anything
    const home = (await pointer("ben"))!;
    assert.deepEqual(await tasksOf(home), ["both", "mineB"]);
    assert.equal(await pointer("ana"), undefined);
    assert.equal((await db.doc("pendingDeletions/ana").get()).exists, true);
    assert.deepEqual(await ensureHousehold(db, clock, "ana"), { result: "BUSY" });
    assert.equal((await db.collection("locks").get()).size, 0);

    assert.deepEqual(await deleteAccount(db, auth, clock, "ana", "r2"), { result: "DONE" });

    assert.equal((await db.doc("pendingDeletions/ana").get()).exists, false);
    assert.equal(await identityExists("ana"), false);
    assert.equal((await db.doc("users/ana").get()).exists, false);
    assert.equal((await db.doc(`households/${shared}`).get()).exists, false);
  });
}

test("a failure before the switch leaves everything as it was (FR-33)", async () => {
  const before = await dump(db);
  await assert.rejects(deleteAccount(db, auth, clock, "ana", "r1", { before: async () => { throw new Error("boom"); } }), /boom/);

  assert.deepEqual(await dump(db), before);
  assert.equal(await identityExists("ana"), true);
  assert.equal((await db.doc("pendingDeletions/ana").get()).exists, false);
});

test("the cleanup can finish a pending deletion on its own (FR-33)", async () => {
  await assert.rejects(
    deleteAccount(db, auth, clock, "ana", "r1", { after: async (s) => { if (s === "switched") throw new Error("boom"); } }),
    /boom/,
  );
  await finishDeletion(db, auth, "ana");

  assert.equal((await db.doc("pendingDeletions/ana").get()).exists, false);
  assert.equal(await identityExists("ana"), false);
});

test("finishing never deletes a household someone still points to", async () => {
  await db.doc("pendingDeletions/ana").set({ requestId: "x", startedAt: at, householdId: shared });
  await finishDeletion(db, auth, "ana");
  assert.equal((await db.doc(`households/${shared}`).get()).exists, true);
  assert.equal((await db.doc("pendingDeletions/ana").get()).exists, false);
});

test("if another operation holds the pair, it is busy and nothing changes (FR-36)", async () => {
  await acquireAll(db, clock, ["u_ben"], "someone-else");
  const before = await dump(db);

  assert.deepEqual(await deleteAccount(db, auth, clock, "ana", "r1"), { result: "BUSY" });
  assert.deepEqual(await dump(db), before);
  assert.equal(await identityExists("ana"), true);
});

test("if the pair changed between the first read and taking the locks, it is busy and nothing is switched (FR-33, FR-37)", async () => {
  const hooks = { afterLocks: async () => { await db.doc(`households/${shared}`).update({ members: ["ana"] }); } };
  const before = await dump(db);

  assert.deepEqual(await deleteAccount(db, auth, clock, "ana", "r1", hooks), { result: "BUSY" });

  const after = await dump(db);
  assert.deepEqual(Object.keys(after).sort(), Object.keys(before).sort());
  assert.equal((await db.doc("pendingDeletions/ana").get()).exists, false);
  assert.equal(await identityExists("ana"), true);
  assert.equal((await db.collection("locks").get()).size, 0);
});

test("both deleting at the same time: one runs, the other is busy and, retrying alone, deletes everything (FR-36, FR-37)", async () => {
  const results = await Promise.all([deleteAccount(db, auth, clock, "ana", "ra"), deleteAccount(db, auth, clock, "ben", "rb")]);
  assert.ok(results.every((r) => r.result === "DONE" || r.result === "BUSY"));
  assert.ok(results.some((r) => r.result === "DONE"));

  if (results[0].result === "BUSY") assert.deepEqual(await deleteAccount(db, auth, clock, "ana", "ra2"), { result: "DONE" });
  if (results[1].result === "BUSY") assert.deepEqual(await deleteAccount(db, auth, clock, "ben", "rb2"), { result: "DONE" });

  assert.equal(await identityExists("ana"), false);
  assert.equal(await identityExists("ben"), false);
  const left = Object.keys(await dump(db, ["attempts_accounts", "attempts_codes", "locks", "operations"]));
  assert.deepEqual(left, []);
});

test("the locks are released when it finishes", async () => {
  await deleteAccount(db, auth, clock, "ana", "r1");
  assert.equal((await db.collection("locks").get()).size, 0);
});

test("the household being built for the partner is locked until the switch (FR-39, FR-40)", async () => {
  let during: string[] = [];
  await deleteAccount(db, auth, clock, "ana", "r1", { before: async () => { during = (await db.collection("locks").get()).docs.map((d) => d.id); } });

  assert.ok(during.includes(`h_${keptHouseholdId("ana", "r1", "ben")}`));
  assert.equal((await db.collection("locks").get()).size, 0);
});
