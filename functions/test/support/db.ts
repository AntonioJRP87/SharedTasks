import { getApps, initializeApp } from "firebase-admin/app";
import { type Auth, getAuth } from "firebase-admin/auth";
import { type Firestore, getFirestore } from "firebase-admin/firestore";

export const TEST_PROJECT = "demo-sharedtasks";

/** The Firestore emulator, started by `firebase emulators:exec` (it sets FIRESTORE_EMULATOR_HOST). Fake data only (NFR-4). */
export function testDb(): Firestore {
  if (!process.env.FIRESTORE_EMULATOR_HOST) throw new Error("Run the tests with `npm test`: they need the Firestore emulator.");
  if (getApps().length === 0) initializeApp({ projectId: TEST_PROJECT });
  return getFirestore();
}

/** Empties the emulator between tests. */
export async function clearAll(): Promise<void> {
  const response = await fetch(
    `http://${process.env.FIRESTORE_EMULATOR_HOST}/emulator/v1/projects/${TEST_PROJECT}/databases/(default)/documents`,
    { method: "DELETE" },
  );
  if (!response.ok) throw new Error(`Could not clear the emulator: ${response.status}`);
}

/** Every document of the database as `path → data`, to compare before and after. Leave out the bookkeeping collections. */
export async function dump(db: Firestore, skip: string[] = ["attempts_accounts", "attempts_codes", "locks", "operations"]): Promise<Record<string, unknown>> {
  const out: Record<string, unknown> = {};
  async function walk(collections: FirebaseFirestore.CollectionReference[]) {
    for (const collection of collections) {
      for (const doc of (await collection.get()).docs) {
        out[doc.ref.path] = doc.data();
        await walk(await doc.ref.listCollections());
      }
    }
  }
  await walk((await db.listCollections()).filter((c) => !skip.includes(c.id)));
  return out;
}

/** The Auth emulator (FIREBASE_AUTH_EMULATOR_HOST is set by `firebase emulators:exec`). Fake accounts only. */
export function testAuth(): Auth {
  if (!process.env.FIREBASE_AUTH_EMULATOR_HOST) throw new Error("Run the tests with `npm test`: they need the Auth emulator.");
  testDb();
  return getAuth();
}

/** Removes every account of the Auth emulator. */
export async function clearAccounts(): Promise<void> {
  const response = await fetch(`http://${process.env.FIREBASE_AUTH_EMULATOR_HOST}/emulator/v1/projects/${TEST_PROJECT}/accounts`, { method: "DELETE" });
  if (!response.ok) throw new Error(`Could not clear the accounts: ${response.status}`);
}
