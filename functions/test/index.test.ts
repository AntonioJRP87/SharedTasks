import { test } from "node:test";
import assert from "node:assert/strict";
import { testDb } from "./support/db";

test("index registers the five callable functions and the hourly cleanup, and nothing else (T10)", async () => {
  testDb(); // the Firebase app, pointed at the emulator
  const exported = await import("../src/index");
  assert.deepEqual(Object.keys(exported).sort(), ["cleanup", "deleteAccount", "ensureHousehold", "inviteCode", "link", "unlink"]);
  for (const name of ["ensureHousehold", "inviteCode", "link", "unlink", "deleteAccount"] as const) {
    assert.equal(typeof exported[name], "function", name);
    assert.ok("__endpoint" in exported[name], `${name} is a deployable function`);
  }
  // the app calls them in this region: changing it here means changing `FunctionsPairingSource` too
  for (const name of Object.keys(exported) as (keyof typeof exported)[]) {
    assert.deepEqual((exported[name] as unknown as { __endpoint: { region: string[] } }).__endpoint.region, ["europe-west1"], name);
  }
  assert.deepEqual((exported.cleanup as unknown as { __endpoint: { scheduleTrigger: { schedule: string } } }).__endpoint.scheduleTrigger.schedule, "every 1 hours");
});

test("the operations that copy or delete a whole household get more memory and CPU (NFR-1)", async () => {
  testDb();
  const exported = await import("../src/index");
  const sizeOf = (fn: unknown) => {
    const { availableMemoryMb, cpu } = (fn as { __endpoint: { availableMemoryMb?: unknown; cpu?: unknown } }).__endpoint;
    return [availableMemoryMb, cpu];
  };
  for (const name of ["link", "unlink", "deleteAccount"] as const) assert.deepEqual(sizeOf(exported[name]), [512, 2], name);
  // the light ones stay on the default size
  for (const name of ["ensureHousehold", "inviteCode"] as const) assert.notDeepEqual(sizeOf(exported[name]), [512, 2], name);
});
