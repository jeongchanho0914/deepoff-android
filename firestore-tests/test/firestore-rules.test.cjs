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
  deleteDoc,
  doc,
  getDoc,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  writeBatch,
} = require('firebase/firestore');

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: 'demo-deepoff',
    firestore: {
      rules: fs.readFileSync(path.join(__dirname, '../../firestore.rules'), 'utf8'),
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv.cleanup();
});

function userDb(uid, emailVerified = true) {
  return testEnv.authenticatedContext(uid, {
    email: `${uid}@example.com`,
    email_verified: emailVerified,
  }).firestore();
}

function profile(uid, friendCode = 'ABCDEFGH', username) {
  return {
    uid,
    nickname: uid,
    friendCode,
    todayDate: '2026-12-09',
    todayFocusMinutes: 30,
    todayUsageMinutes: 90,
    weekKey: '2026-W50',
    weekFocusMinutes: 180,
    streakDays: 2,
    isFocusingNow: false,
    focusStartEpochMs: 0,
    platform: 'android',
    updatedAt: Timestamp.now(),
    ...(username ? { username } : {}),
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

it('이메일 인증이 안 된 사용자는 Firestore에 쓸 수 없다', async () => {
  const db = userDb('unverified', false);
  const batch = writeBatch(db);
  batch.set(doc(db, 'users/unverified'), profile('unverified'));
  batch.set(doc(db, 'publicProfiles/unverified'), {
    uid: 'unverified', nickname: 'unverified', friendCode: 'ABCDEFGH', updatedAt: serverTimestamp(),
  });
  batch.set(doc(db, 'friendCodes/ABCDEFGH'), {
    uid: 'unverified', nickname: 'unverified', updatedAt: serverTimestamp(),
  });
  await assertFails(batch.commit());
});

it('친구가 아닌 사용자는 다른 사람의 프로필을 읽을 수 없다', async () => {
  await seed([['users/alice', profile('alice')]]);
  await assertFails(getDoc(doc(userDb('bob'), 'users/alice')));
});

it('친구는 사용 기록이 포함된 프로필을 읽을 수 있다', async () => {
  await seed([
    ['users/alice', profile('alice')],
    ['users/alice/friends/bob', { friendUid: 'bob', addedAt: Timestamp.now() }],
  ]);
  const snapshot = await assertSucceeds(getDoc(doc(userDb('bob'), 'users/alice')));
  assert.equal(snapshot.data().todayUsageMinutes, 90);
});

it('사용자는 자기 프로필을 읽을 수 있다', async () => {
  await seed([['users/alice', profile('alice')]]);
  const snapshot = await assertSucceeds(getDoc(doc(userDb('alice'), 'users/alice')));
  assert.equal(snapshot.data().uid, 'alice');
});

it('친구 찾기용 공개 프로필에는 사용 기록이 없다', async () => {
  await seed([['publicProfiles/alice', {
    uid: 'alice',
    nickname: '민지',
    friendCode: 'ABCDEFGH',
    photoBase64: 'cGhvdG8=',
    updatedAt: Timestamp.now(),
  }]]);
  const snapshot = await assertSucceeds(getDoc(doc(userDb('bob'), 'publicProfiles/alice')));
  const data = snapshot.data();
  assert.deepEqual(Object.keys(data).sort(), ['friendCode', 'nickname', 'photoBase64', 'uid', 'updatedAt']);
  assert.equal('dailyUsageMinutes' in data, false);
  assert.equal('todayUsageMinutes' in data, false);

  await seed([['users/alice', profile('alice')]]);
  await assertFails(setDoc(doc(userDb('alice'), 'publicProfiles/alice'), {
    uid: 'alice', nickname: '민지', friendCode: 'ABCDEFGH', updatedAt: serverTimestamp(),
    dailyUsageMinutes: [60],
  }, { merge: true }));
});

it('사용자 이름 조회 결과에는 이메일이 없다', async () => {
  await seed([['usernames/alice1', { uid: 'alice', updatedAt: Timestamp.now() }]]);
  const snapshot = await assertSucceeds(getDoc(doc(testEnv.unauthenticatedContext().firestore(), 'usernames/alice1')));
  assert.deepEqual(Object.keys(snapshot.data()).sort(), ['uid', 'updatedAt']);
  assert.equal('email' in snapshot.data(), false);

  await seed([['usernames/legacy1', { uid: 'alice', email: 'alice@example.com', updatedAt: Timestamp.now() }]]);
  await assertFails(getDoc(doc(testEnv.unauthenticatedContext().firestore(), 'usernames/legacy1')));
});

it('사용자는 두 번째 사용자 이름이나 타인의 이름을 등록할 수 없다', async () => {
  await seed([
    ['users/alice', profile('alice', 'ABCDEFGH', 'alice1')],
    ['publicProfiles/alice', { uid: 'alice', nickname: 'alice', friendCode: 'ABCDEFGH', updatedAt: Timestamp.now() }],
    ['friendCodes/ABCDEFGH', { uid: 'alice', nickname: 'alice', updatedAt: Timestamp.now() }],
    ['usernames/alice1', { uid: 'alice', updatedAt: Timestamp.now() }],
    ['users/target', profile('target', 'JKLMNPQR', 'target1')],
    ['publicProfiles/target', { uid: 'target', nickname: 'target', friendCode: 'JKLMNPQR', updatedAt: Timestamp.now() }],
    ['friendCodes/JKLMNPQR', { uid: 'target', nickname: 'target', updatedAt: Timestamp.now() }],
    ['usernames/target1', { uid: 'target', updatedAt: Timestamp.now() }],
  ]);
  const aliceDb = userDb('alice');
  await assertFails(setDoc(doc(aliceDb, 'usernames/alice2'), {
    uid: 'alice', updatedAt: serverTimestamp(),
  }));
  await assertFails(setDoc(doc(aliceDb, 'usernames/claimed1'), {
    uid: 'target', updatedAt: serverTimestamp(),
  }));
});

it('인증된 사용자는 자기 프로필과 사용자 이름을 한 배치로 등록할 수 있다', async () => {
  const db = userDb('new-user');
  const batch = writeBatch(db);
  batch.set(doc(db, 'users/new-user'), {
    ...profile('new-user', 'ABCDEFGH', 'newuser'),
    updatedAt: serverTimestamp(),
  });
  batch.set(doc(db, 'publicProfiles/new-user'), {
    uid: 'new-user', nickname: 'new-user', friendCode: 'ABCDEFGH', updatedAt: serverTimestamp(),
  });
  batch.set(doc(db, 'friendCodes/ABCDEFGH'), {
    uid: 'new-user', nickname: 'new-user', updatedAt: serverTimestamp(),
  });
  batch.set(doc(db, 'usernames/newuser'), {
    uid: 'new-user', updatedAt: serverTimestamp(),
  });
  await assertSucceeds(batch.commit());
});

it('짧거나 모호한 친구 코드는 등록할 수 없다', async () => {
  await seed([
    ['users/target', profile('target', 'TARGET88')],
    ['publicProfiles/target', { uid: 'target', nickname: 'target', friendCode: 'TARGET88', updatedAt: Timestamp.now() }],
    ['friendCodes/TARGET88', { uid: 'target', nickname: 'target', updatedAt: Timestamp.now() }],
  ]);
  const attackerDb = userDb('attacker');
  await assertFails(setDoc(doc(attackerDb, 'friendCodes/TARGET88'), {
    uid: 'attacker', nickname: 'attacker', updatedAt: serverTimestamp(),
  }));
  await assertFails(setDoc(doc(attackerDb, 'friendCodes/ABCI2345'), {
    uid: 'attacker', nickname: 'attacker', updatedAt: serverTimestamp(),
  }));
  await assertFails(setDoc(doc(attackerDb, 'friendCodes/ABCD'), {
    uid: 'attacker', nickname: 'attacker', updatedAt: serverTimestamp(),
  }));
});

it('친구 요청 생성 시간을 위조할 수 없다', async () => {
  const db = userDb('alice');
  await assertFails(setDoc(doc(db, 'users/bob/friendRequests/alice'), {
    fromUid: 'alice',
    createdAt: Timestamp.fromMillis(Date.now() - 60_000),
  }));
  await assertSucceeds(setDoc(doc(db, 'users/bob/friendRequests/alice'), {
    fromUid: 'alice',
    createdAt: serverTimestamp(),
  }));
});

it('기존 친구 요청 수락 배치는 계속 허용된다', async () => {
  await seed([[
    'users/bob/friendRequests/alice',
    { fromUid: 'alice', createdAt: Timestamp.now() },
  ]]);
  const db = userDb('bob');
  const batch = writeBatch(db);
  batch.set(doc(db, 'users/bob/friends/alice'), {
    friendUid: 'alice', nickname: 'alice', addedAt: serverTimestamp(),
  });
  batch.set(doc(db, 'users/alice/friends/bob'), {
    friendUid: 'bob', nickname: 'bob', addedAt: serverTimestamp(),
  });
  batch.delete(doc(db, 'users/bob/friendRequests/alice'));
  await assertSucceeds(batch.commit());
});

it('프로필 문서에는 앱 이름 필드를 쓸 수 없다', async () => {
  await seed([['users/alice', profile('alice')]]);
  const db = userDb('alice');
  await assertFails(updateDoc(doc(db, 'users/alice'), {
    currentAppName: 'Chrome', updatedAt: serverTimestamp(),
  }));
  await assertFails(updateDoc(doc(db, 'users/alice'), {
    topApps: ['Chrome:60'], updatedAt: serverTimestamp(),
  }));
});
