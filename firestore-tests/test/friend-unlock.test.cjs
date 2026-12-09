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
} = require('firebase/firestore');

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: 'demo-deepoff',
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

const MIN = 60 * 1000;

function userDb(uid, emailVerified = true) {
  return testEnv.authenticatedContext(uid, {
    email: `${uid}@example.com`,
    email_verified: emailVerified,
  }).firestore();
}

async function seed(entries) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    for (const [pathName, data] of entries) {
      await setDoc(doc(db, pathName), data);
    }
  });
}

function friendPair(a, b) {
  return [
    [`users/${a}/friends/${b}`, { friendUid: b, addedAt: Timestamp.now() }],
    [`users/${b}/friends/${a}`, { friendUid: a, addedAt: Timestamp.now() }],
  ];
}

// alice is friends with bob and carol; mallory is nobody's friend.
async function seedFriends() {
  await seed([...friendPair('alice', 'bob'), ...friendPair('alice', 'carol')]);
}

// What the phone writes: server createdAt, and an expiresAt estimated on the phone clock (8.5 minutes ahead).
function newRequest(overrides = {}) {
  return {
    requesterUid: 'alice',
    lockSessionId: 'lock-1700000000000',
    recipients: ['bob', 'carol'],
    status: 'pending',
    createdAt: serverTimestamp(),
    expiresAt: Timestamp.fromMillis(Date.now() + 8.5 * MIN),
    ...overrides,
  };
}

// A stored request, as the server would hold it `ageMin` minutes after it was created.
function storedRequest({ ageMin = 1, status = 'pending', recipients = ['bob', 'carol'], extra = {} } = {}) {
  const created = Date.now() - ageMin * MIN;
  return {
    requesterUid: 'alice',
    lockSessionId: 'lock-1700000000000',
    recipients,
    status,
    createdAt: Timestamp.fromMillis(created),
    expiresAt: Timestamp.fromMillis(created + 10 * MIN),
    ...extra,
  };
}

function approval(uid, status = 'approved') {
  return { status, approvedBy: uid, approvedAt: serverTimestamp() };
}

it('친구에게 해제 요청을 보내면 받은 친구가 승인하고 요청자가 승인 결과를 읽는다', async () => {
  await seedFriends();
  await assertSucceeds(setDoc(doc(userDb('alice'), 'unlockRequests/r1'), newRequest({ reason: '급한 전화가 와야 해요' })));
  // The friend sees the pending request and approves it.
  const seen = await assertSucceeds(getDoc(doc(userDb('bob'), 'unlockRequests/r1')));
  assert.equal(seen.data().status, 'pending');
  await assertSucceeds(updateDoc(doc(userDb('bob'), 'unlockRequests/r1'), approval('bob')));
  // The requester reads the approval for the same lock session.
  const result = (await assertSucceeds(getDoc(doc(userDb('alice'), 'unlockRequests/r1')))).data();
  assert.equal(result.status, 'approved');
  assert.equal(result.approvedBy, 'bob');
  assert.equal(result.lockSessionId, 'lock-1700000000000');
  assert.ok(result.approvedAt.toMillis() < result.expiresAt.toMillis());
});

it('친구는 받은 대기 요청을 목록으로 조회할 수 있다', async () => {
  await seedFriends();
  await seed([['unlockRequests/r1', storedRequest()]]);
  const mine = query(collection(userDb('bob'), 'unlockRequests'), where('recipients', 'array-contains', 'bob'));
  const snapshot = await assertSucceeds(getDocs(mine));
  assert.equal(snapshot.size, 1);
});

it('요청자가 아닌 이름으로는 해제 요청을 만들 수 없다', async () => {
  await seedFriends();
  await seed(friendPair('mallory', 'bob'));
  await assertFails(setDoc(doc(userDb('mallory'), 'unlockRequests/r1'), newRequest()));
  await assertSucceeds(setDoc(doc(userDb('mallory'), 'unlockRequests/r2'), newRequest({
    requesterUid: 'mallory', recipients: ['bob'],
  })));
});

