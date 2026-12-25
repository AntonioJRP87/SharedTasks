import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { type DocumentData, Timestamp } from "firebase-admin/firestore";
import { link, linkedHouseholdId } from "../src/operations/link";
import { ensureHousehold } from "../src/operations/ensureHousehold";
import { blockedSecondsLeft, recordFailure } from "../src/core/attempts";
import { copyTasks } from "../src/core/copy";
import { hashCode, normalizeCode } from "../src/core/codes";
import { runOnce } from "../src/core/idempotency";
import { acquireAll, userKey } from "../src/core/locks";
import { FakeClock } from "./support/fakeClock";
import { clearAll, dump, testDb } from "./support/db";

const db = testDb();
let clock: FakeClock;
let benCode: string;
let anaCode: string;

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
  anaCode = (await ensureHousehold(db, clock, "ana")).inviteCode!;
  benCode = (await ensureHousehold(db, clock, "ben")).inviteCode!;
  await addTask("ana", "t1", task("ana's", "ana"));
  await addTask("ben", "t2", task("ben's", "ben"));
  await addTask("ben", "t3", task("both", "BOTH"));
});

const pointer = async (uid: string) => (await db.doc(`memberships/${uid}`).get()).data()!.householdId as string;
const tasksOf = async (hid: string) => (await db.collection(`households/${hid}/tasks`).get()).docs.map((d) => d.id).sort();

test("linking joins both households into one of two, with the tasks of both, their activity and their responsibles (FR-14)", async () => {
  const result = await link(db, clock, "ana", benCode, "r1");

  assert.equal(result.result, "DONE");
  const hid = result.householdId!;
  assert.equal(await pointer("ana"), hid);
  assert.equal(await pointer("ben"), hid);
  assert.deepEqual((await db.doc(`households/${hid}`).get()).data()!.members.sort(), ["ana", "ben"]);
  assert.deepEqual(await tasksOf(hid), ["t1", "t2", "t3"]);
  assert.equal((await db.doc(`households/${hid}/tasks/t3`).get()).data()!.responsible, "BOTH");
  assert.equal((await db.doc(`households/${hid}/tasks/t2`).get()).data()!.responsible, "ben");
  assert.equal((await db.doc(`households/${hid}/tasks/t1/activity/a1`).get()).exists, true);
  assert.deepEqual((await db.doc(`households/${hid}/meta/count`).get()).data(), { visible: 3 });
});

test("the codes of both people stop existing, and the old households are retired (FR-14, FR-8)", async () => {
  await link(db, clock, "ana", benCode, "r1");

  for (const code of [anaCode, benCode]) assert.equal((await db.doc(`invites/${code}`).get()).exists, false);
  for (const uid of ["ana", "ben"]) assert.equal((await db.doc(`users/${uid}/private/invite`).get()).exists, false);
  for (const old of ["ana", "ben"]) assert.ok((await db.doc(`households/${old}`).get()).data()!.retiredAt);
});

test("the code can be typed in lower case, with spaces and dashes (FR-7)", async () => {
  const typed = ` ${benCode.slice(0, 4).toLowerCase()}-${benCode.slice(4).toLowerCase()} `;
  assert.equal((await link(db, clock, "ana", typed, "r1")).result, "DONE");
});

test("a person without a household yet gets it created and can link in the same request (FR-5)", async () => {
  const result = await link(db, clock, "newbie", benCode, "r1");
  assert.equal(result.result, "DONE");
  assert.equal(await pointer("newbie"), await pointer("ben"));
});

test("a successful link puts her failed attempts back to zero and the locks are all released (FR-19)", async () => {
  for (let i = 0; i < 4; i++) await recordFailure(db, clock, "ana", "x");
  await link(db, clock, "ana", benCode, "r1");

  assert.equal((await db.doc("attempts_accounts/ana").get()).exists, false);
  assert.equal((await db.collection("locks").get()).size, 0);
});

test("the same request again after it finished gives the same household and creates nothing more (FR-35)", async () => {
  const first = await runOnce(db, clock, "ana", "r1", () => link(db, clock, "ana", benCode, "r1"));
  const before = await dump(db);

  const retry = await runOnce(db, clock, "ana", "r1", () => link(db, clock, "ana", benCode, "r1"));

  assert.deepEqual(retry, first);
  assert.deepEqual(await dump(db), before);
});

test("if the function died right after the switch, the retry says DONE with that household, not 'not possible' (FR-35)", async () => {
  const first = await link(db, clock, "ana", benCode, "r1");
  const retry = await link(db, clock, "ana", benCode, "r1");

  assert.deepEqual(retry, first);
  assert.equal(await linkedHouseholdId("ana", "r1"), first.householdId);
});

