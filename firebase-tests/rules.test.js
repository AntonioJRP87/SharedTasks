import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, getDoc, getDocs, collection, setDoc, updateDoc, deleteDoc, serverTimestamp, Timestamp, writeBatch, increment } from 'firebase/firestore';
import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';
import { before, after, beforeEach, describe, test } from 'node:test';

let env;
const H = 'h1';
const ana = () => env.authenticatedContext('ana').firestore();
const ben = () => env.authenticatedContext('ben').firestore();
const eve = () => env.authenticatedContext('eve').firestore();
const anon = () => env.unauthenticatedContext().firestore();

const task = (over = {}) => ({
  title: 'ITV', deadline: { kind: 'DAY', day: '2027-01-10', instant: null }, responsible: 'ana',
  repeat: 'NONE', status: 'PENDING', createdBy: 'ana', createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  doneBy: null, doneAt: null, deletedAt: null, ...over,
});
const stored = (over = {}) => task({ createdAt: Timestamp.fromMillis(1000), updatedAt: Timestamp.fromMillis(1000), ...over });

const count = `households/${H}/meta/count`;
/** The writes of `fill` and the move of the counter, in one batch, as the app makes them. */
const counted = (db, delta, fill) => {
  const batch = writeBatch(db);
  fill(batch, db);
  batch.update(doc(db, count), { visible: increment(delta) });
  return batch.commit();
};
const create = (db, path, data = task()) => counted(db, 1, (b, db) => b.set(doc(db, path), data));
const remove = (db, path) => counted(db, -1, (b, db) => b.update(doc(db, path), { deletedAt: serverTimestamp(), updatedAt: serverTimestamp() }));
const restore = (db, path, over = {}) => counted(db, 1, (b, db) => b.update(doc(db, path), { deletedAt: null, updatedAt: serverTimestamp(), ...over }));
const setCount = (visible) => env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), count), { visible }));

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-sharedtasks',
    firestore: { rules: readFileSync('../firestore.rules', 'utf8'), host: '127.0.0.1', port: 8080 },
  });
});
after(() => env.cleanup());

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await setDoc(doc(db, 'memberships/ana'), { householdId: H });
    await setDoc(doc(db, 'memberships/ben'), { householdId: H });
    await setDoc(doc(db, 'memberships/eve'), { householdId: 'h2' });
    await setDoc(doc(db, `households/${H}`), { members: ['ana', 'ben'] });
    await setDoc(doc(db, count), { visible: 1 }); // t1; `gone` is deleted and does not count
    await setDoc(doc(db, 'users/ana'), { name: 'Ana', color: 'TEAL' });
    await setDoc(doc(db, 'users/ben'), { name: 'Ben', color: 'PURPLE' });
    await setDoc(doc(db, 'users/ana/private/preferences'), { enabled: true });
    await setDoc(doc(db, 'users/ana/private/invite'), { code: 'CODE0001' });
    await setDoc(doc(db, 'users/ana/devices/d1'), { token: 't' });
    await setDoc(doc(db, 'invites/CODE0001'), { ownerUid: 'ana' });
    await setDoc(doc(db, `households/${H}/tasks/t1`), stored());
    await setDoc(doc(db, `households/${H}/tasks/gone`), stored({ deletedAt: Timestamp.fromMillis(1000) }));
    await setDoc(doc(db, `households/${H}/tasks/t1/activity/a1`), { kind: 'CREATED', by: 'ana', at: Timestamp.fromMillis(1000), detail: null });
    await setDoc(doc(db, `households/${H}/tasks/gone/activity/a1`), { kind: 'CREATED', by: 'ana', at: Timestamp.fromMillis(1000), detail: null });
  });
});

