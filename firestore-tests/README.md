# Firestore rules tests

From the repository root, run:

```sh
npx firebase-tools@latest emulators:exec --only firestore --project demo-deepoff "npm test --prefix firestore-tests"
```

Each scenario in `docs/specs/security.feature` has one test with the same title in `test/firestore-rules.test.cjs`.
