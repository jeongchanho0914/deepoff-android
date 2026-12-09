// Scenarios: docs/specs/profile-alarm.feature (profile character + friend alarms). Same titles as the scenarios.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { after, before, beforeEach, it } = require('node:test');
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require('@firebase/rules-unit-testing');
const {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  where,
  writeBatch,
} = require('firebase/firestore');

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: 'demo-deepoff-alarm', // own project: node --test runs files in parallel and clearFirestore is per project
    firestore: {
      rules: fs.readFileSync(process.env.RULES_FILE || path.join(__dirname, '../../firestore.rules'), 'utf8'),
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv.cleanup();
});

const CHARACTER_IDS = [
  'kkamangi', 'juhongi', 'ivory', 'yeoneo', 'boksunga',
  'jaetbit', 'bulkkot', 'saessak', 'wanggwan', 'dalmuri',
];
const HOUR = 3600 * 1000;
const DAY = 24 * HOUR;

function userDb(uid, emailVerified = true) {
  return testEnv.authenticatedContext(uid, {
    email: `${uid}@example.com`,
    email_verified: emailVerified,
  }).firestore();
}

function profile(uid, friendCode) {
  return {
    uid,
    nickname: uid,
    friendCode,
    todayDate: '2026-12-09',
    todayFocusMinutes: 30,
    weekKey: '2026-W50',
    weekFocusMinutes: 180,
    streakDays: 2,
    isFocusingNow: false,
    focusStartEpochMs: 0,
    platform: 'android',
    updatedAt: Timestamp.now(),
  };
}

async function seed(entries) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    for (const [pathName, data] of entries) {
      await setDoc(doc(db, pathName), data);
    }
  });
}

async function seedAccount(uid, friendCode) {
  await seed([
    [`users/${uid}`, profile(uid, friendCode)],
    [`publicProfiles/${uid}`, { uid, nickname: uid, friendCode, updatedAt: Timestamp.now() }],
    [`friendCodes/${friendCode}`, { uid, nickname: uid, updatedAt: Timestamp.now() }],
  ]);
}

// What the client writes when the user picks a character: both documents in one batch, merged.
function characterBatch(db, uid, usersId, publicId) {
  const batch = writeBatch(db);
  batch.set(doc(db, `users/${uid}`), { characterId: usersId, updatedAt: serverTimestamp() }, { merge: true });
  batch.set(doc(db, `publicProfiles/${uid}`), { uid, characterId: publicId, updatedAt: serverTimestamp() }, { merge: true });
  return batch;
}

async function befriend(a, b) {
  await seed([
    [`users/${a}/friends/${b}`, { friendUid: b, addedAt: Timestamp.now() }],
    [`users/${b}/friends/${a}`, { friendUid: a, addedAt: Timestamp.now() }],
  ]);
}

function newAlarm(from, to, over = {}) {
  return {
    from,
    to,
    kind: 'preset',
    text: 'wake',
    fireAt: serverTimestamp(),
    createdAt: serverTimestamp(),
    status: 'pending',
    ...over,
  };
}

function storedAlarm(from, to, over = {}) {
  return {
    from,
    to,
    kind: 'preset',
    text: 'wake',
    fireAt: Timestamp.fromMillis(Date.now() + HOUR),
    createdAt: Timestamp.fromMillis(Date.now() - HOUR),
    status: 'pending',
    ...over,
  };
}

const alarmRef = (db, from, slot = 0) => doc(db, `friendAlarms/${from}_${slot}`);

// ── c1: profile character ──

it('characterId is stored on users and publicProfiles for every allow-listed id', async () => {
  await seedAccount('alice', 'ABCDEFGH');
  const db = userDb('alice');
  for (const id of CHARACTER_IDS) {
    await assertSucceeds(characterBatch(db, 'alice', id, id).commit());
  }
});

it('an unknown characterId is rejected', async () => {
  await seedAccount('alice', 'ABCDEFGH');
  const db = userDb('alice');
  await assertFails(characterBatch(db, 'alice', 'dragon', 'dragon').commit());
  await assertFails(setDoc(doc(db, 'users/alice'), { characterId: 'dragon', updatedAt: serverTimestamp() }, { merge: true }));
  await assertFails(setDoc(doc(db, 'publicProfiles/alice'), { uid: 'alice', characterId: 7, updatedAt: serverTimestamp() }, { merge: true }));
  await assertFails(characterBatch(db, 'alice', 'ivory', 'ivory ').commit());
});

