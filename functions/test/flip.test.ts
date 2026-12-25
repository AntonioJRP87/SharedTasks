import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { Timestamp } from "firebase-admin/firestore";
import { type FlipSpec, flip } from "../src/core/flip";
import { FakeClock } from "./support/fakeClock";
import { clearAll, testDb } from "./support/db";

const db = testDb();
let clock: FakeClock;
beforeEach(async () => {
  await clearAll();
  clock = new FakeClock();
  await db.doc("memberships/ana").set({ householdId: "h_ana" });
  await db.doc("memberships/ben").set({ householdId: "h_ben" });
  await db.doc("households/h_ana").set({ members: ["ana"] });
  await db.doc("households/h_ben").set({ members: ["ben"] });
  await db.doc("invites/CODE2345").set({ ownerUid: "ben", expiresAt: Timestamp.now() });
  await db.doc("users/ben/private/invite").set({ code: "CODE2345" });
  await db.doc("users/ana/private/invite").set({ code: "ANACODE2" });
});

const linkSpec = (): FlipSpec => ({
  expectPointers: [{ uid: "ana", householdId: "h_ana" }, { uid: "ben", householdId: "h_ben" }],
  expectExisting: ["invites/CODE2345"],
  newPointers: [{ uid: "ana", householdId: "h_new" }, { uid: "ben", householdId: "h_new" }],
  newHouseholds: [{ householdId: "h_new", members: ["ben", "ana"] }],
  deleteDocs: ["invites/CODE2345", "users/ben/private/invite", "users/ana/private/invite"],
  retireHouseholds: ["h_ana", "h_ben"],
});

const pointer = async (uid: string) => (await db.doc(`memberships/${uid}`).get()).data()!.householdId;

test("when nothing changed, everything switches in one go (FR-33)", async () => {
  assert.equal(await flip(db, clock, linkSpec()), true);

  assert.equal(await pointer("ana"), "h_new");
  assert.equal(await pointer("ben"), "h_new");
  assert.deepEqual((await db.doc("households/h_new").get()).data()!.members, ["ben", "ana"]);
  for (const path of ["invites/CODE2345", "users/ben/private/invite", "users/ana/private/invite"]) {
    assert.equal((await db.doc(path).get()).exists, false, path);
  }
  for (const old of ["h_ana", "h_ben"]) {
    assert.equal((await db.doc(`households/${old}`).get()).data()!.retiredAt.toDate().toISOString(), "2026-12-16T10:00:00.000Z");
  }
});

test("if a pointer moved since it was read, nothing at all is changed (FR-33, FR-37)", async () => {
  await db.doc("memberships/ben").set({ householdId: "h_other" });

  assert.equal(await flip(db, clock, linkSpec()), false);

  assert.equal(await pointer("ana"), "h_ana");
  assert.equal(await pointer("ben"), "h_other");
  assert.equal((await db.doc("households/h_new").get()).exists, false);
  assert.equal((await db.doc("invites/CODE2345").get()).exists, true);
  assert.equal((await db.doc("households/h_ana").get()).data()!.retiredAt, undefined);
});

test("if a pointer disappeared, nothing is changed", async () => {
  await db.doc("memberships/ana").delete();
  assert.equal(await flip(db, clock, linkSpec()), false);
  assert.equal(await pointer("ben"), "h_ben");
});

test("if the invite that was read is gone (renewed meanwhile), nothing is changed (FR-8, FR-37)", async () => {
  await db.doc("invites/CODE2345").delete();

  assert.equal(await flip(db, clock, linkSpec()), false);
  assert.equal(await pointer("ana"), "h_ana");
  assert.equal((await db.doc("users/ben/private/invite").get()).exists, true);
});

test("a household with the new id already filled in by a copy keeps its subcollections", async () => {
  await db.doc("households/h_new/tasks/t1").set({ title: "copied" });
  await flip(db, clock, linkSpec());
  assert.equal((await db.doc("households/h_new/tasks/t1").get()).exists, true);
});