test("a retry after the copy was done but before the switch ends with each task once (FR-33)", async () => {
  const hid = await linkedHouseholdId("ana", "r1");
  await copyTasks(db, hid, [{ householdId: "ben", tag: "ben" }, { householdId: "ana", tag: "ana" }]);

  const result = await link(db, clock, "ana", benCode, "r1");

  assert.equal(result.householdId, hid);
  assert.deepEqual(await tasksOf(hid), ["t1", "t2", "t3"]);
  assert.deepEqual((await db.doc(`households/${hid}/meta/count`).get()).data(), { visible: 3 });
});

test("tasks with the same id in both households are both kept (FR-14)", async () => {
  await addTask("ana", "same", task("mine", "ana"));
  await addTask("ben", "same", task("his", "ben"));

  const hid = (await link(db, clock, "ana", benCode, "r1")).householdId!;

  const titles = (await db.collection(`households/${hid}/tasks`).get()).docs.map((d) => d.data().title).sort();
  assert.deepEqual(titles, ["both", "his", "mine", "ana's", "ben's"].sort());
});

test("a deleted task, still inside its undo window, is not carried over (FR-30)", async () => {
  await addTask("ben", "gone", task("gone", "ben", { deletedAt: at }));
  const hid = (await link(db, clock, "ana", benCode, "r1")).householdId!;
  assert.equal((await tasksOf(hid)).includes("gone"), false);
  assert.deepEqual((await db.doc(`households/${hid}/meta/count`).get()).data(), { visible: 3 });
});

test("two people linking each other at the same time end in one household of two, never two households (FR-37)", async () => {
  const [a, b] = await Promise.all([link(db, clock, "ana", benCode, "ra"), link(db, clock, "ben", anaCode, "rb")]);

  assert.ok([a.result, b.result].includes("DONE"));
  assert.equal(await pointer("ana"), await pointer("ben"));
  const live = (await db.collection("households").get()).docs.filter((d) => !d.data().retiredAt);
  assert.equal(live.length, 1);
  assert.equal(live[0].data().members.length, 2);
  assert.ok([a.result, b.result].every((r) => r === "DONE" || r === "BUSY" || r === "NOT_POSSIBLE"));
});

test("three people typing the same code at once: only one links, nobody ends in two households or a household of three (FR-37)", async () => {
  await ensureHousehold(db, clock, "cleo");
  const results = await Promise.all([
    link(db, clock, "ana", benCode, "ra"), link(db, clock, "cleo", benCode, "rc"),
  ]);

  assert.equal(results.filter((r) => r.result === "DONE").length, 1);
  const live = (await db.collection("households").get()).docs.filter((d) => !d.data().retiredAt);
  for (const home of live) assert.ok(home.data().members.length <= 2);
  const pointers = await Promise.all(["ana", "ben", "cleo"].map(pointer));
  const homes = new Set(pointers);
  assert.equal(homes.size, 2);
});

async function assertNothingChanges(run: () => Promise<unknown>) {
  const before = await dump(db);
  await run();
  assert.deepEqual(await dump(db), before);
}

test("a code that does not exist, is your own, is expired or belongs to someone already linked all give the same answer and change nothing (FR-16)", async () => {
  await ensureHousehold(db, clock, "dan");
  await ensureHousehold(db, clock, "eve");
  const eveCode = (await db.doc("users/eve/private/invite").get()).data()!.code as string;
  await link(db, clock, "dan", eveCode, "rd");               // dan and eve are now linked
  const danCode = anaCode;                                      // keep ana's own
  const answers: unknown[] = [];

  await assertNothingChanges(async () => {
    answers.push(await link(db, clock, "ana", "ZZZZ2222", "r1"));         // does not exist
    answers.push(await link(db, clock, "ana", danCode, "r2"));            // her own
    answers.push(await link(db, clock, "ana", eveCode, "r3"));            // owner linked (the code no longer exists)
    clock.advance(25 * 3600);
    answers.push(await link(db, clock, "ana", benCode, "r4"));            // expired
  });

  for (const answer of answers) assert.deepEqual(answer, { result: "NOT_POSSIBLE" });
});

test("a code whose owner got linked afterwards, kept in the lookup by mistake, is still not possible (FR-16)", async () => {
  await db.doc("households/ben").update({ members: ["ben", "zed"] });
  await assertNothingChanges(async () => {
    assert.deepEqual(await link(db, clock, "ana", benCode, "r1"), { result: "NOT_POSSIBLE" });
  });
});

