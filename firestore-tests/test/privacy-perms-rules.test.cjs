// docs/specs/privacy-perms.feature section B: phone usage totals never reach users/{uid}; focus fields do.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { after, before, beforeEach, it } = require('node:test');
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { deleteField, doc, getDoc, serverTimestamp, setDoc, Timestamp, writeBatch } = require('firebase/firestore');

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: 'demo-deepoff-privacy', // own project: node --test runs files in parallel and clearFirestore is per project
    firestore: {
      rules: fs.readFileSync(process.env.RULES_FILE || path.join(__dirname, '../../firestore.rules'), 'utf8'),
    },
  });
});
beforeEach(async () => { await testEnv.clearFirestore(); });
after(async () => { await testEnv.cleanup(); });

const CODE = 'ABCDEFGH';

function aliceDb() {
  return testEnv.authenticatedContext('alice', { email: 'alice@example.com', email_verified: true }).firestore();
}

// The fields a current client writes while it syncs: identity, focus totals, lock status.
function focusFields() {
  return {
    uid: 'alice',
    nickname: 'alice',
    friendCode: CODE,
    todayDate: '2026-12-10',
    todayFocusMinutes: 30,
    weekKey: '2026-W50',
    weekFocusMinutes: 180,
    streakDays: 2,
    isFocusingNow: true,
    focusStartEpochMs: 1_765_000_000_000,
    focusEndsAtEpochMs: 1_765_003_600_000,
    dailyFocusMinutes: [10, 20, 30, 40, 50, 60, 30], // the app sends seven days
    platform: 'android',
    updatedAt: serverTimestamp(),
  };
}

async function seedAccount(extra = {}) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, 'users/alice'), { ...focusFields(), updatedAt: Timestamp.now(), ...extra });
    await setDoc(doc(db, 'publicProfiles/alice'), { uid: 'alice', nickname: 'alice', friendCode: CODE, updatedAt: Timestamp.now() });
    await setDoc(doc(db, `friendCodes/${CODE}`), { uid: 'alice', nickname: 'alice', updatedAt: Timestamp.now() });
  });
}

// What syncFocusStats writes: the profile plus its directory docs in one batch (the rules compare them).
function syncBatch(db, fields) {
  const batch = writeBatch(db);
  batch.set(doc(db, 'users/alice'), fields, { merge: true });
  batch.set(doc(db, 'publicProfiles/alice'), { uid: 'alice', nickname: 'alice', friendCode: CODE, updatedAt: serverTimestamp() }, { merge: true });
  batch.set(doc(db, `friendCodes/${CODE}`), { uid: 'alice', nickname: 'alice', updatedAt: serverTimestamp() }, { merge: true });
  return batch;
}

it('규칙은 휴대폰 사용 시간 필드가 든 프로필 쓰기를 거부한다', async () => {
  await seedAccount();
  const rejected = {
    todayUsageMinutes: 90,
    dailyUsageMinutes: [60, 90],
    activityStatus: 'SNS',
    isFocusing: true,
  };
  for (const [field, value] of Object.entries(rejected)) {
    await assertFails(syncBatch(aliceDb(), { ...focusFields(), [field]: value }).commit());
  }
  // The same write without the extra field is fine, so each rejection above is about that field alone.
  await assertSucceeds(syncBatch(aliceDb(), focusFields()).commit());
});

it('규칙은 집중 시간과 잠금 상태 필드만 있는 프로필 쓰기를 받는다', async () => {
  await seedAccount();
  await assertSucceeds(syncBatch(aliceDb(), focusFields()).commit());
  const data = (await assertSucceeds(getDoc(doc(aliceDb(), 'users/alice')))).data();
  assert.equal(data.todayFocusMinutes, 30);
  assert.equal(data.isFocusingNow, true);
  assert.equal(data.focusEndsAtEpochMs, 1_765_003_600_000);
  // The end time is bounded like the start time.
  await assertFails(syncBatch(aliceDb(), { ...focusFields(), focusEndsAtEpochMs: -1 }).commit());
  await assertFails(syncBatch(aliceDb(), { ...focusFields(), focusEndsAtEpochMs: 4_102_444_800_001 }).commit());
});

it('규칙은 예전 사용 시간 필드를 지우는 정리 쓰기를 받는다', async () => {
  await seedAccount({
    todayUsageMinutes: 90,
    dailyUsageMinutes: [60, 90],
    activityStatus: 'SNS',
    isFocusing: true,
  });
  // The rules look at the merged document, so a write that leaves the old fields in place is refused.
  await assertFails(syncBatch(aliceDb(), focusFields()).commit());
  const cleanup = {
    ...focusFields(),
    todayUsageMinutes: deleteField(),
    dailyUsageMinutes: deleteField(),
    activityStatus: deleteField(),
    isFocusing: deleteField(),
  };
  await assertSucceeds(syncBatch(aliceDb(), cleanup).commit());
  const data = (await assertSucceeds(getDoc(doc(aliceDb(), 'users/alice')))).data();
  for (const field of ['todayUsageMinutes', 'dailyUsageMinutes', 'activityStatus', 'isFocusing']) {
    assert.equal(field in data, false, `${field} should be gone`);
  }
  assert.equal(data.todayFocusMinutes, 30);
});
