# release-polish: verification record

The evidence behind the release-polish PR (mission-2 node `release-polish`): red tests, the scenario map,
manual mutants, the independent review and what is left to the emulator. The scenarios are in
[release-polish.feature](release-polish.feature). Check command (JVM only):
`:app:testDebugUnitTest :app:compileDebugKotlin` (341 tests, 0 failures, 0 skipped on the final commit).

## Root causes

| Gap | Cause |
|---|---|
| A. terms | The onboarding terms card was hard-coded for a closed school beta and forbade sharing; the APK is now a public web download. A grep of `app/src`, `site/`, `docs/` and README found no other such copy. |
| C. block screen | With the accessibility service off, `AppLockService` sent `"앱 잠금 중입니다: <package>"` to `MainActivity`, which showed it in an old `AlertDialog`. |
| D. wait copy | `LockOverlayDisplay.waitScreen` only knew the wait, never the lock's own end. |
| E. sheet vs. lock end | The sheet read `LocalTime.now()` once when opened; the lock started later (after the hold, plus a 260 ms delay) from its own `now`. The lock screen and home card computed `now + remainingMs / 1000` from a `remainingMs` up to 1 s old, so the whole seconds dropped could read a minute early. |
| F. hold | `detectTapGestures` inside a `ModalBottomSheet`: once the finger moved past touch slop the sheet's drag consumed the move, `tryAwaitRelease()` returned false and the hold silently reset, so the person had to press again. |
| H. 평온 at stage 3 | The real path (`EmotionEngine` → `EmotionRepository` → `GoalsScreen` → `stageName`) maps correctly. The gallery read `stage` with `getIntExtra`, so `--es stage 3` (every other gallery extra is `--es`) gave 0, 평온. |

## Red first

Each fix has a failing test, committed before the fix.

| Finding | Red commit | Red output | Fix commit |
|---|---|---|---|
| A, C | `549fbd7` | on main `a933b61`: `ReleaseCopyScanTest` → `AssertionError: forbidden copy found: src/main/java/pony/tothemoon/focusguard/ui/OnboardingScreen.kt:1514 … :1531 … :1537 … :1583`; `AppBlockScreenTest.kt:14:32 Unresolved reference 'AppBlockScreenModel'` | `ff07b21` |
| D, E, F, H | `b95fa28` | `HoldGestureTest.kt:5:48 Unresolved reference 'HoldGesture'`; `StageSampleTest.kt:13:37 Unresolved reference 'stageOf'`; `LockEndSyncTest.kt:22:38 Unresolved reference 'nextTickDelayMs'`; `LockOverlayDisplayTest.kt:65:13 No parameter with name 'lockRemainingMs'` | `bcd9ecf` |
| Review 1: stale block screen on recreation, wait bar, lost press | `fba70b7` | `HoldGestureTest.kt:61:43 Unresolved reference 'cancel'`; `AppBlockScreenTest.kt:46:43 Unresolved reference 'showFromLaunch'`; `LockOverlayDisplayTest.kt:70:35 Unresolved reference 'fill'` | `a260f1c` |