it('publicProfiles characterId must match the users document', async () => {
  await seedAccount('alice', 'ABCDEFGH');
  const db = userDb('alice');
  await assertFails(characterBatch(db, 'alice', 'ivory', 'wanggwan').commit());
  await assertFails(characterBatch(db, 'alice', 'ivory', 'yeoneo').commit());
  // The public profile alone cannot move to a character the users document does not have.
  await assertFails(setDoc(doc(db, 'publicProfiles/alice'), { uid: 'alice', characterId: 'ivory', updatedAt: serverTimestamp() }, { merge: true }));
});

it('a friend sees the friend\'s characterId', async () => {
  await seedAccount('alice', 'ABCDEFGH');
  await assertSucceeds(characterBatch(userDb('alice'), 'alice', 'bulkkot', 'bulkkot').commit());
  await befriend('alice', 'bob');
  const bob = userDb('bob');
  assert.equal((await assertSucceeds(getDoc(doc(bob, 'users/alice')))).data().characterId, 'bulkkot');
  assert.equal((await assertSucceeds(getDoc(doc(bob, 'publicProfiles/alice')))).data().characterId, 'bulkkot');
  // A stranger still cannot read the full profile.
  await assertFails(getDoc(doc(userDb('carol'), 'users/alice')));
});

// ── c2: sending ──

it('a preset alarm to a friend is accepted', async () => {
  await befriend('alice', 'bob');
  await assertSucceeds(setDoc(alarmRef(userDb('alice'), 'alice'), newAlarm('alice', 'bob')));
});

it('a custom alarm of at most 16 characters is accepted', async () => {
  await befriend('alice', 'bob');
  const db = userDb('alice');
  await assertSucceeds(setDoc(alarmRef(db, 'alice', 0), newAlarm('alice', 'bob', { kind: 'custom', text: '1234567890123456' })));
  await assertSucceeds(setDoc(alarmRef(db, 'alice', 1), newAlarm('alice', 'bob', { kind: 'custom', text: ' 일어나 ' })));
});

it('an alarm to someone who is not a friend is refused', async () => {
  await assertFails(setDoc(alarmRef(userDb('alice'), 'alice'), newAlarm('alice', 'bob')));
  // One-sided entry (only the sender lists the recipient) is not enough either.
  await seed([['users/alice/friends/bob', { friendUid: 'bob', addedAt: Timestamp.now() }]]);
  await assertFails(setDoc(alarmRef(userDb('alice'), 'alice'), newAlarm('alice', 'bob')));
});

it('an alarm to a user who removed the sender is refused', async () => {
  await seed([['users/alice/friends/bob', { friendUid: 'bob', addedAt: Timestamp.now() }]]);
  await assertFails(setDoc(alarmRef(userDb('alice'), 'alice'), newAlarm('alice', 'bob')));
});

it('an alarm with any extra field is refused', async () => {
  await befriend('alice', 'bob');
  const db = userDb('alice');
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'bob', { appName: 'YouTube' })));
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'bob', { reply: '일어났어요' })));
  const { createdAt, ...withoutCreatedAt } = newAlarm('alice', 'bob');
  await assertFails(setDoc(alarmRef(db, 'alice'), withoutCreatedAt));
});

it('custom text longer than 16 characters or blank is refused', async () => {
  await befriend('alice', 'bob');
  const db = userDb('alice');
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'bob', { kind: 'custom', text: '12345678901234567' })));
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'bob', { kind: 'custom', text: '   ' })));
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'bob', { kind: 'custom', text: '' })));
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'bob', { kind: 'custom', text: 42 })));
});

it('an unknown preset id is refused', async () => {
  await befriend('alice', 'bob');
  const db = userDb('alice');
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'bob', { text: 'youtube' })));
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'bob', { kind: 'other', text: 'wake' })));
  for (const [slot, id] of ['wake', 'focus', 'rest', 'sleep', 'water'].entries()) {
    await assertSucceeds(setDoc(alarmRef(db, 'alice', slot), newAlarm('alice', 'bob', { text: id })));
  }
});

