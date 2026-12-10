# Firestore rules tests

From the repository root, run:

```sh
npx firebase-tools@latest emulators:exec --only firestore --project demo-deepoff "npm test --prefix firestore-tests"
```

Each scenario in `docs/specs/security.feature` has one test with the same title in `test/firestore-rules.test.cjs`; `docs/specs/profile-alarm.feature` maps to `test/profile-alarm-rules.test.cjs` (a separate emulator project id, so the two files can run in parallel); section B of `docs/specs/privacy-perms.feature` maps to `test/privacy-perms-rules.test.cjs`.

테스트가 규칙을 정말 지키는지 확인하려면 규칙을 일부러 약하게 만든 복사본으로 같은 테스트를 돌립니다. 해당 시나리오가 실패해야 합니다.

```sh
RULES_FILE=/path/to/weakened.rules npx firebase-tools@latest emulators:exec --only firestore --project demo-deepoff "npm test --prefix firestore-tests"
```