it('친구가 아닌 사용자에게는 해제 요청을 보낼 수 없다', async () => {
  await seedFriends();
  await assertFails(setDoc(doc(userDb('alice'), 'unlockRequests/r1'), newRequest({ recipients: ['mallory'] })));
  // One non-friend in the list is enough to refuse the whole request.
  await assertFails(setDoc(doc(userDb('alice'), 'unlockRequests/r2'), newRequest({ recipients: ['bob', 'mallory'] })));
  await assertFails(setDoc(doc(userDb('alice'), 'unlockRequests/r3'), newRequest({ recipients: [] })));
});

it('이메일 인증이 안 된 사용자는 해제 요청을 만들 수 없다', async () => {
  await seedFriends();
  await assertFails(setDoc(doc(userDb('alice', false), 'unlockRequests/r1'), newRequest()));
});

it('해제 요청에는 앱 이름이나 사용 기록을 넣을 수 없다', async () => {
  await seedFriends();
  await assertFails(setDoc(doc(userDb('alice'), 'unlockRequests/r1'), newRequest({ blockedApps: ['Instagram'] })));
  await assertFails(setDoc(doc(userDb('alice'), 'unlockRequests/r2'), newRequest({ todayUsageMinutes: 300 })));
  await assertFails(setDoc(doc(userDb('alice'), 'unlockRequests/r3'), newRequest({ reason: 'x'.repeat(61) })));
});

it('해제 요청의 생성 시각은 서버 시간이고 만료는 10분을 넘을 수 없다', async () => {
  await seedFriends();
  const db = userDb('alice');
  await assertFails(setDoc(doc(db, 'unlockRequests/r1'), newRequest({ createdAt: Timestamp.fromMillis(Date.now() - 30 * MIN) })));
  await assertFails(setDoc(doc(db, 'unlockRequests/r2'), newRequest({ expiresAt: Timestamp.fromMillis(Date.now() + 60 * MIN) })));
  await assertFails(setDoc(doc(db, 'unlockRequests/r3'), newRequest({ expiresAt: Timestamp.fromMillis(Date.now() + 1 * MIN) })));
  await assertFails(setDoc(doc(db, 'unlockRequests/r4'), newRequest({ status: 'approved' })));
  await assertSucceeds(setDoc(doc(db, 'unlockRequests/r5'), newRequest()));
});

it('받는 목록에 없는 사용자는 해제 요청을 승인할 수 없다', async () => {
  await seedFriends();
  await seed([...friendPair('alice', 'dave'), ['unlockRequests/r1', storedRequest()]]);
  // dave is alice's friend but was not asked; mallory is a stranger.
  await assertFails(updateDoc(doc(userDb('dave'), 'unlockRequests/r1'), approval('dave')));
  await assertFails(updateDoc(doc(userDb('mallory'), 'unlockRequests/r1'), approval('mallory')));
  // The requester cannot approve their own request either.
  await assertFails(updateDoc(doc(userDb('alice'), 'unlockRequests/r1'), approval('alice')));
});

it('만료된 해제 요청은 승인할 수 없다', async () => {
  await seedFriends();
  await seed([['unlockRequests/r1', storedRequest({ ageMin: 11 })]]);
  await assertFails(updateDoc(doc(userDb('bob'), 'unlockRequests/r1'), approval('bob')));
});

it('만료 시각이 10분보다 길게 적혀 있어도 생성 10분 뒤에는 승인할 수 없다', async () => {
  await seedFriends();
  const created = Date.now() - 12 * MIN;
  await seed([['unlockRequests/r1', storedRequest({
    ageMin: 12, extra: { expiresAt: Timestamp.fromMillis(created + 60 * MIN) },
  })]]);
  await assertFails(updateDoc(doc(userDb('bob'), 'unlockRequests/r1'), approval('bob')));
});

