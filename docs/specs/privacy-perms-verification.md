# privacy-perms: verification record

mission-2 node `privacy-perms`, branch `mission2/privacy-perms`, base `5e17ffb`. Scenarios: `privacy-perms.feature`.

## Decisions taken while building

- **Sign-in registration stays without friends.** Nothing is *synced* without a friend, but signing in still writes the friend-search entry (nickname, login id, friend code; focus fields keep the server's values, 0 for a new account). Without it nobody can add the user. The terms, README, site and SECURITY-NOTES say so.
- **Delete markers on every profile write, not once.** The rules validate the merged document, so a usage field that is left behind, or written again by an old app, would block every later write. This replaced the once-per-account cleanup of the first red test (separate commit).
- **Fails closed.** The friend count is read from the server; offline or an error means no upload.

## Red first

| Commit | Red |
|---|---|
| `88de228` | 12 of 14 JUnit tests fail; the three rules scenarios are rejected by the old rules |
| lock end / own row (`test: lock end time and my own friends row`) | 2 fail |
| `353d406` (review round 1) | 2 fail: ended lock still "focusing"; understated friend copy |

## Scenario → test

All 21 scenarios have a test with the same title. `FriendSyncPolicyTest` (12 scenarios in section A), `firestore-tests/test/privacy-perms-rules.test.cjs` (3, section B), `PrivacyPermsTest` (6 scenarios: permissions and copy). The verify-gates spec gate reads only js/ts/py test files, so it was skipped and a script matching scenario titles to `` fun `…` `` / `it('…')` found 21 of 21.

## Check

- `:app:testDebugUnitTest :app:compileDebugKotlin`: 359 tests, 0 failures.
- Firestore rules emulator, whole folder: 42 tests, 0 failures (project `demo-deepoff`).
- `:app:assembleRelease` succeeds; `aapt2 dump permissions` on the APK shows no `CAMERA` and no `REORDER_TASKS`.
- `site/e2e` `npm test` passes at 390px and 1280px.

## Manual mutants

- Kotlin, manifest, gradle, docs and site: 40 valid mutants, all killed. One survived the first run (the operator's upload sentence could lose "친구가 있을 때만" because every test compared surfaces with the constant); `PrivacyPermsTest` now pins the sentence. One further mutant did not compile and was replaced.
- `firestore.rules`: 8 mutants (each of the four usage fields allowed again, end time removed from the allow-list, both bounds, no check), all killed.
- Not mutated: `MainViewModel`, `FriendsScreens` and the Firestore calls in `LeaderboardRepository` (no JVM test loads them).

## Independent review

One fresh reviewer read only the diff and the spec (correctness at high effort, then simplification). It found no client write the new rules newly reject.

| # | Finding | Done |
|---|---|---|
| 1 | Copy said friends see only focus time | fixed, with a test (also found a second line in the add-friend sheet) |
| 2 | SECURITY-NOTES called the list complete, but favicon lookups send blocked domains out | disclosed (behaviour unchanged) |
| 3 | (pre-existing) the sync read `uiState`, which lags a lock start | fixed: reads the timer store. Not unit tested |
| 4 | Friends could see "집중 중" after the lock ended | fixed: `isStillFocusing`, with a test |
| 5 | Streak days and login id not in the app copy | fixed, with a test |
| 6 | A cached friend could trigger an upload offline | fixed: `Source.SERVER`. Not unit tested |
| S | Merge the legacy field lists, drop the outcome enum, rank once, share limits | not applied: small, and the names carry intent |
| S | `dailyFocusMinutes` is uploaded but no screen shows it | kept (it is focus time); a follow-up could stop uploading it |

## verify-gates (final run)

```
verify-gates · 기준 5e17ffbda22c · 바뀐 파일 22개 (소스 6 · 테스트 5 · 화면 1 · 의존성 0)
✓ PASS  테스트 조작         skip/only · 단언 삭제 · 기대값 바꿈 · exit(0) 없음
✓ PASS  단위 테스트         통과
- SKIP  바뀐 줄 커버리지      --unit 명령은 커버리지를 못 재요 — --tests 로 node --test 파일을 주면 재요
→ ACK   QA · e2e       Android Compose app, the emulator is run only by the mission checker; site/e2e passed separately
✓ PASS  비밀 키           더한 줄에 키 · 비밀번호 없음
→ ACK   접근성(axe)       Compose screens have no web URL for axe; only caption and paragraph text changed
! WARN  품질 지표          변경 12개 파일 · 744줄 — 600줄 · 20파일을 넘어요
결과: FIX 0 · FLAKY 0 · TODO 0 · WARN 1 · PASS 3 · ACK 2 → 끝 코드 0 (모두 통과)
```

The two ACK lines are shortened to their reasons.

- Spec gate: run with `--skip spec` (see above). Mutation: `--mutation off`, replaced by the manual mutants.

## Left to the emulator and the operator (not verified here)

- Friends screen, add-friend sheet and the onboarding terms on a device (longer captions, wrapping).
- Two signed-in accounts against a real project: no upload with no friends, upload right after a friend is accepted, lock status and end time on the friend's phone, offline lock start.
- An account with old usage fields: they disappear on the next app start.
- Rules deploy: not done. It must go out together with the APK (old rules reject `focusEndsAtEpochMs`; new rules reject old apps' writes).
- Pre-existing, unchanged: syncing runs only while the app process has its screen model; a lock that starts or ends with the app closed is not uploaded then (the end time now hides a stale "집중 중").
