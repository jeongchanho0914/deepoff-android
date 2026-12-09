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
  deleteField,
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
      // RULES_FILE lets a mutation check run the same tests against a deliberately weakened copy.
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


function publicProfile(uid, friendCode) {
  return { uid, nickname: uid, friendCode, updatedAt: Timestamp.now() };
}

// A consistent account: profile, public profile, friend code and (optionally) username mapping.
async function seedAccount(uid, friendCode, username) {
  await seed([
    [`users/${uid}`, profile(uid, friendCode, username)],
    [`publicProfiles/${uid}`, publicProfile(uid, friendCode)],
    [`friendCodes/${friendCode}`, { uid, nickname: uid, updatedAt: Timestamp.now() }],
    ...(username ? [[`usernames/${username}`, { uid, updatedAt: Timestamp.now() }]] : []),
  ]);
}

// What the client writes when it switches a profile to another friend code.
function switchFriendCodeBatch(db, uid, oldCode, newCode, { deleteOld }) {
  const batch = writeBatch(db);
  batch.set(doc(db, `users/${uid}`), { ...profile(uid, newCode), updatedAt: serverTimestamp() }, { merge: true });
  batch.set(doc(db, `publicProfiles/${uid}`), {
    uid, nickname: uid, friendCode: newCode, updatedAt: serverTimestamp(),
  }, { merge: true });
  batch.set(doc(db, `friendCodes/${newCode}`), { uid, nickname: uid, updatedAt: serverTimestamp() });
  if (deleteOld) batch.delete(doc(db, `friendCodes/${oldCode}`));
  return batch;
}

async function exists(pathName) {
  let found;
  await testEnv.withSecurityRulesDisabled(async (context) => {
    found = (await getDoc(doc(context.firestore(), pathName))).exists();
  });
  return found;
}

it('이메일 인증이 안 된 사용자는 Firestore에 쓸 수 없다', async () => {
  function registration(db, uid, code) {
    const batch = writeBatch(db);
    batch.set(doc(db, `users/${uid}`), { ...profile(uid, code), updatedAt: serverTimestamp() });
    batch.set(doc(db, `publicProfiles/${uid}`), {
      uid, nickname: uid, friendCode: code, updatedAt: serverTimestamp(),
    });
    batch.set(doc(db, `friendCodes/${code}`), { uid, nickname: uid, updatedAt: serverTimestamp() });
    return batch;
  }
  // The same registration is accepted once the email is verified...
  await assertSucceeds(registration(userDb('verified'), 'verified', 'JKLMNPQR').commit());
  // ...and refused while it is not.
  await assertFails(registration(userDb('unverified', false), 'unverified', 'ABCDEFGH').commit());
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
  await seedAccount('alice', 'ABCDEFGH', 'alice1');
  await seedAccount('target', 'JKLMNPQR', 'target1');
  const aliceDb = userDb('alice');
  function renameBatch(newName, { releaseOld }) {
    const batch = writeBatch(aliceDb);
    batch.set(doc(aliceDb, 'users/alice'), {
      ...profile('alice', 'ABCDEFGH', newName), updatedAt: serverTimestamp(),
    }, { merge: true });
    batch.set(doc(aliceDb, `usernames/${newName}`), { uid: 'alice', updatedAt: serverTimestamp() });
    if (releaseOld) batch.delete(doc(aliceDb, 'usernames/alice1'));
    return batch;
  }
  // A bare second mapping, or someone else's uid, is refused.
  await assertFails(setDoc(doc(aliceDb, 'usernames/alice2'), { uid: 'alice', updatedAt: serverTimestamp() }));
  await assertFails(setDoc(doc(aliceDb, 'usernames/claimed1'), { uid: 'target', updatedAt: serverTimestamp() }));
  // Switching names while keeping the old mapping would hold two IDs at once.
  await assertFails(renameBatch('alice2', { releaseOld: false }).commit());
  // Renaming is fine when the old mapping goes in the same batch.
  await assertSucceeds(renameBatch('alice2', { releaseOld: true }).commit());
  // Taking over another user's existing name is refused.
  await assertFails(setDoc(doc(aliceDb, 'usernames/target1'), { uid: 'alice', updatedAt: serverTimestamp() }));
});

