// Entry point: only registers the functions. The logic is in `handlers.ts` and the operations (spec 006).
import { getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { onCall } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { cleanup as runCleanup } from "./cleanup/cleanup";
import { systemClock } from "./core/clock";
import { log } from "./core/log";
import { makeHandlers } from "./handlers";

if (getApps().length === 0) initializeApp();

const deps = { db: getFirestore(), auth: getAuth(), clock: systemClock };
const handlers = makeHandlers(deps);

// Operations take 10 s or less (NFR-1); the margin covers a cold start and a copy of 500 tasks.
// The app calls the functions in this region (`FunctionsPairingSource`): change both together.
const region = "europe-west1";
const callable = { timeoutSeconds: 60, region } as const;
// These read, write and delete thousands of documents, and need more than the default size to do it in time (NFR-1).
const heavy = { ...callable, memory: "512MiB", cpu: 2 } as const;

export const ensureHousehold = onCall(callable, (request) => handlers.ensureHousehold(request));
export const inviteCode = onCall(callable, (request) => handlers.inviteCode(request));
export const link = onCall(heavy, (request) => handlers.link(request));
export const unlink = onCall(heavy, (request) => handlers.unlink(request));
export const deleteAccount = onCall(heavy, (request) => handlers.deleteAccount(request));

/** Every hour (FR-40). A failing run raises, so the platform reports it and the next one picks up where it stopped. */
export const cleanup = onSchedule({ schedule: "every 1 hours", timeoutSeconds: 540, region }, async () => {
  const started = performance.now();
  try {
    await runCleanup(deps.db, deps.auth, deps.clock);
    log({ kind: "cleanup", result: "DONE", durationMs: Math.round(performance.now() - started) });
  } catch (error) {
    log({ kind: "cleanup", result: "ERROR", durationMs: Math.round(performance.now() - started) });
    throw error;
  }
});