it('fireAt in the past or more than 7 days ahead is refused', async () => {
  await befriend('alice', 'bob');
  const db = userDb('alice');
  const at = (ms) => Timestamp.fromMillis(Date.now() + ms);
  await assertFails(setDoc(alarmRef(db, 'alice', 0), newAlarm('alice', 'bob', { fireAt: at(-HOUR) })));
  await assertFails(setDoc(alarmRef(db, 'alice', 1), newAlarm('alice', 'bob', { fireAt: at(7 * DAY + HOUR) })));
  await assertFails(setDoc(alarmRef(db, 'alice', 2), newAlarm('alice', 'bob', { fireAt: 'soon' })));
  await assertSucceeds(setDoc(alarmRef(db, 'alice', 3), newAlarm('alice', 'bob', { fireAt: at(6 * DAY) })));
});

it('createdAt must be the server time', async () => {
  await befriend('alice', 'bob');
  const db = userDb('alice');
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'bob', { createdAt: Timestamp.fromMillis(Date.now() - DAY) })));
});

it('an alarm must start as pending and carry the sender as from', async () => {
  await befriend('alice', 'bob');
  await befriend('mallory', 'bob');
  const db = userDb('alice');
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'bob', { status: 'delivered' })));
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('mallory', 'bob')));
  await assertFails(setDoc(doc(db, 'friendAlarms/mallory_0'), newAlarm('mallory', 'bob')));
  await assertFails(setDoc(doc(db, 'friendAlarms/random-id'), newAlarm('alice', 'bob')));
  await assertFails(setDoc(alarmRef(db, 'alice'), newAlarm('alice', 'alice')));
});

it('a sender cannot keep more than 20 stored alarms', async () => {
  await befriend('alice', 'bob');
  const entries = [];
  for (let slot = 0; slot < 20; slot += 1) {
    entries.push([`friendAlarms/alice_${slot}`, storedAlarm('alice', 'bob')]);
  }
  await seed(entries);
  const db = userDb('alice');
  await assertFails(setDoc(doc(db, 'friendAlarms/alice_20'), newAlarm('alice', 'bob')));
  await assertFails(setDoc(alarmRef(db, 'alice', 7), newAlarm('alice', 'bob')));
});

it('a slot is reusable once its alarm is finished', async () => {
  await befriend('alice', 'bob');
  await seed([
    ['friendAlarms/alice_0', storedAlarm('alice', 'bob', { status: 'dismissed', reply: '일어났어요', statusAt: Timestamp.now(), repliedAt: Timestamp.now() })],
    ['friendAlarms/alice_1', storedAlarm('alice', 'bob', { status: 'pending' })],
    ['friendAlarms/alice_2', storedAlarm('alice', 'bob', { status: 'missed', statusAt: Timestamp.now() })],
    ['friendAlarms/alice_3', storedAlarm('alice', 'bob', { status: 'pending', fireAt: Timestamp.fromMillis(Date.now() - 3 * DAY) })],
  ]);
  const db = userDb('alice');
  await assertSucceeds(setDoc(alarmRef(db, 'alice', 0), newAlarm('alice', 'bob')));
  await assertFails(setDoc(alarmRef(db, 'alice', 1), newAlarm('alice', 'bob')));
  await assertSucceeds(setDoc(alarmRef(db, 'alice', 2), newAlarm('alice', 'bob')));
  await assertSucceeds(setDoc(alarmRef(db, 'alice', 3), newAlarm('alice', 'bob')));
  // The reused slot is a fresh alarm: the old reply is gone.
  assert.equal((await getDoc(alarmRef(db, 'alice', 0))).data().reply, undefined);
});

it('an unverified user cannot send an alarm', async () => {
  await befriend('alice', 'bob');
  await assertFails(setDoc(alarmRef(userDb('alice', false), 'alice'), newAlarm('alice', 'bob')));
});

// ── c2: reading and updating ──

it('only the recipient and the sender can read an alarm', async () => {
  await befriend('alice', 'bob');
  await seed([['friendAlarms/alice_0', storedAlarm('alice', 'bob')]]);
  await assertSucceeds(getDoc(alarmRef(userDb('bob'), 'alice')));
  await assertSucceeds(getDoc(alarmRef(userDb('alice'), 'alice')));
  await assertFails(getDoc(alarmRef(userDb('carol'), 'alice')));
  await assertFails(getDoc(alarmRef(userDb('bob', false), 'alice')));
  const col = collection(userDb('bob'), 'friendAlarms');
  const mine = await assertSucceeds(getDocs(query(col, where('to', '==', 'bob'))));
  assert.equal(mine.size, 1);
  await assertSucceeds(getDocs(query(collection(userDb('alice'), 'friendAlarms'), where('from', '==', 'alice'))));
  await assertFails(getDocs(query(collection(userDb('carol'), 'friendAlarms'), where('to', '==', 'bob'))));
  await assertFails(getDocs(collection(userDb('carol'), 'friendAlarms')));
});