it('다른 사용자와 겹치는 레거시 사용자 이름은 지우면 프로필 갱신이 허용된다', async () => {
  // Legacy profile: users.username is "john" but usernames/john belongs to someone else.
  await seedAccount('owner', 'JKLMNPQR', 'john');
  await seed([
    ['users/legacy', profile('legacy', 'ABCDEFGH', 'john')],
    ['publicProfiles/legacy', publicProfile('legacy', 'ABCDEFGH')],
    ['friendCodes/ABCDEFGH', { uid: 'legacy', nickname: 'legacy', updatedAt: Timestamp.now() }],
  ]);
  const db = userDb('legacy');
  const base = {
    nickname: 'legacy', todayFocusMinutes: 50, updatedAt: serverTimestamp(),
  };
  function ensureProfileBatch(extra) {
    const batch = writeBatch(db);
    batch.set(doc(db, 'users/legacy'), { ...base, ...extra }, { merge: true });
    batch.set(doc(db, 'publicProfiles/legacy'), publicProfile('legacy', 'ABCDEFGH'), { merge: true });
    batch.set(doc(db, 'friendCodes/ABCDEFGH'), { uid: 'legacy', nickname: 'legacy', updatedAt: serverTimestamp() }, { merge: true });
    return batch;
  }

  // Keeping the colliding name makes every write fail: this is what the client must avoid.
  await assertFails(ensureProfileBatch({}).commit());
  // It cannot take over the owner's mapping either.
  const claim = ensureProfileBatch({});
  claim.set(doc(db, 'usernames/john'), { uid: 'legacy', updatedAt: serverTimestamp() });
  await assertFails(claim.commit());

  // (a) ensureUserProfile-shaped batch with the username deleted is accepted...
  await assertSucceeds(ensureProfileBatch({ username: deleteField() }).commit());
  // ...and the owner keeps the name.
  assert.equal(await exists('usernames/john'), true);
  // (b) the following syncFocusStats-shaped write (plain merge, no username) is accepted too.
  const sync = writeBatch(db);
  sync.set(doc(db, 'users/legacy'), { ...base, todayFocusMinutes: 60 }, { merge: true });
  sync.set(doc(db, 'publicProfiles/legacy'), publicProfile('legacy', 'ABCDEFGH'), { merge: true });
  sync.set(doc(db, 'friendCodes/ABCDEFGH'), { uid: 'legacy', nickname: 'legacy', updatedAt: serverTimestamp() }, { merge: true });
  await assertSucceeds(sync.commit());
});

it('프로필을 지우고 다시 만들어도 이전 사용자 이름을 계속 가질 수 없다', async () => {
  await seedAccount('alice', 'ABCDEFGH', 'alice1');
  const db = userDb('alice');
  // Deleting only the profile would leave usernames/alice1 behind, so a re-registration could add a second ID.
  await assertFails(deleteDoc(doc(db, 'users/alice')));
  // Releasing the friend code but leaving the username mapping is refused on its own.
  const leaveName = writeBatch(db);
  leaveName.delete(doc(db, 'users/alice'));
  leaveName.delete(doc(db, 'publicProfiles/alice'));
  leaveName.delete(doc(db, 'friendCodes/ABCDEFGH'));
  await assertFails(leaveName.commit());
  // Deleting the profile together with its directory docs is allowed...
  const batch = writeBatch(db);
  batch.delete(doc(db, 'users/alice'));
  batch.delete(doc(db, 'publicProfiles/alice'));
  batch.delete(doc(db, 'friendCodes/ABCDEFGH'));
  batch.delete(doc(db, 'usernames/alice1'));
  await assertSucceeds(batch.commit());
  assert.equal(await exists('usernames/alice1'), false);
  // ...and the name is free for someone else.
  const bobDb = userDb('bob');
  const claim = writeBatch(bobDb);
  claim.set(doc(bobDb, 'users/bob'), { ...profile('bob', 'JKLMNPQR', 'alice1'), updatedAt: serverTimestamp() });
  claim.set(doc(bobDb, 'publicProfiles/bob'), { uid: 'bob', nickname: 'bob', friendCode: 'JKLMNPQR', updatedAt: serverTimestamp() });
  claim.set(doc(bobDb, 'friendCodes/JKLMNPQR'), { uid: 'bob', nickname: 'bob', updatedAt: serverTimestamp() });
  claim.set(doc(bobDb, 'usernames/alice1'), { uid: 'bob', updatedAt: serverTimestamp() });
  await assertSucceeds(claim.commit());
});