describe('profile and private data (FR-4)', () => {
  test('the partner reads the profile', () => assertSucceeds(getDoc(doc(ben(), 'users/ana'))));
  test('a stranger does not read the profile', () => assertFails(getDoc(doc(eve(), 'users/ana'))));
  test('nobody signed out reads a profile', () => assertFails(getDoc(doc(anon(), 'users/ana'))));
  test('the partner does not read preferences', () => assertFails(getDoc(doc(ben(), 'users/ana/private/preferences'))));
  test('the owner reads and writes preferences', async () => {
    await assertSucceeds(getDoc(doc(ana(), 'users/ana/private/preferences')));
    await assertSucceeds(setDoc(doc(ana(), 'users/ana/private/preferences'), { enabled: false }));
  });
  test('the partner does not read the invite code', () => assertFails(getDoc(doc(ben(), 'users/ana/private/invite'))));
  test('the owner reads but does not write the invite code', async () => {
    await assertSucceeds(getDoc(doc(ana(), 'users/ana/private/invite')));
    await assertFails(setDoc(doc(ana(), 'users/ana/private/invite'), { code: 'MINE' }));
  });
  test('the partner does not read or write devices', async () => {
    await assertFails(getDoc(doc(ben(), 'users/ana/devices/d1')));
    await assertFails(setDoc(doc(ben(), 'users/ana/devices/d2'), { token: 'x' }));
  });
  test('the owner manages own devices', () => assertSucceeds(setDoc(doc(ana(), 'users/ana/devices/d2'), { token: 'x' })));
  test('nobody writes the profile of another person', () => assertFails(setDoc(doc(ben(), 'users/ana'), { name: 'X', color: 'TEAL' })));
  test('the owner writes the profile with a valid name and color', () => assertSucceeds(setDoc(doc(ana(), 'users/ana'), { name: 'Ana B', color: 'GRAPHITE' })));
  test('a profile name over 40 characters or a wrong color is rejected', async () => {
    await assertFails(setDoc(doc(ana(), 'users/ana'), { name: 'n'.repeat(41), color: 'TEAL' }));
    await assertFails(setDoc(doc(ana(), 'users/ana'), { name: 'Ana', color: 'NEON' }));
  });
  test('a profile without name is accepted', () => assertSucceeds(setDoc(doc(ana(), 'users/ana'), { name: null, color: 'TEAL' })));
});

describe('pointers, invitations and households (FR-10, FR-11, FR-13, FR-38, NFR-2)', () => {
  test('nobody reads invites', async () => {
    await assertFails(getDoc(doc(ana(), 'invites/CODE0001')));
    await assertFails(getDocs(collection(ana(), 'invites')));
  });
  test('nobody writes invites', () => assertFails(setDoc(doc(ana(), 'invites/NEW'), { ownerUid: 'ana' })));
  test('a person reads only own membership', async () => {
    await assertSucceeds(getDoc(doc(ana(), 'memberships/ana')));
    await assertFails(getDoc(doc(ana(), 'memberships/ben')));
    await assertFails(getDocs(collection(ana(), 'memberships')));
  });
  test('a client cannot change its own householdId', async () => {
    await assertFails(setDoc(doc(ana(), 'memberships/ana'), { householdId: 'other' }));
    await assertFails(updateDoc(doc(ana(), 'memberships/ana'), { householdId: 'other' }));
  });
  test('a client cannot create a membership', () => assertFails(setDoc(doc(eve(), 'memberships/new'), { householdId: H })));
  test('members read the household but nobody writes it', async () => {
    await assertSucceeds(getDoc(doc(ana(), `households/${H}`)));
    await assertFails(getDoc(doc(eve(), `households/${H}`)));
    await assertFails(updateDoc(doc(ana(), `households/${H}`), { members: ['ana', 'eve'] }));
    await assertFails(setDoc(doc(eve(), 'households/new'), { members: ['eve'] }));
  });
});

