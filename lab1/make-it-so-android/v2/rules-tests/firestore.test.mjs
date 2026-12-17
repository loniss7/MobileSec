import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { after, before, beforeEach, describe, it } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import {
  collection, deleteDoc, doc, getDoc, getDocs, query, setDoc, updateDoc, where
} from 'firebase/firestore';

const projectId = 'demo-make-it-so-lab';
let environment;

before(async () => {
  if (!process.env.FIRESTORE_EMULATOR_HOST) {
    throw new Error('Run the tests through firebase emulators:exec.');
  }
  environment = await initializeTestEnvironment({
    projectId,
    firestore: { rules: await readFile(new URL('../firestore.rules', import.meta.url), 'utf8') }
  });
});

beforeEach(async () => {
  await environment.clearFirestore();
});

after(async () => {
  await environment?.cleanup();
});

function asUser(uid, provider = 'password') {
  return environment.authenticatedContext(uid, {
    firebase: { sign_in_provider: provider }
  }).firestore();
}

for (const [collectionName, ownerField] of [['todoitems', 'ownerId'], ['todolist', 'userId']]) {
  const localDocument = (firestore, id) => doc(firestore, collectionName, id);
  const ownData = { [ownerField]: 'alice', title: 'Alice task' };

  async function seedAliceTask() {
    await environment.withSecurityRulesDisabled(async context => {
      await setDoc(localDocument(context.firestore(), 'alice-task'), ownData);
    });
  }

  describe(collectionName, () => {
    it('allows the owner to create, read, query, update and delete', async () => {
      const firestore = asUser('alice', 'google.com');
      const reference = localDocument(firestore, 'alice-task');
      await assertSucceeds(setDoc(reference, ownData));
      await assertSucceeds(getDoc(reference));

      await assertSucceeds(setDoc(localDocument(asUser('bob'), 'bob-task'), {
        [ownerField]: 'bob',
        title: 'Bob task'
      }));
      const snapshot = await assertSucceeds(getDocs(query(
        collection(firestore, collectionName), where(ownerField, '==', 'alice')
      )));
      assert.deepEqual(snapshot.docs.map(document => document.id), ['alice-task']);

      await assertSucceeds(updateDoc(reference, { title: 'Updated' }));
      await assertSucceeds(deleteDoc(reference));
    });

    it('rejects foreign reads, writes and unrestricted queries', async () => {
      await seedAliceTask();
      const firestore = asUser('bob');
      const reference = localDocument(firestore, 'alice-task');
      await assertFails(getDoc(reference));
      await assertFails(getDocs(collection(firestore, collectionName)));
      await assertFails(getDocs(query(
        collection(firestore, collectionName), where(ownerField, '==', 'alice')
      )));
      await assertFails(updateDoc(reference, { title: 'Bob edit' }));
      await assertFails(deleteDoc(reference));
      await assertFails(setDoc(localDocument(firestore, 'forged-task'), ownData));
    });

    it('keeps the document owner immutable', async () => {
      await seedAliceTask();
      const reference = localDocument(asUser('alice'), 'alice-task');
      await assertFails(updateDoc(reference, { [ownerField]: 'bob' }));
      await assertFails(setDoc(reference, { title: 'Missing owner' }));
    });

    it('rejects guests and anonymous users, even with the matching UID', async () => {
      await seedAliceTask();
      const guest = environment.unauthenticatedContext().firestore();
      const anonymous = asUser('alice', 'anonymous');
      for (const firestore of [guest, anonymous]) {
        const reference = localDocument(firestore, 'alice-task');
        await assertFails(getDoc(reference));
        await assertFails(getDocs(query(
          collection(firestore, collectionName), where(ownerField, '==', 'alice')
        )));
        await assertFails(setDoc(localDocument(firestore, 'new-task'), ownData));
        await assertFails(updateDoc(reference, { title: 'Edit' }));
        await assertFails(deleteDoc(reference));
      }
    });
  });
}
