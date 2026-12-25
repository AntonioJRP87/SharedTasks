import type { BulkWriter, DocumentReference, Firestore } from "firebase-admin/firestore";

/**
 * A writer without the default ramp-up of 500 writes per second: a household is a few thousand documents and an
 * operation has 10 s for all of them (NFR-1). Failed writes are still retried by the writer.
 */
export const fastWriter = (db: Firestore): BulkWriter => db.bulkWriter({ throttling: false });

/** Deletes a document and everything under it, at the same speed. */
export async function deleteTree(db: Firestore, ref: DocumentReference): Promise<void> {
  const writer = fastWriter(db);
  await db.recursiveDelete(ref, writer);
  await writer.close();
}