describe('tasks (FR-14 to FR-26, FR-36)', () => {
  const path = (id) => `households/${H}/tasks/${id}`;
  test('members read tasks, strangers do not', async () => {
    await assertSucceeds(getDoc(doc(ben(), path('t1'))));
    await assertFails(getDoc(doc(eve(), path('t1'))));
  });
  test('a member creates a valid task', () => assertSucceeds(create(ana(), path('new'))));
  test('a stranger cannot create tasks in the household', () => assertFails(create(eve(), path('new'), task({ createdBy: 'eve' }))));
  test('an empty title, a 101-character title or a foreign createdBy is rejected', async () => {
    await assertFails(create(ana(), path('n1'), task({ title: '' })));
    await assertFails(create(ana(), path('n2'), task({ title: 't'.repeat(101) })));
    await assertSucceeds(create(ana(), path('n3'), task({ title: 't'.repeat(100) })));
    await assertFails(create(ana(), path('n4'), task({ createdBy: 'ben' })));
  });
  test('a deadline out of range or a task created already deleted is rejected', async () => {
    await assertFails(create(ana(), path('n1'), task({ deadline: { kind: 'DAY', day: '1999-12-31', instant: null } })));
    await assertFails(create(ana(), path('n2'), task({ deadline: { kind: 'DAY', day: '2101-01-01', instant: null } })));
    await assertFails(create(ana(), path('n3'), task({ deletedAt: serverTimestamp() })));
  });
  test('the partner edits single fields (field-level merge)', async () => {
    await assertSucceeds(updateDoc(doc(ben(), path('t1')), { title: 'Boiler', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(doc(ana(), path('t1')), { responsible: 'BOTH', updatedAt: serverTimestamp() }));
  });
  test('createdBy cannot change and the title stays valid on edit', async () => {
    await assertFails(updateDoc(doc(ben(), path('t1')), { createdBy: 'ben' }));
    await assertFails(updateDoc(doc(ben(), path('t1')), { title: '' }));
  });
  test('editing a deleted task is rejected (deleting wins)', async () => {
    await assertFails(updateDoc(doc(ben(), path('gone')), { title: 'Late edit', updatedAt: serverTimestamp() }));
  });
  test('deleting a task writes deletedAt', () => assertSucceeds(remove(ana(), path('t1'))));
  test('undoing a delete only restores deletedAt', async () => {
    await assertSucceeds(restore(ana(), path('gone')));
  });
  test('an undo that also changes something else is rejected', async () => {
    await assertFails(restore(ana(), path('gone'), { title: 'Sneaky' }));
  });
  test('writing the next-period task again identical is accepted, changing a field is rejected', async () => {
    await assertSucceeds(setDoc(doc(ana(), path('t1')), task()));
    await assertFails(setDoc(doc(ana(), path('t1')), task({ title: 'Different' })));
  });
  test('a task cannot be purged before it is deleted or inside the undo window', async () => {
    await assertFails(deleteDoc(doc(ana(), path('t1'))));
    await assertSucceeds(remove(ana(), path('t1')));
    await assertFails(deleteDoc(doc(ana(), path('t1'))));
  });
  test('a task deleted long ago can be purged together with its activity', async () => {
    await assertSucceeds(deleteDoc(doc(ana(), `${path('gone')}/activity/a1`)));
    await assertSucceeds(deleteDoc(doc(ana(), path('gone'))));
  });
  test('a stranger cannot purge', () => assertFails(deleteDoc(doc(eve(), path('gone')))));
});

describe('activity and notices (FR-25, FR-27)', () => {
  const act = (id) => `households/${H}/tasks/t1/activity/${id}`;
  const line = (by) => ({ kind: 'COMPLETED', by, at: serverTimestamp(), detail: null });
  test('members read and create own activity lines', async () => {
    await assertSucceeds(getDoc(doc(ben(), act('a1'))));
    await assertSucceeds(setDoc(doc(ben(), act('a2')), line('ben')));
  });
  test('a line written in the name of the partner is rejected', () => assertFails(setDoc(doc(ben(), act('a2')), line('ana'))));
  test('activity is never edited nor overwritten', async () => {
    await assertFails(updateDoc(doc(ana(), act('a1')), { detail: 'x' }));
    await assertFails(setDoc(doc(ana(), act('a1')), line('ana')));
  });
  test('activity of a live task is not deleted', () => assertFails(deleteDoc(doc(ana(), act('a1')))));
  test('strangers read no activity', () => assertFails(getDoc(doc(eve(), act('a1')))));
  test('notices are readable by members and never written by clients', async () => {
    await env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), `households/${H}/tasks/t1/notices/n1`), { person: 'ana' }));
    await assertSucceeds(getDoc(doc(ben(), `households/${H}/tasks/t1/notices/n1`)));
    await assertFails(getDoc(doc(eve(), `households/${H}/tasks/t1/notices/n1`)));
    await assertFails(setDoc(doc(ana(), `households/${H}/tasks/t1/notices/n2`), { person: 'ana' }));
  });
});

