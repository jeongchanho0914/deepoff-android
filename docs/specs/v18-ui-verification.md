# v18-ui: verification record

mission-2 node `v18-ui` (v18 디자인 반영), branch `mission2/v18-ui`, base `0c91272`. Scenarios: `v18-ui.feature` (23).
Mockup: `design/v18` (CHANGES.md incl. Round 2). Pipeline: /superclaude-code, every step.

## User-visible behaviour changes (all asked for by the v18 brief)

- Home: pills and stack are 까망이 · 사용 · 기록 · 잠그기 and the character face is in front; its button is "<name> 꾸미러 가기" (same quiet style at every mood) and opens the profile/character screen; the header's profile button is gone (지금/이번 주 centred, bell on the right); the 예약 잠금 list and 모두 보기 are gone.
- Home: one card height for all four faces (the tallest; it depends only on the lock card shape). Shorter faces push their parts down (까망이 face centred with the button at the bottom, 사용 app list and 기록 grid at the bottom). A face taller than the card (very large font) scrolls inside the card.
- Settings: 사용 목표 and 잠금 중에도 열 앱 rows removed (reachable from the home 사용 card's 목표 pill and the 차단 tab). Every 필요한 권한 row is a switch showing the real state, plus a new Shizuku row; a tap opens the phone screen; helper line "켜거나 끄면 휴대폰 설정 화면이 열려요".
- Emergency unlock: 3 minutes on a new install; chips 3분 · 10분 · 30분 · 직접; custom 3분–3시간 (wheel chips 5 · 15 · 20 · 60 as in the mockup); saved values are kept.
- Theme: with nothing saved, light + 딥 퍼플; saved choices are kept.

## Decisions taken while building (for the operator)

1. **필요한 권한 has 7 switches, not the mockup's 5.** The app already listed 다른 앱 위에 표시 and 사용 기록 접근 (the lock screen and the 사용 card need them); the brief said "nothing else", so they stay, and Shizuku (in the mockup, missing in the app) is added. All 5 rows the brief names are there.
2. **Emergency default for updated installs (review finding 2).** The brief says "3분 for new installs". An install updated from an older version that never saved a wait was waiting the old default of 30 minutes; shortening that silently would weaken an existing user's lock. A DataStore migration runs once per install: updated (first install time ≠ last update time) and nothing saved → 30 is saved; new installs read 3; saved values are untouched. Verified on the emulator: a fresh install shows 3분.
3. **Theme for existing users who never chose one** follows the brief literally ("when nothing is saved"): they now open light + 딥 퍼플 instead of vermillion + system. Anyone who touched 설정 › 화면 has both keys saved and keeps them.
4. **Card height** is the existing per-face table (452 / 556 / 452 for the lock shapes, 사용 268 + 40 per app up to 3, 기록 390, 까망이 440) with the stage = the tallest. Measuring every face at run time (as the web mockup does) would mean reworking the shared CardStack; not done (simplify altitude finding, skipped).

## Red first

| Commit | Red |
|---|---|
| `2a7ba32`, `faba680` | expectations the approved design changed (home order, 3-minute default, theme default), explained in the messages; no assertion removed |
| `503f9fe` | 377 tests, 26 failed: all 21 scenarios + the 5 changed expectations (new functions were `TODO()` skeletons, so each failed on its own) |
| `347329f` | wait-mechanics tests leaned on the old 30-minute policy default and the clamp test on the old 5-minute minimum; they now pass 30 explicitly / check 3 (explained in the message) |
| `3ef55d7` (review round 1) | 379 tests, 2 failed: inner scroll swap, updated install keeps 30 minutes |

## Scenario → test (23 of 23, same titles)

| Scenario | Test class |
|---|---|
| home faces are ordered character, use, record, lock and open on the character | HomeCardsTest |
| the first pill is named after the chosen character | HomeCardsTest |
| a requested front card rotates the stack without reordering it | HomeCardsTest |
| the character card button is a customize button named after the character | HomeCardsTest |
| the card stage is as tall as the tallest face for every lock card shape | HomeCardsTest |
| the card stage height ignores the front face, the lock time and the lock type | HomeCardsTest |
| scrolling inside an overflowing card never swaps it | StackMathTest |
| home has no profile button, no reservation list and a centred view switch | HomeCardsTest |
| settings no longer lists the usage goal and the apps open during a lock | SettingsV18Test |
| each permission switch is on exactly when the permission is granted | PermissionSwitchesTest |
| the Shizuku switch is on only when Shizuku is running and allowed | PermissionSwitchesTest |
| tapping a permission switch opens its phone settings screen | PermissionSwitchesTest |
| a granted battery exception opens the list where it can be turned off | PermissionSwitchesTest |
| permission switches carry the settings helper line | PermissionSwitchesTest |
| a new install waits three minutes for emergency unlock | SettingsV18Test |
| a saved emergency wait is kept after the update | SettingsV18Test |
| an install updated from an older version keeps the 30-minute wait it had | SettingsV18Test |
| the emergency wait chips are 3, 10, 30 minutes and custom | SettingsV18Test |
| a custom emergency wait stays between three minutes and three hours | SettingsV18Test |
| every emergency wait copy follows the setting | SettingsV18Test |
| a fresh install opens in light mode with the deep purple theme | ThemeDefaultsTest |
| a saved theme and mode are kept | ThemeDefaultsTest |
| the old dark switch still decides the mode when no mode was saved | ThemeDefaultsTest |

## verify-gates

Run with `--spec` (the spec gate reads only js/ts/py tests, so it links 0 of the Kotlin tests — output as printed):

```
verify-gates · 기준 0c91272c510c · 바뀐 파일 27개 (소스 17 · 테스트 9 · 화면 2 · 의존성 0)
✓ PASS  테스트 조작         skip/only · 단언 삭제 · 기대값 바꿈 · exit(0) 없음
✓ PASS  단위 테스트         통과
- SKIP  바뀐 줄 커버리지      --unit 명령은 커버리지를 못 재요 — --tests 로 node --test 파일을 주면 재요
✗ FIX   Gherkin 시나리오   시나리오 23개 · 테스트 연결 0개
        ✗ home faces are ordered character, use, record, lock and open on the character → 같은 이름의 테스트가 없어요
        ✗ the first pill is named after the chosen character → 같은 이름의 테스트가 없어요
        ✗ a requested front card rotates the stack without reordering it → 같은 이름의 테스트가 없어요
        ✗ the character card button is a customize button named after the character → 같은 이름의 테스트가 없어요
        ✗ the card stage is as tall as the tallest face for every lock card shape → 같은 이름의 테스트가 없어요
        ✗ the card stage height ignores the front face, the lock time and the lock type → 같은 이름의 테스트가 없어요
        ✗ scrolling inside an overflowing card never swaps it → 같은 이름의 테스트가 없어요
        ✗ home has no profile button, no reservation list and a centred view switch → 같은 이름의 테스트가 없어요
        ✗ settings no longer lists the usage goal and the apps open during a lock → 같은 이름의 테스트가 없어요
        ✗ each permission switch is on exactly when the permission is granted → 같은 이름의 테스트가 없어요
        ✗ the Shizuku switch is on only when Shizuku is running and allowed → 같은 이름의 테스트가 없어요
        ✗ tapping a permission switch opens its phone settings screen → 같은 이름의 테스트가 없어요
        ✗ a granted battery exception opens the list where it can be turned off → 같은 이름의 테스트가 없어요
        ✗ permission switches carry the settings helper line → 같은 이름의 테스트가 없어요
        ✗ a new install waits three minutes for emergency unlock → 같은 이름의 테스트가 없어요
        ✗ a saved emergency wait is kept after the update → 같은 이름의 테스트가 없어요
        ✗ an install updated from an older version keeps the 30-minute wait it had → 같은 이름의 테스트가 없어요
        ✗ the emergency wait chips are 3, 10, 30 minutes and custom → 같은 이름의 테스트가 없어요
        ✗ a custom emergency wait stays between three minutes and three hours → 같은 이름의 테스트가 없어요
        ✗ every emergency wait copy follows the setting → 같은 이름의 테스트가 없어요
        ✗ a fresh install opens in light mode with the deep purple theme → 같은 이름의 테스트가 없어요
        ✗ a saved theme and mode are kept → 같은 이름의 테스트가 없어요
        ✗ the old dark switch still decides the mode when no mode was saved → 같은 이름의 테스트가 없어요
→ ACK   QA · e2e       화면 파일 2개가 바뀌었어요 — 실제 앱 e2e(컴퓨터 · 폰)를 --e2e 로 돌리고 화면을 찍어 봐요 — 넘긴 이유: Android Compose app: checked by hand on my own read-only emulator (port 5596): pill-row y on 4 faces x 3 shapes x 360/411dp x font 1.0/1.3, lock time/type, 이번 주→지금, permission tap + resume, screenshots vs mockup
✓ PASS  비밀 키           더한 줄에 키 · 비밀번호 없음
→ ACK   접근성(axe)       화면 파일 2개가 바뀌었어요 — 바뀐 화면 주소를 --a11y-url 로 주거나, 로그인이 필요하면 e2e 안에서 ~/.claude/scripts/a11y-axe.mjs 의 axeCheck(page) 를 불러요 — 넘긴 이유: Compose screens have no web URL for axe; switch rows use toggleable(role = Switch) (uiautomator shows checkable/checked = real state); TalkBack itself not run
! WARN  품질 지표          변경 18개 파일 · 635줄 — 600줄 · 20파일을 넘어요. 나눌 수 있으면 나눠요

결과: FIX 1 · FLAKY 0 · TODO 0 · WARN 1 · PASS 3 · ACK 2 → 끝 코드 1 (FIX · FLAKY · TODO 를 처리해야 끝나요)
```

Final run (same command without `--spec`, spec ACKed with the table above):

```
verify-gates · 기준 0c91272c510c · 바뀐 파일 27개 (소스 17 · 테스트 9 · 화면 2 · 의존성 0)
✓ PASS  테스트 조작         skip/only · 단언 삭제 · 기대값 바꿈 · exit(0) 없음
✓ PASS  단위 테스트         통과
- SKIP  바뀐 줄 커버리지      --unit 명령은 커버리지를 못 재요 — --tests 로 node --test 파일을 주면 재요
→ ACK   Gherkin 시나리오   시나리오(Given/When/Then)를 써서 --spec 으로 주세요 — 시나리오마다 같은 이름의 테스트가 있어야 해요 (작은 수정은 --ack spec=이유) — 넘긴 이유: with --spec the gate reads only js/ts/py tests and reports 23 scenarios, 0 linked (its output is pasted in the record); a title-matching script over the Kotlin tests finds 23 of 23 (scenario → test table in docs/specs/v18-ui-verification.md)
→ ACK   QA · e2e       화면 파일 2개가 바뀌었어요 — 실제 앱 e2e(컴퓨터 · 폰)를 --e2e 로 돌리고 화면을 찍어 봐요 — 넘긴 이유: Android Compose app: checked by hand on my own read-only emulator (port 5596): pill-row y on 4 faces x 3 shapes x 360/411dp x font 1.0/1.3, lock time/type, 이번 주→지금, permission tap + resume, screenshots vs mockup
✓ PASS  비밀 키           더한 줄에 키 · 비밀번호 없음
→ ACK   접근성(axe)       화면 파일 2개가 바뀌었어요 — 바뀐 화면 주소를 --a11y-url 로 주거나, 로그인이 필요하면 e2e 안에서 ~/.claude/scripts/a11y-axe.mjs 의 axeCheck(page) 를 불러요 — 넘긴 이유: Compose screens have no web URL for axe; switch rows use toggleable(role = Switch) (uiautomator shows checkable/checked = real state); TalkBack itself not run
! WARN  품질 지표          변경 18개 파일 · 635줄 — 600줄 · 20파일을 넘어요. 나눌 수 있으면 나눠요

결과: FIX 0 · FLAKY 0 · TODO 0 · WARN 1 · PASS 3 · ACK 3 → 끝 코드 0 (모두 통과)
```

## ACKs

- **spec**: the gate cannot read Kotlin tests; a title-matching script over `app/src/test` finds 23 of 23 scenarios as backtick-named test functions with the same title (table above).
- **coverage** (SKIP, not ACKable): Gradle here has no JaCoCo/Kover changed-line report. The changed decision lines are covered by manual mutants instead (below).
- **e2e**: checked by hand on the emulator (below).
- **a11y**: Compose has no web URL for axe. Permission rows are `ListRow` + `RowTrailing.Switch` (`toggleable(role = Role.Switch)`, same as 긴급 해제 사용); uiautomator shows them checkable with `checked` = the real state. TalkBack itself was not run.
- **quality WARN**: 635 changed lines in 18 files (over 600); the change is one approved design round, kept as one PR.

## Manual mutants (every changed decision line)

Round 1 (`23d4e06`): 53 mutants — 47 killed, 1 did not compile (overlay row swapped to the accessibility state; rerun in round 2: killed), 5 survived:
- 4 survivors swapped the state behind two permission rows whose fixture values were equal → `3b2d444` turns on one permission at a time; all killed in round 2.
- `stageHeightDp = faceHeightDp(LOCK, shape, 0)` → **equivalent**: the lock face is the tallest for every shape (452 ≥ 440, 390, 388; 556), so the stage height is identical for all inputs.

Round 2 (`f9bf2e7`): 23 mutants (the 7 above again + 16 on the review fixes and refactor: `gestureCancelled`, the CardStack wiring, `waitToKeepOnUpdate`, the DataStore migration wiring, `waitLine`, the switch state, the remembered stage height) — 22 killed, 1 survived (the equivalent one).

Total: 69 distinct mutants, 68 killed, 1 equivalent. Mutated: HomeCards, UsageCards, EmergencyUnlockGate/Wait, EmergencyWaitCopy, PermissionSwitches, ThemeSettings, StackMath, CardStack, EmergencySettingsStore, HomeScreen, HomeCardsUi, SettingsScreen, AppShell (home `onGoals` wiring). Not mutated: `openPermission`/`permissionStatus` intents in AppShell, `CardFace` layout (no JVM test loads Android/Compose runtime; checked on the emulator).

## Independent review (step 7)

A fresh subagent got only the diff and the .feature (high effort).

| # | Finding | Done |
|---|---|---|
| 1 | important: with a large font the card's inner scroll consumes the drag and the release swaps the face | fixed (`466fb8c`): a move a child consumed cancels the card gesture; scenario + test; checked on the emulator at font 2.0 |
| 2 | important (intent): updated installs that never saved a wait drop from 30 to 3 minutes | fixed as decision 2 (DataStore migration); scenario + test |
| 3 | nit: dark-theme users may see one light frame when the lock overlay opens (`collectAsState(initial = ThemeSettings())` now starts light) | not changed; noted under "not verified" |

/simplify (4 agents: reuse, simplification, efficiency, altitude) → `f9bf2e7`: migration as a DataStore `DataMigration`; permission state read only on the settings tab and remembered; the tapped row is passed instead of rebuilt; stage height remembered per shape (`cardHeightFor` removed); one `waitLine` for the row and the wheel; `derivedStateOf` for the face scroll. Skipped: merging the emergency chips with `LockChips` (different semantics), an enum for permission keys, and measuring faces in CardStack (wider than this diff). Step 6 was rerun after both rounds (final run above, 379 tests).

## Emulator (own read-only AVD `galaxy`, port 5596, debug build, `--ez sample true`)

Pill row = bounds of the "잠그기" pill (uiautomator), tapping each pill in turn:

| Width / font / lock shape | 4 faces | 2시간 · 30분 · 고른 앱만 · 휴대폰 전체 · 이번 주→지금 |
|---|---|---|
| 411dp / 1.0 / 한 줄 막대 | y 1632 on all 4 | 1632 every step |
| 411dp / 1.0 / 타임라인 · 두 막대 | 1905 · 1632 on all 4 | — |
| 360dp / 1.0 / 막대 · 타임라인 · 두 막대 | 1865 · 2177 · 1865 on all 4 | 1865 every step (막대) |
| 411dp / 1.3 / 한 줄 막대 | 1625 on all 4 | 1625 every step |
| 360dp / 1.3 / 타임라인 | 2168 on all 4 | 2168 every step |
| 360dp / 2.0 / 한 줄 막대 | 1830 on all 4 | — |

- At 1.3 every face still fits, so the inner scroll stays off. At 2.0 the lock face overflows: dragging inside it scrolled the content and the face stayed 잠그기 (review fix 1).
- First open with nothing saved: light + 딥 퍼플, 설정 › 화면 shows 밝게 + 딥 퍼플 selected, 긴급 해제 3분 selected with "길게 눌러 풀면 3분 기다려요".
- Permission switch: 전화 권한 off → tap opened the phone's app-info screen (switch stayed off); after `pm grant READ_PHONE_STATE` and returning, it showed on.
- Saved theme kept: launched with vermillion + dark saved → home and settings render vermillion dark.

Screenshots looked at, compared with `design/shots/v18-*-purple-light.png` and `v18-*-verm-dark.png` (home ×4 faces, settings, permissions, look): the layout matches — no header profile button, centred 지금/이번 주, 까망이 first, "까망이 꾸미러 가기", same pill row, lists pushed down, settings 잠금 group with 2 rows, switches + helper line. Differences: 7 permission rows instead of 5 (decision 1); the 화면 picker cards keep the app's existing look.

## Flaky tests

None: the unit gate runs the suite in random order and it passed.

## Not verified

- TalkBack itself (only the semantics via uiautomator).
- Tapping 접근성 · 다른 앱 위 · 사용 기록 · 정확한 알람 · 배터리 · Shizuku on a device (only 전화 권한 was tapped; the others are unit-tested mappings to the intents).
- The updated-install migration on a real update from an older APK (the decision and wiring are unit-tested; the emulator only showed the fresh-install side, 3분).
- Real Samsung device; light frame flash for dark-theme users on the lock overlay (review nit 3).