test("someone already linked gets 'not possible' and it does not count as a failed attempt (FR-16)", async () => {
  await link(db, clock, "ana", benCode, "r1");
  await ensureHousehold(db, clock, "cleo");
  const cleoCode = (await db.doc("users/cleo/private/invite").get()).data()!.code as string;

  assert.deepEqual(await link(db, clock, "ana", cleoCode, "r2"), { result: "NOT_POSSIBLE" });
  assert.equal((await db.doc("attempts_accounts/ana").get()).exists, false);
});

test("a failed attempt counts for the person and for the typed text (FR-17, FR-18)", async () => {
  await link(db, clock, "ana", "ZZZZ2222", "r1");

  assert.equal((await db.doc("attempts_accounts/ana").get()).data()!.failures, 1);
  assert.equal((await db.doc(`attempts_codes/${hashCode("ZZZZ2222")}`).get()).data()!.failures, 1);
});

test("text that cannot be a code (empty, with slashes, very long) is just 'not possible' and counts as a failure (FR-16)", async () => {
  for (const [i, text] of ["", "a/b/c", "x".repeat(5000), "../../memberships/ana"].entries()) {
    assert.deepEqual(await link(db, clock, "ana", text, `r${i}`), { result: "NOT_POSSIBLE" }, text.slice(0, 10));
  }
  assert.equal((await db.doc("attempts_accounts/ana").get()).data()!.failures, 4);
});

test("five failed attempts in a row block her: the next one is blocked even with the right code, and nothing changes (FR-17, FR-19)", async () => {
  for (let i = 0; i < 5; i++) assert.deepEqual(await link(db, clock, "ana", "ZZZZ2222", `r${i}`), { result: "NOT_POSSIBLE" });

  await assertNothingChanges(async () => {
    assert.deepEqual(await link(db, clock, "ana", benCode, "ok"), { result: "BLOCKED", retryAfterSeconds: 900 });
  });
  clock.advance(300);
  assert.deepEqual(await link(db, clock, "ana", benCode, "ok2"), { result: "BLOCKED", retryAfterSeconds: 600 });
  assert.equal(await blockedSecondsLeft(db, clock, "ana"), 600);
});

test("when the block ends she can link again with the right code (FR-19)", async () => {
  for (let i = 0; i < 5; i++) await link(db, clock, "ana", "ZZZZ2222", `r${i}`);
  clock.advance(900);
  assert.equal((await link(db, clock, "ana", benCode, "ok")).result, "DONE");
});

test("a typed text blocked by many people answers 'not possible' even with the right code, so it cannot be told apart (FR-18)", async () => {
  for (let i = 0; i < 20; i++) await recordFailure(db, clock, `u${i}`, hashCode(normalizeCode(benCode)));

  await assertNothingChanges(async () => {
    assert.deepEqual(await link(db, clock, "ana", benCode, "r1"), { result: "NOT_POSSIBLE" });
  });
});

test("the blocked answer is given before anything else is taken or counted: no locks, no new failure (FR-19)", async () => {
  for (let i = 0; i < 5; i++) await link(db, clock, "ana", "ZZZZ2222", `r${i}`);
  await link(db, clock, "ana", "ZZZZ2222", "late");

  assert.equal((await db.doc("attempts_accounts/ana").get()).data()!.failures, 5);
  assert.equal((await db.collection("locks").get()).size, 0);
});

test("if the two together would have more than 500 tasks, nothing is linked and no figure is given (FR-13)", async () => {
  await db.doc("households/ana/meta/count").set({ visible: 300 });
  await db.doc("households/ben/meta/count").set({ visible: 201 });

  await assertNothingChanges(async () => {
    assert.deepEqual(await link(db, clock, "ana", benCode, "r1"), { result: "TOO_LARGE" });
  });
  assert.equal((await db.doc("attempts_accounts/ana").get()).exists, false);
});

test("exactly 500 tasks between the two is allowed (FR-13)", async () => {
  await db.doc("households/ana/meta/count").set({ visible: 300 });
  await db.doc("households/ben/meta/count").set({ visible: 200 });
  assert.equal((await link(db, clock, "ana", benCode, "r1")).result, "DONE");
});

test("if another operation holds one of the people, the answer is busy, nothing changes and nothing is counted (FR-36)", async () => {
  await acquireAll(db, clock, [userKey("ben")], "someone-else");

  await assertNothingChanges(async () => {
    assert.deepEqual(await link(db, clock, "ana", benCode, "r1"), { result: "BUSY" });
  });
  assert.equal((await db.doc("attempts_accounts/ana").get()).exists, false);
  assert.equal((await db.collection("locks").get()).size, 1);
});

test("the locks are released also when it ends in 'not possible'", async () => {
  await link(db, clock, "ana", "ZZZZ2222", "r1");
  assert.equal((await db.collection("locks").get()).size, 0);
});