describe('the cap of 500 tasks (006: FR-12)', () => {
  const path = (id) => `households/${H}/tasks/${id}`;
  const visible = async () => (await getDoc(doc(ana(), count))).data().visible;

  test('task 500 is created and task 501 is rejected', async () => {
    await setCount(499);
    await assertSucceeds(create(ana(), path('t500')));
    await assertFails(create(ana(), path('t501')));
  });
  test('the next period of a repeating task does not pass the cap either', async () => {
    await setCount(500);
    await assertFails(counted(ana(), 1, (b, db) => {
      b.update(doc(db, path('t1')), { status: 'DONE', doneBy: 'ana', doneAt: serverTimestamp(), updatedAt: serverTimestamp() });
      b.set(doc(db, path('t1__1')), task());
    }));
  });
  test('an undo of a delete does not pass the cap', async () => {
    await setCount(500);
    await assertFails(restore(ana(), path('gone')));
  });
  test('creating, deleting and restoring without moving the counter are rejected', async () => {
    await assertFails(setDoc(doc(ana(), path('new')), task()));
    await assertFails(updateDoc(doc(ana(), path('t1')), { deletedAt: serverTimestamp(), updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(ana(), path('gone')), { deletedAt: null, updatedAt: serverTimestamp() }));
  });
  test('moving the counter the wrong way is rejected', async () => {
    await assertFails(counted(ana(), -1, (b, db) => b.set(doc(db, path('new')), task())));
    await assertFails(counted(ana(), 1, (b, db) => b.update(doc(db, path('t1')), { deletedAt: serverTimestamp(), updatedAt: serverTimestamp() })));
    await assertFails(counted(ana(), -1, (b, db) => b.update(doc(db, path('gone')), { deletedAt: null, updatedAt: serverTimestamp() })));
  });
  test('the counter only moves by one, between 0 and 500', async () => {
    await assertFails(updateDoc(doc(ana(), count), { visible: increment(2) }));
    await assertFails(updateDoc(doc(ana(), count), { visible: 1 }));
    await assertFails(updateDoc(doc(ana(), count), { visible: 2, other: true }));
    await assertFails(updateDoc(doc(ana(), count), { visible: 'two' }));
    await setCount(5);
    await assertFails(updateDoc(doc(ana(), count), { visible: 3 }));
    await setCount(0);
    await assertFails(updateDoc(doc(ana(), count), { visible: -1 }));
    await setCount(500);
    await assertFails(updateDoc(doc(ana(), count), { visible: 501 }));
  });
  test('editing a field of a task cannot move the counter', async () => {
    for (const change of [{ title: 'Boiler' }, { responsible: 'BOTH' }, { repeat: 'YEARLY' }, { deadline: { kind: 'DAY', day: '2027-02-01', instant: null } }]) {
      await assertFails(counted(ana(), 1, (b, db) => b.update(doc(db, path('t1')), { ...change, updatedAt: serverTimestamp() })));
    }
  });
  test('completing a repeating task creates the next one and counts it', async () => {
    await assertSucceeds(counted(ben(), 1, (b, db) => {
      b.update(doc(db, path('t1')), { status: 'DONE', doneBy: 'ben', doneAt: serverTimestamp(), updatedAt: serverTimestamp() });
      b.set(doc(db, path('t1__1')), task({ createdBy: 'ben' }));
      b.set(doc(db, `${path('t1')}/activity/a2`), { kind: 'COMPLETED', by: 'ben', at: serverTimestamp(), detail: null });
    }));
    assert.equal(await visible(), 2);
  });
  test('a second completion that writes the same next task is still accepted', async () => {
    const complete = (by) => counted(ana(), 1, (b, db) => {
      b.update(doc(db, path('t1')), { status: 'DONE', doneBy: by, doneAt: serverTimestamp(), updatedAt: serverTimestamp() });
      b.set(doc(db, path('t1__1')), task());
    });
    await assertSucceeds(complete('ana'));
    await assertSucceeds(complete('ben'));
  });
  test('undoing a completion deletes the next one and counts it back', async () => {
    await assertSucceeds(counted(ana(), 1, (b, db) => {
      b.update(doc(db, path('t1')), { status: 'DONE', doneBy: 'ana', doneAt: serverTimestamp(), updatedAt: serverTimestamp() });
      b.set(doc(db, path('t1__1')), task());
    }));
    await assertSucceeds(counted(ana(), -1, (b, db) => {
      b.update(doc(db, path('t1')), { status: 'PENDING', doneBy: null, doneAt: null, updatedAt: serverTimestamp() });
      b.update(doc(db, path('t1__1')), { deletedAt: serverTimestamp(), updatedAt: serverTimestamp() });
    }));
    assert.equal(await visible(), 1);
  });
  test('only members read the counter and nobody creates or removes it', async () => {
    await assertSucceeds(getDoc(doc(ben(), count)));
    await assertFails(getDoc(doc(eve(), count)));
    await assertFails(updateDoc(doc(eve(), count), { visible: increment(1) }));
    await assertFails(deleteDoc(doc(ana(), count)));
    await assertFails(setDoc(doc(eve(), 'households/h2/meta/count'), { visible: 0 }));
    await assertFails(setDoc(doc(ana(), `households/${H}/meta/other`), { visible: 0 }));
  });
});

describe('server bookkeeping is closed to clients (006: FR-1)', () => {
  for (const path of ['operations/ana__r1', 'locks/u_ana', 'attempts_accounts/ana', 'attempts_codes/hash', 'pendingDeletions/ana']) {
    test(`${path.split('/')[0]} is neither read nor written`, async () => {
      await env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), path), { x: 1 }));
      await assertFails(getDoc(doc(ana(), path)));
      await assertFails(getDocs(collection(ana(), path.split('/')[0])));
      await assertFails(setDoc(doc(ana(), path), { x: 2 }));
      await assertFails(deleteDoc(doc(ana(), path)));
    });
  }
});
