import type { DocumentData, Firestore } from "firebase-admin/firestore";
import { fastWriter } from "./bulk";

/** Where tasks are read from, and how they change on the way. */
export interface CopySource {
  householdId: string;
  /** Stable text (the owner's uid) added to a task id when two sources have the same one. */
  tag: string;
  /** Rewrites a task, or returns null to leave it out (e.g. the tasks of the other person when unlinking). */
  transformTask?: (task: DocumentData) => DocumentData | null;
  /** Rewrites each activity line (e.g. to remove who left, FR-26). */
  transformActivity?: (entry: DocumentData) => DocumentData;
  /** Rewrites each notice, or returns null to leave it out (e.g. those addressed to a person who left). */
  transformNotice?: (notice: DocumentData) => DocumentData | null;
}

/** How many tasks have their activity and notices read at the same time. */
const READ_CONCURRENCY = 50;

const PERIOD_SUFFIX = /^(.*)__(\d+)$/;

/** A repeating task is `{root}__{n}`; every task of its chain shares the root. */
export const rootOf = (id: string): string => PERIOD_SUFFIX.exec(id)?.[1] ?? id;

/** The id a task takes when its root collides: the tag goes into the root, so the whole chain stays together. */
export function suffixedId(id: string, tag: string): string {
  const match = PERIOD_SUFFIX.exec(id);
  return match ? `${match[1]}-${tag}__${match[2]}` : `${id}-${tag}`;
}

interface Read {
  id: string;
  task: DocumentData;
  activity: { id: string; data: DocumentData }[];
  notices: { id: string; data: DocumentData }[];
}

async function readSource(db: Firestore, source: CopySource): Promise<Read[]> {
  const tasks = await db.collection(`households/${source.householdId}/tasks`).get();
  // A deleted task is gone: inside its undo window it is not carried over (FR-30), after it it is awaiting the purge.
  const alive = tasks.docs.filter((doc) => doc.data().deletedAt == null);
  const reads: Read[] = [];
  for (let i = 0; i < alive.length; i += READ_CONCURRENCY) {
    const chunk = await Promise.all(
      alive.slice(i, i + READ_CONCURRENCY).map(async (doc): Promise<Read | null> => {
        const task = source.transformTask ? source.transformTask(doc.data()) : doc.data();
        if (!task) return null;
        const [activity, notices] = await Promise.all([doc.ref.collection("activity").get(), doc.ref.collection("notices").get()]);
        return {
          id: doc.id,
          task,
          activity: activity.docs.map((d) => ({ id: d.id, data: source.transformActivity ? source.transformActivity(d.data()) : d.data() })),
          notices: notices.docs.flatMap((d) => {
            const data = source.transformNotice ? source.transformNotice(d.data()) : d.data();
            return data ? [{ id: d.id, data }] : [];
          }),
        };
      }),
    );
    reads.push(...chunk.filter((r): r is Read => r !== null));
  }
  return reads;
}

/**
 * Builds the tasks of a new household out of one or more households, without anyone seeing it yet: it writes no
 * member list and no pointer (that is `flip`). Every write is a `set` with a deterministic id, so repeating the copy
 * after a cut leaves exactly the same (FR-33, FR-35). Returns how many tasks it copied, also stored as the counter.
 *
 * When two sources have a task root in common, the first keeps it and later ones take a stable suffix, so no task is
 * lost or overwritten (FR-14).
 */
export async function copyTasks(db: Firestore, targetId: string, sources: CopySource[]): Promise<number> {
  const writer = fastWriter(db);
  const pending: Promise<unknown>[] = [];
  const set = (path: string, data: DocumentData) => pending.push(writer.set(db.doc(path), data));

  const taken = new Set<string>();
  let copied = 0;
  for (const source of sources) {
    const reads = await readSource(db, source);
    const roots = new Set(reads.map((r) => rootOf(r.id)));
    const collides = [...roots].some((root) => taken.has(root));
    for (const read of reads) {
      const id = collides ? suffixedId(read.id, source.tag) : read.id;
      const base = `households/${targetId}/tasks/${id}`;
      set(base, read.task);
      read.activity.forEach((a) => set(`${base}/activity/${a.id}`, a.data));
      read.notices.forEach((n) => set(`${base}/notices/${n.id}`, n.data));
      copied++;
    }
    // Roots are registered after the whole source is placed, so tasks of one source never collide among themselves.
    reads.forEach((r) => taken.add(collides ? rootOf(suffixedId(r.id, source.tag)) : rootOf(r.id)));
  }
  set(`households/${targetId}/meta/count`, { visible: copied });

  await writer.close();
  await Promise.all(pending);
  return copied;
}