test("while her account is being deleted, linking is busy (FR-33)", async () => {
  await db.doc("pendingDeletions/ana").set({ requestId: "x", startedAt: Timestamp.now() });
  assert.deepEqual(await link(db, clock, "ana", benCode, "r1"), { result: "BUSY" });
});

test("the answer takes about the same time whatever the reason it is not possible (NFR-2)", async () => {
  await ensureHousehold(db, clock, "dan");
  await db.doc("households/dan").update({ members: ["dan", "eve"] });
  const danCode = (await db.doc("users/dan/private/invite").get()).data()!.code as string;
  const cases: Record<string, () => Promise<unknown>> = {
    missing: () => link(db, clock, "ana", "ZZZZ2222", `m${Math.random()}`),
    own: () => link(db, clock, "ana", anaCode, `o${Math.random()}`),
    ownerLinked: () => link(db, clock, "ana", danCode, `l${Math.random()}`),
    malformed: () => link(db, clock, "ana", "a/b", `f${Math.random()}`),
  };
  const medians: Record<string, number> = {};
  for (const [name, run] of Object.entries(cases)) {
    const times: number[] = [];
    for (let i = 0; i < 9; i++) {
      await db.doc("attempts_accounts/ana").delete();
      const start = performance.now();
      const answer = (await run()) as { result: string };
      times.push(performance.now() - start);
      assert.equal(answer.result, "NOT_POSSIBLE", name);
    }
    medians[name] = times.sort((a, b) => a - b)[4];
  }
  const values = Object.values(medians);
  assert.ok(Math.max(...values) - Math.min(...values) <= 200, JSON.stringify(medians));
});

test("if the code is renewed while the household is being built, nothing is switched and the answer is 'not possible' (FR-8, FR-33)", async () => {
  const answer = await link(db, clock, "ana", benCode, "r1", {
    beforeSwitch: async () => { await db.doc(`invites/${benCode}`).delete(); },
  });

  assert.deepEqual(answer, { result: "NOT_POSSIBLE" });
  assert.equal(await pointer("ana"), "ana");
  assert.equal(await pointer("ben"), "ben");
  for (const home of ["ana", "ben"]) assert.equal((await db.doc(`households/${home}`).get()).data()!.retiredAt, undefined);
  assert.equal((await db.doc(`invites/${anaCode}`).get()).exists, true);
  assert.equal((await db.doc("users/ana/private/invite").get()).exists, true);
});

test("what was built before a failed switch is invisible: no pointer reaches it (FR-33)", async () => {
  await link(db, clock, "ana", benCode, "r1", { beforeSwitch: async () => { await db.doc(`invites/${benCode}`).delete(); } });
  const orphan = linkedHouseholdId("ana", "r1");
  assert.equal((await db.doc(`households/${orphan}`).get()).exists, false);
  assert.ok((await tasksOf(orphan)).length > 0);
  assert.notEqual(await pointer("ana"), orphan);
});

test("if only the household of the owner is held by another operation, it is busy (FR-36)", async () => {
  await acquireAll(db, clock, ["h_ben"], "someone-else");
  assert.deepEqual(await link(db, clock, "ana", benCode, "r1"), { result: "BUSY" });
});

test("a lock held under the same request id by another person is not mine (FR-36)", async () => {
  await ensureHousehold(db, clock, "cleo");
  await acquireAll(db, clock, ["u_ben"], "r1");
  assert.deepEqual(await link(db, clock, "cleo", benCode, "r1"), { result: "BUSY" });
});

test("two people using the same request id make two different households (FR-35)", async () => {
  await ensureHousehold(db, clock, "cleo");
  await ensureHousehold(db, clock, "dan");
  const dan = (await db.doc("users/dan/private/invite").get()).data()!.code as string;
  const a = await link(db, clock, "ana", benCode, "same");
  const c = await link(db, clock, "cleo", dan, "same");
  assert.equal(a.result, "DONE");
  assert.equal(c.result, "DONE");
  assert.notEqual(a.householdId, c.householdId);
});

test("a lookup whose owner's household does not list the owner alone is not possible (FR-16)", async () => {
  await db.doc("households/ben").update({ members: ["zed"] });
  assert.deepEqual(await link(db, clock, "ana", benCode, "r1"), { result: "NOT_POSSIBLE" });
});

const lockIds = async () => (await db.collection("locks").get()).docs.map((d) => d.id);

test("the household being built is locked until the switch, so the cleanup cannot take it for an orphan (FR-39, FR-40)", async () => {
  let during: string[] = [];
  await link(db, clock, "ana", benCode, "r1", { beforeSwitch: async () => { during = await lockIds(); } });

  assert.ok(during.includes(`h_${linkedHouseholdId("ana", "r1")}`));
  assert.deepEqual(await lockIds(), []);
});