it('the recipient can set the status but not change the content', async () => {
  await befriend('alice', 'bob');
  await seed([['friendAlarms/alice_0', storedAlarm('alice', 'bob')]]);
  const bob = alarmRef(userDb('bob'), 'alice');
  await assertSucceeds(updateDoc(bob, { status: 'delivered', statusAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(bob, { status: 'snoozed', statusAt: serverTimestamp() }));
  await assertFails(updateDoc(bob, { status: 'dismissed' })); // no statusAt
  await assertFails(updateDoc(bob, { status: 'dismissed', statusAt: serverTimestamp(), text: 'focus' }));
  await assertFails(updateDoc(bob, { text: 'focus' }));
  await assertFails(updateDoc(bob, { fireAt: Timestamp.fromMillis(Date.now() + 2 * HOUR) }));
  await assertFails(updateDoc(bob, { from: 'mallory' }));
  await assertFails(updateDoc(bob, { status: 'bogus', statusAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(bob, { status: 'dismissed', statusAt: serverTimestamp() }));
});

it('the sender cannot change the status', async () => {
  await befriend('alice', 'bob');
  await seed([['friendAlarms/alice_0', storedAlarm('alice', 'bob')]]);
  await assertFails(updateDoc(alarmRef(userDb('alice'), 'alice'), { status: 'dismissed', statusAt: serverTimestamp() }));
  await assertFails(updateDoc(alarmRef(userDb('carol'), 'alice'), { status: 'dismissed', statusAt: serverTimestamp() }));
});

it('a dismissed alarm cannot be reopened', async () => {
  await befriend('alice', 'bob');
  await seed([['friendAlarms/alice_0', storedAlarm('alice', 'bob', { status: 'dismissed', statusAt: Timestamp.now() })]]);
  const bob = alarmRef(userDb('bob'), 'alice');
  await assertFails(updateDoc(bob, { status: 'pending', statusAt: serverTimestamp() }));
  await assertFails(updateDoc(bob, { status: 'snoozed', statusAt: serverTimestamp() }));
  await assertFails(updateDoc(bob, { status: 'delivered', statusAt: serverTimestamp() }));
});

it('the reply 일어났어요 is accepted once', async () => {
  await befriend('alice', 'bob');
  await seed([['friendAlarms/alice_0', storedAlarm('alice', 'bob', { status: 'dismissed', statusAt: Timestamp.now() })]]);
  const bob = alarmRef(userDb('bob'), 'alice');
  await assertFails(updateDoc(bob, { reply: '좋은 아침', repliedAt: serverTimestamp() }));
  await assertFails(updateDoc(bob, { reply: '일어났어요' })); // no repliedAt
  await assertFails(updateDoc(alarmRef(userDb('alice'), 'alice'), { reply: '일어났어요', repliedAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(bob, { reply: '일어났어요', repliedAt: serverTimestamp() }));
  await assertFails(updateDoc(bob, { reply: '일어났어요', repliedAt: serverTimestamp() }));
});

it('the sender can delete a finished alarm but not a pending one, and the recipient cannot', async () => {
  await befriend('alice', 'bob');
  await seed([
    ['friendAlarms/alice_0', storedAlarm('alice', 'bob')],
    ['friendAlarms/alice_1', storedAlarm('alice', 'bob', { status: 'dismissed', statusAt: Timestamp.now() })],
    ['friendAlarms/alice_2', storedAlarm('alice', 'bob', { fireAt: Timestamp.fromMillis(Date.now() - 3 * DAY) })],
  ]);
  await assertFails(deleteDoc(alarmRef(userDb('bob'), 'alice', 0)));
  await assertFails(deleteDoc(alarmRef(userDb('bob'), 'alice', 1)));
  await assertFails(deleteDoc(alarmRef(userDb('carol'), 'alice', 1)));
  // Pending: the sender cannot delete and resend in a loop.
  await assertFails(deleteDoc(alarmRef(userDb('alice'), 'alice', 0)));
  await assertSucceeds(deleteDoc(alarmRef(userDb('alice'), 'alice', 1)));
  await assertSucceeds(deleteDoc(alarmRef(userDb('alice'), 'alice', 2)));
});