it('이미 승인되거나 거절된 해제 요청은 다시 바꿀 수 없다', async () => {
  await seedFriends();
  await seed([
    ['unlockRequests/approved', storedRequest({ status: 'approved', extra: { approvedBy: 'bob', approvedAt: Timestamp.now() } })],
    ['unlockRequests/denied', storedRequest({ status: 'denied', extra: { approvedBy: 'bob', approvedAt: Timestamp.now() } })],
  ]);
  // carol cannot take over an approval, and nobody can flip a decision.
  await assertFails(updateDoc(doc(userDb('carol'), 'unlockRequests/approved'), approval('carol')));
  await assertFails(updateDoc(doc(userDb('bob'), 'unlockRequests/approved'), approval('bob', 'denied')));
  await assertFails(updateDoc(doc(userDb('bob'), 'unlockRequests/denied'), approval('bob')));
});

it('승인에서는 상태와 승인자와 승인 시각만 바꿀 수 있다', async () => {
  await seedFriends();
  await seed([['unlockRequests/r1', storedRequest()]]);
  const db = userDb('bob');
  await assertFails(updateDoc(doc(db, 'unlockRequests/r1'), { ...approval('bob'), lockSessionId: 'lock-other' }));
  await assertFails(updateDoc(doc(db, 'unlockRequests/r1'), { ...approval('bob'), recipients: ['bob', 'dave'] }));
  await assertFails(updateDoc(doc(db, 'unlockRequests/r1'), { ...approval('bob'), expiresAt: Timestamp.fromMillis(Date.now() + 60 * MIN) }));
  await assertFails(updateDoc(doc(db, 'unlockRequests/r1'), { ...approval('bob'), approvedBy: 'carol' }));
  await assertFails(updateDoc(doc(db, 'unlockRequests/r1'), { ...approval('bob'), approvedAt: Timestamp.fromMillis(Date.now() - 5 * MIN) }));
  await assertFails(updateDoc(doc(db, 'unlockRequests/r1'), { status: 'expired' }));
  await assertSucceeds(updateDoc(doc(db, 'unlockRequests/r1'), approval('bob')));
});

it('친구 관계가 끊긴 뒤에는 해제 요청을 승인할 수 없다', async () => {
  await seed([...friendPair('alice', 'carol'), ['unlockRequests/r1', storedRequest()]]);
  // bob is in the recipients but is no longer alice's friend.
  await assertFails(updateDoc(doc(userDb('bob'), 'unlockRequests/r1'), approval('bob')));
});

it('관련 없는 사용자는 해제 요청을 읽거나 조회할 수 없다', async () => {
  await seedFriends();
  await seed([['unlockRequests/r1', storedRequest()]]);
  await assertFails(getDoc(doc(userDb('mallory'), 'unlockRequests/r1')));
  await assertFails(getDoc(doc(testEnv.unauthenticatedContext().firestore(), 'unlockRequests/r1')));
  await assertFails(getDocs(collection(userDb('mallory'), 'unlockRequests')));
  await assertFails(getDocs(query(collection(userDb('mallory'), 'unlockRequests'), where('recipients', 'array-contains', 'bob'))));
  await assertSucceeds(getDoc(doc(userDb('alice'), 'unlockRequests/r1')));
});

it('요청자는 기한이 지난 뒤에만 요청을 만료로 표시하고 삭제할 수 있다', async () => {
  await seedFriends();
  await seed([
    ['unlockRequests/fresh', storedRequest({ ageMin: 1 })],
    ['unlockRequests/old', storedRequest({ ageMin: 11 })],
  ]);
  const db = userDb('alice');
  await assertFails(updateDoc(doc(db, 'unlockRequests/fresh'), { status: 'expired' }));
  await assertSucceeds(updateDoc(doc(db, 'unlockRequests/old'), { status: 'expired' }));
  // Only the requester can delete; a friend cannot.
  await assertFails(deleteDoc(doc(userDb('bob'), 'unlockRequests/old')));
  await assertSucceeds(deleteDoc(doc(db, 'unlockRequests/old')));
});