test("two linking attempts on the same person at once: exactly one wins and nobody is in two households (FR-37)", async () => {
  await db.doc("memberships/cleo").set({ householdId: "h_cleo" });
  const second: FlipSpec = {
    expectPointers: [{ uid: "cleo", householdId: "h_cleo" }, { uid: "ben", householdId: "h_ben" }],
    expectExisting: [],
    newPointers: [{ uid: "cleo", householdId: "h_new2" }, { uid: "ben", householdId: "h_new2" }],
    newHouseholds: [{ householdId: "h_new2", members: ["ben", "cleo"] }],
    deleteDocs: [],
    retireHouseholds: ["h_cleo", "h_ben"],
  };

  const results = await Promise.all([flip(db, clock, linkSpec()), flip(db, clock, second)]);

  assert.deepEqual([...results].sort(), [false, true]);
  const pointers = await Promise.all(["ana", "ben", "cleo"].map(pointer));
  const withBen = pointers[1];
  assert.ok(withBen === "h_new" || withBen === "h_new2");
  const winner = results[0] ? "h_new" : "h_new2";
  assert.equal(withBen, winner);
  assert.equal((await db.doc("households/h_new").get()).exists !== (await db.doc("households/h_new2").get()).exists, true);
});

test("a flip that checks nothing and changes one pointer works (unlink and delete use fewer conditions)", async () => {
  const spec: FlipSpec = {
    expectPointers: [{ uid: "ana", householdId: "h_ana" }], expectExisting: [],
    newPointers: [{ uid: "ana", householdId: "h_solo" }], newHouseholds: [{ householdId: "h_solo", members: ["ana"] }],
    deleteDocs: [], retireHouseholds: [],
  };
  assert.equal(await flip(db, clock, spec), true);
  assert.equal(await pointer("ana"), "h_solo");
  assert.equal(await pointer("ben"), "h_ben");
});

test("a flip can also create documents with the switch, and not when it is refused (the tombstone of a deletion)", async () => {
  const spec: FlipSpec = {
    expectPointers: [{ uid: "ana", householdId: "h_ana" }], expectExisting: [],
    newPointers: [], newHouseholds: [], deleteDocs: ["memberships/ana"], retireHouseholds: [],
    createDocs: [{ path: "pendingDeletions/ana", data: { requestId: "r" } }],
  };
  await db.doc("memberships/ana").set({ householdId: "other" });
  assert.equal(await flip(db, clock, spec), false);
  assert.equal((await db.doc("pendingDeletions/ana").get()).exists, false);

  await db.doc("memberships/ana").set({ householdId: "h_ana" });
  assert.equal(await flip(db, clock, spec), true);
  assert.deepEqual((await db.doc("pendingDeletions/ana").get()).data(), { requestId: "r" });
  assert.equal((await db.doc("memberships/ana").get()).exists, false);
});

// The store can apply a commit and still report a failure; the SDK then runs the transaction again (found in T20).
test("run again after it was applied, it still says it switched and changes nothing (FR-33, FR-35)", async () => {
  assert.equal(await flip(db, clock, linkSpec()), true);
  const before = (await db.doc("households/h_new").get()).updateTime;

  assert.equal(await flip(db, clock, linkSpec()), true);

  assert.equal(await pointer("ana"), "h_new");
  assert.deepEqual((await db.doc("households/h_new").get()).updateTime, before);
});

test("a deletion without partner run again after it was applied also says it switched", async () => {
  const spec: FlipSpec = {
    expectPointers: [{ uid: "ana", householdId: "h_ana" }], expectExisting: [],
    newPointers: [], newHouseholds: [], deleteDocs: ["memberships/ana"], retireHouseholds: ["h_ana"],
    createDocs: [{ path: "pendingDeletions/ana", data: { requestId: "r" } }],
  };
  assert.equal(await flip(db, clock, spec), true);
  assert.equal(await flip(db, clock, spec), true);
});

test("a household or a tombstone of another request does not count as this switch", async () => {
  await db.doc("households/h_new").set({ members: ["ben", "someone"] });
  await db.doc("memberships/ben").set({ householdId: "h_other" });
  assert.equal(await flip(db, clock, linkSpec()), false);

  await db.doc("pendingDeletions/ana").set({ requestId: "other" });
  await db.doc("memberships/ana").set({ householdId: "h_other" });
  const spec: FlipSpec = {
    expectPointers: [{ uid: "ana", householdId: "h_ana" }], expectExisting: [],
    newPointers: [], newHouseholds: [], deleteDocs: [], retireHouseholds: [],
    createDocs: [{ path: "pendingDeletions/ana", data: { requestId: "r" } }],
  };
  assert.equal(await flip(db, clock, spec), false);
});