`6eed68b` only adds assertions found missing by the first mutant round. Most red outputs are compile errors because each test calls the new pure code. The scan test is the one that fails on main as a real assertion. The Compose race of F (the sheet's drag taking the press) cannot be reproduced on the JVM (no Robolectric or Compose UI test dependency), so the timing rules live in `HoldGesture` with their own tests, and the wiring is left to the emulator.

## Scenario → test

| # | Scenario | Test (file:line) | Result |
|---|---|---|---|
| 1 | 온보딩 약관은 특정 학교 전용이나 배포 금지를 말하지 않는다 | `focusguard/ui/screens/model/OnboardingTermsTest.kt:13` | pass |
| 2 | 베타 약관은 기기 저장, 친구 기능 서버, 오류 가능성, 문의처를 알려준다 | `focusguard/ui/screens/model/OnboardingTermsTest.kt:23` | pass |
| 3 | 앱과 사이트와 문서 어디에도 학교 전용이나 배포 금지 문구가 남지 않는다 | `focusguard/release/ReleaseCopyScanTest.kt:17` | pass |
| 4 | 앱 잠금 차단 화면은 패키지 이름 대신 앱 이름을 보여준다 | `focusguard/ui/screens/model/AppBlockScreenTest.kt:17` | pass |
| 5 | 앱 이름을 모르면 패키지 이름 대신 이 앱이라고 쓴다 | `focusguard/ui/screens/model/AppBlockScreenTest.kt:28` | pass |
| 6 | 앱 잠금 차단 화면에도 긴급전화와 전화와 알람이 항상 있다 | `focusguard/ui/screens/model/AppBlockScreenTest.kt:38` | pass |
| 7 | 앱 잠금 차단 화면은 잠금이 끝나는 시각을 보여준다 | `focusguard/ui/screens/model/AppBlockScreenTest.kt:53` | pass |
| 8 | 앱이 다시 만들어지거나 최근 앱에서 열리면 지난 차단 화면을 다시 띄우지 않는다 | `focusguard/ui/screens/model/AppBlockScreenTest.kt:45` | pass |
| 9 | 잠금이 대기보다 먼저 끝나면 대기 화면은 잠금이 끝나는 시각을 말한다 | `focusguard/ui/screens/model/LockOverlayDisplayTest.kt:62` | pass |
| 10 | 대기가 잠금보다 먼저 끝나면 대기 화면은 기다리는 시간을 말한다 | `focusguard/ui/screens/model/LockOverlayDisplayTest.kt:83` | pass |
| 11 | 확인 시트를 오래 열어 두어도 끝 시각은 지금 시각을 따라간다 | `focusguard/ui/screens/model/LockEndSyncTest.kt:19` | pass |
| 12 | 누르기를 마친 순간으로 잠금을 시작해서 시트와 잠금 화면의 끝 시각이 같다 | `focusguard/ui/screens/model/LockEndSyncTest.kt:32` | pass |
| 13 | 잠금 화면 끝 시각은 남은 시간을 초 단위로 버리지 않는다 | `focusguard/ui/screens/model/LockEndSyncTest.kt:58` | pass |
| 14 | 1200ms 버튼은 1800ms 동안 누르면 정확히 1200ms에 끝난다 | `focusguard/ui/components/HoldGestureTest.kt:15` | pass |
| 15 | 2초 버튼은 정확히 2초에 끝난다 | `focusguard/ui/components/HoldGestureTest.kt:26` | pass |
| 16 | 누르는 동안 손가락이 조금 움직여도 처음부터 다시 하지 않는다 | `focusguard/ui/components/HoldGestureTest.kt:39` | pass |
| 17 | 손가락이 버튼 밖으로 크게 벗어나면 누르기를 취소한다 | `focusguard/ui/components/HoldGestureTest.kt:50` | pass |
| 18 | 시간이 되기 전에 손을 떼면 끝나지 않고 다시 누르면 처음부터 잰다 | `focusguard/ui/components/HoldGestureTest.kt:67` | pass |
| 19 | 화면이 한 번도 안 그려져도 시간이 지난 뒤 손을 떼면 끝난 것으로 본다 | `focusguard/ui/components/HoldGestureTest.kt:81` | pass |
| 20 | 샘플 화면 단계는 문자열로 넘겨도 그 단계를 쓴다 | `focusguard/ui/screens/StageSampleTest.kt:12` | pass |
| 21 | 실제 감정 단계는 단계별 이름과 한 줄로 이어진다 | `focusguard/ui/screens/StageSampleTest.kt:23` | pass |

21 scenarios, 21 mapped to a same-name test, all run by the check command.

## Manual mutants

Run on the final code. Each one changes one decision or boundary line, then the release-polish tests and the existing lock-text tests run (`OnboardingTermsTest`, `ReleaseCopyScanTest`, `AppBlockScreenTest`, `LockOverlayDisplayTest`, `LockEndSyncTest`, `LockEndTextTest`, `LockConfirmPolicyTest`, `HoldGestureTest`, `StageSampleTest`).

**Result: 46 mutants, 45 killed, 1 equivalent (M14).** Service, activity and Compose glue (`MainActivity`, `AppLockService`, `LockAccessibilityService`, `LockScreenService`, `AppShell`, `LockConfirmSheet`, `HoldButton`, `AppBlockedScreen`, `MainViewModel`) is not mutated, because no JVM test loads it.

| # | Line | Mutant | Result |
|---|---|---|---|
| M01 | AppBlockScreen.kt `it.isNotEmpty() && it != packageName` | `it.isNotEmpty()` | killed by `앱 이름을 모르면 패키지 이름 대신 이 앱이라고 쓴다` |
| M02 | AppBlockScreen.kt `it.isNotEmpty() && it != packageName` | `it != packageName` | killed by `앱 이름을 모르면 패키지 이름 대신 이 앱이라고 쓴다` |
| M03 | AppBlockScreen.kt `label?.trim()?.takeIf` | `label?.takeIf` | killed by `앱 이름을 모르면 패키지 이름 대신 이 앱이라고 쓴다` |
| M04 | AppBlockScreen.kt `if (endMs <= nowMs) null` | `if (endMs < nowMs) null` | killed by `앱 잠금 차단 화면은 잠금이 끝나는 시각을 보여준다` |
| M05 | AppBlockScreen.kt `line = endLine ?: "집중` | `line = null ?: "집중` | killed by `앱 잠금 차단 화면은 잠금이 끝나는 시각을 보여준다` |
| M06 | AppBlockScreen.kt `alwaysOpen = AlwaysOpen.entries.toList()` | `alwaysOpen = AlwaysOpen.entries.drop(1)` | killed by `앱 잠금 차단 화면에도 긴급전화와 전화와 알람이 항상 있다` |
| M07 | AppBlockScreen.kt `iconPackage = packageName,` | `iconPackage = name,` | killed by `앱 잠금 차단 화면은 패키지 이름 대신 앱 이름을 보여준다` |
| M08 | KoreanText.kt `(if (end.toLocalDate().isAfter(now.toLocalDate())) "내일 " else "")` | `(if (false) "내일 " else "")` | killed by `잠금 화면 끝 시각은 남은 시간을 초 단위로 버리지 않는다` |
| M09 | KoreanText.kt `end.toLocalDate().isAfter(now.toLocalDate())` | `!end.toLocalDate().isBefore(now.toLocalDate())` | killed by `누르기를 마친 순간으로 잠금을 시작해서 시트와 잠금 화면의 끝 시각이 같다` |
| M10 | KoreanText.kt `if (hasFinalConsonant(word)) "은" else "는"` | `if (hasFinalConsonant(word)) "는" else "은"` | killed by `앱 이름을 모르면 패키지 이름 대신 이 앱이라고 쓴다` |
| M11 | KoreanText.kt `endAtMs(nowMs, nowMs + remainingMs, zone)` | `endAtMs(nowMs, nowMs + remainingMs / 1000 * 1000, zone)` | killed by `잠금 화면 끝 시각은 남은 시간을 초 단위로 버리지 않는다` |
| M12 | KoreanText.kt `+ clock(end.toLocalTime())` | `+ clock(now.toLocalTime())` | killed by `누르기를 마친 순간으로 잠금을 시작해서 시트와 잠금 화면의 끝 시각이 같다` |
| M13 | LockOverlayDisplay.kt `lockRemainingMs < remaining` | `lockRemainingMs <= remaining` | killed by `대기가 잠금보다 먼저 끝나면 대기 화면은 기다리는 시간을 말한다` |
| M14 | LockOverlayDisplay.kt `val lockFirst = !ready && ` | `val lockFirst = ` | **survived: equivalent** (when the wait is over `remaining` is 0, and a lock's remaining time is never negative, so `lockRemainingMs < 0` cannot hold) |
| M15 | LockOverlayDisplay.kt `lockRemainingMs != null && lockEndClock != null && ` | `lockRemainingMs != null && ` | killed by `대기가 잠금보다 먼저 끝나면 대기 화면은 기다리는 시간을 말한다` |
| M16 | LockOverlayDisplay.kt `val shown = if (lockFirst) lockRemainingMs!! else remaining` | `val shown = remaining` | killed by `잠금이 대기보다 먼저 끝나면 대기 화면은 잠금이 끝나는 시각을 말한다` |
| M17 | LockOverlayDisplay.kt `lockFirst -> "${lockEndClock}에 잠금이 끝나요"` | `lockFirst -> "${formatDuration(waitMinutes)}이 지나면 풀려요"` | killed by `잠금이 대기보다 먼저 끝나면 대기 화면은 잠금이 끝나는 시각을 말한다` |
| M18 | LockConfirmPolicy.kt `MINUTE_MS - Math.floorMod(nowMs, MINUTE_MS)` | `MINUTE_MS` | killed by `확인 시트를 오래 열어 두어도 끝 시각은 지금 시각을 따라간다` |
| M19 | LockConfirmPolicy.kt `MINUTE_MS - Math.floorMod(nowMs, MINUTE_MS)` | `MINUTE_MS - Math.floorMod(nowMs, MINUTE_MS) - 1` | killed by `확인 시트를 오래 열어 두어도 끝 시각은 지금 시각을 따라간다` |
| M20 | LockConfirmPolicy.kt `nowMs + minutes * 60_000L, zone)` | `nowMs + minutes * 60_000L, ZoneId.of("UTC"))` | killed by `누르기를 마친 순간으로 잠금을 시작해서 시트와 잠금 화면의 끝 시각이 같다` |
| M21 | HoldGesture.kt `atMs - downMs >= holdMs` | `atMs - downMs > holdMs` | killed by `2초 버튼은 정확히 2초에 끝난다` |
| M22 | HoldGesture.kt `phase = if (held(atMs)) Phase.DONE else Phase.CANCELED` | `phase = if (held(atMs + 1)) Phase.DONE else Phase.CANCELED` | killed by `화면이 한 번도 안 그려져도 시간이 지난 뒤 손을 떼면 끝난 것으로 본다` |
| M23 | HoldGesture.kt `x >= -slopPx &&` | `x >= 0f &&` | killed by `누르는 동안 손가락이 조금 움직여도 처음부터 다시 하지 않는다` |
| M24 | HoldGesture.kt `x <= width + slopPx &&` | `x <= width &&` | killed by `누르는 동안 손가락이 조금 움직여도 처음부터 다시 하지 않는다` |
| M25 | HoldGesture.kt `y >= -slopPx &&` | `y >= 0f &&` | killed by `누르는 동안 손가락이 조금 움직여도 처음부터 다시 하지 않는다` |
| M26 | HoldGesture.kt `y <= height + slopPx` | `y <= height` | killed by `누르는 동안 손가락이 조금 움직여도 처음부터 다시 하지 않는다` |
| M27 | HoldGesture.kt `        if (phase == Phase.DONE) return phase⏎        this.width` | `        this.width` | killed by `1200ms 버튼은 1800ms 동안 누르면 정확히 1200ms에 끝난다` |
| M28 | HoldGesture.kt `phase = if (inside(x, y)) Phase.HOLDING else Phase.CANCELED` | `phase = Phase.HOLDING` | killed by `손가락이 버튼 밖으로 크게 벗어나면 누르기를 취소한다` |
| M29 | HoldGesture.kt `        if (!inside(x, y)) {` | `        if (false) {` | killed by `손가락이 버튼 밖으로 크게 벗어나면 누르기를 취소한다` |
| M30 | HoldGesture.kt `        return frame(atMs)⏎    }⏎⏎    fun frame` | `        return phase⏎    }⏎⏎    fun frame` | killed by `누르는 동안 손가락이 조금 움직여도 처음부터 다시 하지 않는다` |
| M31 | HoldGesture.kt `((atMs - downMs).toFloat() / holdMs).coerceIn(0f, 1f)` | `((atMs - downMs).toFloat() / holdMs)` | killed by `화면이 한 번도 안 그려져도 시간이 지난 뒤 손을 떼면 끝난 것으로 본다` |
| M32 | HoldGesture.kt `Phase.DONE -> 1f` | `Phase.DONE -> 0f` | killed by `2초 버튼은 정확히 2초에 끝난다` |
| M33 | HoldGesture.kt `holdMs.coerceAtLeast(1L)` | `holdMs` | killed by `2초 버튼은 정확히 2초에 끝난다` |
| M34 | HoldGesture.kt `if (phase != Phase.HOLDING) return phase⏎        phase = if` | `phase = if` | killed by `시간이 되기 전에 손을 떼면 끝나지 않고 다시 누르면 처음부터 잰다` |
| M35 | Gallery.kt `is String -> raw.trim().toIntOrNull()` | `is String -> raw.toIntOrNull()` | killed by `샘플 화면 단계는 문자열로 넘겨도 그 단계를 쓴다` |
| M36 | Gallery.kt `}?.coerceIn(0, 4)` | `}` | killed by `샘플 화면 단계는 문자열로 넘겨도 그 단계를 쓴다` |
| M37 | Gallery.kt `is Int -> raw` | `is Int -> null` | killed by `샘플 화면 단계는 문자열로 넘겨도 그 단계를 쓴다` |
| M38 | OnboardingTerms.kt `이 기기 안에만 저장해요` | `저장해요` | killed by `베타 약관은 기기 저장, 친구 기능 서버, 오류 가능성, 문의처를 알려준다` |
| M39 | OnboardingTerms.kt `const val CONTACT = ISSUES_URL` | `const val CONTACT = "GitHub"` | killed by `베타 약관은 기기 저장, 친구 기능 서버, 오류 가능성, 문의처를 알려준다` |
| M40 | AppBlockScreen.kt `!restored && !launchedFromHistory` | `!restored` | killed by `앱이 다시 만들어지거나 최근 앱에서 열리면 지난 차단 화면을 다시 띄우지 않는다` |
| M41 | AppBlockScreen.kt `!restored && !launchedFromHistory` | `!launchedFromHistory` | killed by `앱이 다시 만들어지거나 최근 앱에서 열리면 지난 차단 화면을 다시 띄우지 않는다` |
| M42 | LockOverlayDisplay.kt `(shown.toFloat() / (waitMinutes * 60_000L).coerceAtLeast(1L)).coerc…` | `(remaining.toFloat() / (waitMinutes * 60_000L).coerceAtLeast(1L)).c…` | killed by `잠금이 대기보다 먼저 끝나면 대기 화면은 잠금이 끝나는 시각을 말한다` |
| M43 | LockOverlayDisplay.kt `(shown.toFloat() / (waitMinutes * 60_000L).coerceAtLeast(1L)).coerc…` | `1f` | killed by `대기가 잠금보다 먼저 끝나면 대기 화면은 기다리는 시간을 말한다` |
| M44 | HoldGesture.kt `if (phase == Phase.HOLDING) phase = Phase.CANCELED⏎        return p…` | `return phase` | killed by `손가락이 버튼 밖으로 크게 벗어나면 누르기를 취소한다` |
| M45 | HoldGesture.kt `if (phase == Phase.HOLDING) phase = Phase.CANCELED⏎        return p…` | `phase = Phase.CANCELED⏎        return phase` | killed by `손가락이 버튼 밖으로 크게 벗어나면 누르기를 취소한다` |
| M46 | LockConfirmPolicy.kt `build(minutes, scope, appCount, KoreanText.endAtMs(nowMs, nowMs + m…` | `build(minutes, scope, appCount, KoreanText.endAtMs(nowMs, nowMs, zo…` | killed by `누르기를 마친 순간으로 잠금을 시작해서 시트와 잠금 화면의 끝 시각이 같다` |

## Independent review

One fresh reviewer read only the diff and the spec (code-review, high effort, plus simplifications). Its findings and what was done:

| # | Finding | Done |
|---|---|---|
| 1 | The block screen came back after rotation / process death / reopening from recents (the old extra stays in the intent) | fixed: only a fresh launch shows it (`AppBlockScreen.showFromLaunch`, scenario 8); the same guard now covers the older `EXTRA_BLOCK_REASON` dialog |
| 2 | With the accessibility service on (the normal setup), app lock showed a generic floating overlay, not the new screen | the overlay now uses the same title and end line ("크롬은 지금 잠겨 있어요", "오후 4:41에 잠금이 끝나요"); it stays a floating notice (no icon) because the blocked app is sent HOME, not to DeepOff |
| 3 | The terms said only friend data goes to the server, but a signed-in lock start syncs focus/usage totals and a status category | the terms now list exactly that (nickname, focus and usage totals, status) and say app names are never uploaded |
| 4 | The block screen stayed after the lock ended | fixed: it closes when the active timer goes from set to none |
| 5 | The sheet could show a stale end after sleep or on the first frame of a reopen | fixed: re-read on resume and when the sheet opens; the held instant still wins |
| 6 | The hold ticker could finish after a pointer-coroutine reset | fixed: `finally` cancels a press that did not complete (`HoldGesture.cancel`) |
| 7 | TalkBack's long press left the fill empty | fixed: `finish()` fills the bar |
| 8 | The wait bar showed the wait while the clock showed the lock end | fixed: `WaitScreenModel.fill` follows the clock shown |
| 9 | `endAtMs` says 내일 for any later day (7-day danger-mode locks); the sheet used `LocalTime` (DST) | the sheet now formats the instant (DST-safe). Multi-day wording is the existing behaviour of `endAfter`, left as is |
| 10 | Verification doc missing; scan skipped `src/debug` | this file; the scan covers `src/debug` and `src/release` |
| S | Simplifications | applied: `TimerInfo` takes the start instant in its constructor, `HoldGesture.cancel()` instead of a NaN move, one `held()` check. Kept: fully qualified names in `MainActivity` (the file's style), `openAlwaysOpen` separate from the services' launchers (those also hide the overlay) |

## verify-gates (final run, base origin/main)

The spec gate only reads js/ts/py test files, so the run uses `--skip spec`; the scenario → test table above is the spec mapping.

```
verify-gates · 기준 origin/main · 바뀐 파일 32개 (소스 21 · 테스트 7 · 화면 1 · 의존성 0)
✓ PASS  테스트 조작         skip/only · 단언 삭제 · 기대값 바꿈 · exit(0) 없음
✓ PASS  단위 테스트         통과
- SKIP  바뀐 줄 커버리지      --unit 명령은 커버리지를 못 재요 — --tests 로 node --test 파일을 주면 재요
→ ACK   QA · e2e       화면 파일 1개가 바뀌었어요 — 실제 앱 e2e(컴퓨터 · 폰)를 --e2e 로 돌리고 화면을 찍어 봐요 — 넘긴 이유: Android app; the emulator is run only by the mission checker (common.md). Block screen look, hold feel inside the sheet and the wait copy are on its list
✓ PASS  비밀 키           더한 줄에 키 · 비밀번호 없음
→ ACK   접근성(axe)       화면 파일 1개가 바뀌었어요 — 바뀐 화면 주소를 --a11y-url 로 주거나, 로그인이 필요하면 e2e 안에서 ~/.claude/scripts/a11y-axe.mjs 의 axeCheck(page) 를 불러요 — 넘긴 이유: Compose screens, no web URL for axe; the block screen reuses the lock screen's labelled AlwaysOpenRow and paneTitle
! WARN  품질 지표          변경 22개 파일 · 673줄 — 600줄 · 20파일을 넘어요. 나눌 수 있으면 나눠요

결과: FIX 0 · FLAKY 0 · TODO 0 · WARN 1 · PASS 3 · ACK 2 → 끝 코드 0 (모두 통과)
```

- WARN size: 673 changed lines in 22 files, a little over the guideline. Six small gaps, their tests and two docs.

## Left to the emulator (not verified here)

- The block screen's look in both themes, its icon, and 긴급전화 · 전화 · 알람 from it (accessibility service off, so the fallback path runs).
- The hold in the confirm sheet with a slightly moving finger: completes at 1.2 s / 2 s and the sheet does not drag.
- The wait screen with a lock shorter than the wait: "오후 4:41에 잠금이 끝나요" and the bar.
- The sheet end time across a minute boundary while it is open, equal to the lock screen's after the hold.
- `--ez sample true --es screen goals --es stage 3` shows 화남.
- No release build was made (no R8-sensitive code changed).