it('프로필을 지울 때 친구 코드 문서를 남겨 둘 수 없다', async () => {
  // No username here, so only the friend-code check can refuse the first delete.
  await seedAccount('alice', 'ABCDEFGH');
  const db = userDb('alice');
  const leaveCode = writeBatch(db);
  leaveCode.delete(doc(db, 'users/alice'));
  leaveCode.delete(doc(db, 'publicProfiles/alice'));
  await assertFails(leaveCode.commit());
  const releaseCode = writeBatch(db);
  releaseCode.delete(doc(db, 'users/alice'));
  releaseCode.delete(doc(db, 'publicProfiles/alice'));
  releaseCode.delete(doc(db, 'friendCodes/ABCDEFGH'));
  await assertSucceeds(releaseCode.commit());
});

it('친구 코드를 바꾸면 이전 코드 문서도 함께 지워야 한다', async () => {
  await seedAccount('alice', 'ABCDEFGH');
  const db = userDb('alice');
  // Switching codes while keeping the old code doc would let one user hoard codes.
  await assertFails(switchFriendCodeBatch(db, 'alice', 'ABCDEFGH', 'JKLMNPQR', { deleteOld: false }).commit());
  await assertSucceeds(switchFriendCodeBatch(db, 'alice', 'ABCDEFGH', 'JKLMNPQR', { deleteOld: true }).commit());
  assert.equal(await exists('friendCodes/ABCDEFGH'), false);
  assert.equal(await exists('friendCodes/JKLMNPQR'), true);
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
  await seedAccount('alice', 'ABCDEFGH');
  const db = userDb('alice');
  // A well-formed code is accepted first, so every refusal below is caused by the code itself.
  await assertSucceeds(switchFriendCodeBatch(db, 'alice', 'ABCDEFGH', 'ABCJ2345', { deleteOld: true }).commit());
  const badCodes = ['ABCI2345', 'ABCO2345', 'ABC0EFGH', 'ABC1EFGH', 'ABCD', 'ABCDEFGHJ', 'abcjk234'];
  let current = 'ABCJ2345';
  for (const code of badCodes) {
    await assertFails(switchFriendCodeBatch(db, 'alice', current, code, { deleteOld: true }).commit());
  }
  // The bare doc is refused as well, even for a user whose profile already holds that code.
  await assertFails(setDoc(doc(db, 'friendCodes/ABCI2345'), {
    uid: 'alice', nickname: 'alice', updatedAt: serverTimestamp(),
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
  // Both sides had sent a request; the real client deletes both when it accepts.
  await seed([
    ['users/bob/friendRequests/alice', { fromUid: 'alice', createdAt: Timestamp.now() }],
    ['users/alice/friendRequests/bob', { fromUid: 'bob', createdAt: Timestamp.now() }],
  ]);
  const db = userDb('bob');
  const batch = writeBatch(db);
  batch.set(doc(db, 'users/bob/friends/alice'), {
    friendUid: 'alice', nickname: 'alice', addedAt: serverTimestamp(),
  });
  batch.set(doc(db, 'users/alice/friends/bob'), {
    friendUid: 'bob', nickname: 'bob', addedAt: serverTimestamp(),
  });
  batch.delete(doc(db, 'users/bob/friendRequests/alice'));
  batch.delete(doc(db, 'users/alice/friendRequests/bob'));
  await assertSucceeds(batch.commit());
});

it('프로필 문서에는 앱 이름 필드를 쓸 수 없다', async () => {
  await seedAccount('alice', 'ABCDEFGH');
  const db = userDb('alice');
  // An ordinary update is accepted, so the refusals below are caused by the app-name fields only.
  await assertSucceeds(updateDoc(doc(db, 'users/alice'), { todayFocusMinutes: 45, updatedAt: serverTimestamp() }));
  await assertFails(updateDoc(doc(db, 'users/alice'), {
    todayFocusMinutes: 46, currentAppName: 'Chrome', updatedAt: serverTimestamp(),
  }));
  await assertFails(updateDoc(doc(db, 'users/alice'), {
    todayFocusMinutes: 46, topApps: ['Chrome:60'], updatedAt: serverTimestamp(),
  }));

  // A document that still carries the old fields can only be rewritten by deleting them.
  await seed([['users/alice', { ...profile('alice', 'ABCDEFGH'), currentAppName: 'Chrome', topApps: ['Chrome:60'] }]]);
  await assertFails(updateDoc(doc(db, 'users/alice'), { todayFocusMinutes: 47, updatedAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(doc(db, 'users/alice'), {
    todayFocusMinutes: 47, currentAppName: deleteField(), topApps: deleteField(), updatedAt: serverTimestamp(),
  }));
  const after = (await assertSucceeds(getDoc(doc(db, 'users/alice')))).data();
  assert.equal('currentAppName' in after, false);
  assert.equal('topApps' in after, false);
});
