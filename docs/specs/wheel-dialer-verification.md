# wheel-dialer: verification record

The evidence behind PR #12 (mission-2 node `wheel-dialer`): red tests, the scenario map, manual mutants,
the independent reviews and what is left to the emulator. The scenarios are in
[wheel-dialer.feature](wheel-dialer.feature). Check command (JVM only):
`:app:testDebugUnitTest :app:compileDebugKotlin`.

## Red first

Each fix has a failing test, committed before the fix.

| Finding | Red commit | Red output | Fix commit |
|---|---|---|---|
| A dialer on screen counted as a call, so HOME after the emergency dialer left the launcher usable | `8ef99b1` (test and fix in one commit, before the checker asked for separate commits) | on main `b542ed1`: `긴급 다이얼러에서 통화 없이 홈으로 가면 통화 중으로 남지 않는다` → `java.lang.AssertionError` | `8ef99b1` |
| Checker round 1: a chip stopped two items in (0:45 → 하루 = 2:47); a fast fling to 24 left the minutes at 51 | `7f46077` | `DurationWheelStateTest.kt:168:21 Unresolved reference 'WheelGoal'` | `cff0c84` |
| Checker round 1: the 24시간 lock screen showed the end time without 내일 | `15cfa3c` | `LockEndTextTest.kt:22:47 Unresolved reference 'endAfter'` | `efabd04` |
| Checker round 1: a tap on 전화 right after the lock came back was ignored about one time in two | `7417a48` | `TemporaryAllowReturnTest.kt:78:21 Unresolved reference 'startLaunchGrace'` | `e04af18` |
| Review 2: at 24:00 turning the minutes left them at 20; a chip or 완료 during a fling used the old value; a late check could turn a wheel back; the chooser became the grace target | `8ffdb56` | `TemporaryAllowReturnTest.kt:93:71 Unresolved reference 'dialerLaunchPackage'`; `DurationWheelStateTest.kt:206:36 Cannot infer type` (no `WheelGoal.aims`) | `7b20a0a`, `8937c81` |
| Review 3: the Android 14 chooser (`com.android.intentresolver`) | `727ebe3` | `ComparisonFailure: expected:<com.[samsung.android.dial]er> but was:<com.[android.intentresolv]er>` | `22f9a8e` |

Most red outputs are compile errors, because each test calls the new code (`WheelGoal`, `endAfter`, `startLaunchGrace`, `dialerLaunchPackage`). The 1:1 race in the Compose wiring itself (a `LaunchedEffect` running one frame late) cannot be reproduced on the JVM. The repo has no Robolectric or Compose UI test dependencies. So the decision the wiring delegates to is a pure state holder (`WheelGoal`) with its own tests, and the wiring is left to the emulator check.

## Scenario → test

| # | Scenario | Test (file:line) | Result |
|---|---|---|---|
| 1 | 긴급 다이얼러에서 통화 없이 홈으로 가면 통화 중으로 남지 않는다 | `core/safety/TemporaryAllowReturnTest.kt:14` | pass |
| 2 | 통화 상태를 못 읽어도 오디오 모드가 보통이면 통화 중이 아니다 | `core/safety/TemporaryAllowReturnTest.kt:26` | pass |
| 3 | 실제 통화 중이면 홈으로 가도 잠금이 통화를 덮지 않는다 | `core/safety/TemporaryAllowReturnTest.kt:35` | pass |
| 4 | 통화 상태를 읽을 수 있으면 오디오 모드만으로 통화라고 보지 않는다 | `core/safety/TemporaryAllowReturnTest.kt:50` | pass |
| 5 | 권한이 없고 무음으로 전화가 와도 통화 화면이 뜨면 통화로 본다 | `core/safety/TemporaryAllowReturnTest.kt:57` | pass |
| 6 | 다이얼러 화면이 이미 허용돼 있으면 이벤트마다 다시 요청하지 않는다 | `core/safety/TemporaryAllowReturnTest.kt:67` | pass |
| 7 | 전화 버튼으로 다이얼러가 뜨는 동안 잠깐 보이는 홈 화면은 잠금을 되돌리지 않는다 | `core/safety/TemporaryAllowReturnTest.kt:76` | pass |
| 8 | 임시 허용 중 홈 런처가 앞에 오면 잠금이 바로 돌아온다 | `core/safety/TemporaryAllowReturnTest.kt:103` | pass |
| 9 | 임시 허용 중 허용되지 않은 앱이 앞에 오면 잠금이 바로 돌아온다 | `core/safety/TemporaryAllowReturnTest.kt:110` | pass |
| 10 | 다이얼러나 알람 앱이 앞에 있는 동안은 잠금을 숨긴 채 둔다 | `core/safety/TemporaryAllowReturnTest.kt:115` | pass |
| 11 | 앞 화면을 모르면 잠금 상태를 바꾸지 않는다 | `core/safety/TemporaryAllowReturnTest.kt:121` | pass |
| 12 | 뒤로 간 다이얼러의 늦은 이벤트는 앞 화면을 바꾸지 않는다 | `core/safety/TemporaryAllowReturnTest.kt:127` | pass |
| 13 | 새로 뜬 통화 화면이나 알람 화면은 바로 앞 화면으로 본다 | `core/safety/TemporaryAllowReturnTest.kt:140` | pass |
| 14 | 전화와 알람 바로가기도 같은 복귀 규칙을 따른다 | `core/safety/TemporaryAllowReturnTest.kt:147` | pass |
| 15 | 잠그기 직접은 1분부터 24시간까지 고를 수 있다 | `focusguard/ui/components/DurationWheelStateTest.kt:17` | pass |
| 16 | 24시간을 고르면 분은 00으로 돌아간다 | `focusguard/ui/components/DurationWheelStateTest.kt:33` | pass |
| 17 | 0시간 0분이면 완료를 누를 수 없고 이유를 보여준다 | `focusguard/ui/components/DurationWheelStateTest.kt:48` | pass |
| 18 | 긴급 대기 직접은 5분부터 3시간까지다 | `focusguard/ui/components/DurationWheelStateTest.kt:56` | pass |
| 19 | 목표 시트는 12시간을 넘길 수 없다 | `focusguard/ui/components/DurationWheelStateTest.kt:69` | pass |
| 20 | 분 휠은 59 다음에 00으로 돌아간다 | `focusguard/ui/components/DurationWheelStateTest.kt:77` | pass |
| 21 | 시간 휠은 끝에서 멈추고 고무줄처럼 늘어난다 | `focusguard/ui/components/DurationWheelStateTest.kt:91` | pass |
| 22 | 손을 떼면 속도만큼 더 가서 가장 가까운 칸에 멈춘다 | `focusguard/ui/components/DurationWheelStateTest.kt:103` | pass |
| 23 | 동작 줄이기를 켜면 던지지 않고 가장 가까운 칸으로만 맞춘다 | `focusguard/ui/components/DurationWheelStateTest.kt:115` | pass |
| 24 | 이웃 숫자를 누르면 그 칸으로 간다 | `focusguard/ui/components/DurationWheelStateTest.kt:121` | pass |
| 25 | 이웃 숫자는 작아지고 가장자리로 갈수록 흐려진다 | `focusguard/ui/components/DurationWheelStateTest.kt:135` | pass |
| 26 | 칩을 누르면 두 휠이 그 값으로 간다 | `focusguard/ui/components/DurationWheelStateTest.kt:149` | pass |
| 27 | 휠이 지나가는 숫자는 고른 값을 바꾸지 않는다 | `focusguard/ui/components/DurationWheelStateTest.kt:165` | pass |
| 28 | 24시간에서 분 휠을 돌려도 분은 00으로 돌아간다 | `focusguard/ui/components/DurationWheelStateTest.kt:202` | pass |
| 29 | 도는 중에 누른 칩과 완료는 휠이 가는 값을 쓴다 | `focusguard/ui/components/DurationWheelStateTest.kt:219` | pass |
| 30 | 늦게 온 확인은 새로 겨눈 휠을 되돌리지 않는다 | `focusguard/ui/components/DurationWheelStateTest.kt:233` | pass |
| 31 | 휠 읽어주기는 2시간처럼 단위를 붙여 읽는다 | `focusguard/ui/components/DurationWheelStateTest.kt:246` | pass |
| 32 | 끝 시각이 자정을 넘으면 내일을 붙인다 | `focusguard/ui/screens/model/LockEndTextTest.kt:12` | pass |
| 33 | 잠금 화면과 홈의 잠금 중 카드도 끝 시각이 자정을 넘으면 내일을 붙인다 | `focusguard/ui/screens/model/LockEndTextTest.kt:21` | pass |
| 34 | 확인 시트와 잠금 카드는 24시간 잠금을 받아들인다 | `focusguard/ui/screens/model/LockEndTextTest.kt:29` | pass |

34 scenarios, 34 mapped to a same-name test, all run by the check command.

## Manual mutants

All mutants were run again on the final code (`db3ad31`). Each one changes one decision or boundary line, then the safety, wheel-state and text tests run. The list in the table:

- A01–A45: round 1.
- A46–A56: after review 1.
- A57–A68: checker round 1.
- A69–A73: after review 2.
- A74–A75: after review 3.
- B01–B03: the rewritten `WheelGoal.stepsTo`.

**Result: 63 live mutants, 62 killed, 1 equivalent (A23). 15 are stale:** their line was rewritten in a later commit, and the newer form has its own mutants. Service and Compose glue (`LockScreenService`, `LockAccessibilityService`, `WheelSheet`) is not mutated, because no JVM test loads it.

| # | Line | Mutant | Result |
|---|---|---|---|
| A01 | LockStabilitySafety.kt `1, // MODE_RINGTONE` | `(deleted)` | killed by `실제 통화 중이면 홈으로 가도 잠금이 통화를 덮지 않는다` |
| A02 | LockStabilitySafety.kt `2, // MODE_IN_CALL` | `(deleted)` | killed by `실제 통화 중이면 홈으로 가도 잠금이 통화를 덮지 않는다` |
| A03 | LockStabilitySafety.kt `4, // MODE_CALL_SCREENING` | `(deleted)` | killed by `실제 통화 중이면 홈으로 가도 잠금이 통화를 덮지 않는다` |
| A04 | LockStabilitySafety.kt `5, // MODE_CALL_REDIRECT` | `(deleted)` | killed by `실제 통화 중이면 홈으로 가도 잠금이 통화를 덮지 않는다` |
| A05 | (line rewritten since) | | stale: no longer in the code |
| A06 | (line rewritten since) | | stale: no longer in the code |
| A07 | (line rewritten since) | | stale: no longer in the code |
| A08 | (line rewritten since) | | stale: no longer in the code |
| A09 | (line rewritten since) | | stale: no longer in the code |
| A10 | LockStabilitySafety.kt `callInProgress \|\| foregroundPackage == null -> false` | `foregroundPackage == null -> false` | killed by `실제 통화 중이면 홈으로 가도 잠금이 통화를 덮지 않는다` |
| A11 | LockStabilitySafety.kt `callInProgress \|\| foregroundPackage == null -> false` | `callInProgress -> false` | killed by `앞 화면을 모르면 잠금 상태를 바꾸지 않는다` |
| A12 | LockStabilitySafety.kt `isHomeLauncher -> true` | `isHomeLauncher -> !isForegroundAllowed` | killed by `임시 허용 중 홈 런처가 앞에 오면 잠금이 바로 돌아온다` |
| A13 | LockStabilitySafety.kt `else -> !isForegroundAllowed` | `else -> isForegroundAllowed` | killed by `전화와 알람 바로가기도 같은 복귀 규칙을 따른다` |
| A14 | (line rewritten since) | | stale: no longer in the code |
| A15 | (line rewritten since) | | stale: no longer in the code |
| A16 | (line rewritten since) | | stale: no longer in the code |
| A17 | DurationWheelState.kt `get() = maxMinutes / 60 + 1` | `get() = maxMinutes / 60` | killed by `목표 시트는 12시간을 넘길 수 없다` |
| A18 | DurationWheelState.kt `totalMinutes == 0 && minMinutes > 0 ->` | `totalMinutes == 0 && minMinutes >= 0 ->` | killed by `0시간 0분이면 완료를 누를 수 없고 이유를 보여준다` |
| A19 | DurationWheelState.kt `totalMinutes == 0 && minMinutes > 0 ->` | `minMinutes > 0 ->` | killed by `잠그기 직접은 1분부터 24시간까지 고를 수 있다` |
| A20 | DurationWheelState.kt `totalMinutes < minMinutes ->` | `totalMinutes <= minMinutes ->` | killed by `잠그기 직접은 1분부터 24시간까지 고를 수 있다` |
| A21 | DurationWheelState.kt `totalMinutes > maxMinutes ->` | `totalMinutes >= maxMinutes ->` | killed by `잠그기 직접은 1분부터 24시간까지 고를 수 있다` |
| A22 | DurationWheelState.kt `copy(hours = h.coerceIn(0, hourCount - 1))` | `copy(hours = h.coerceIn(0, hourCount))` | killed by `24시간을 고르면 분은 00으로 돌아간다` |
| A23 | DurationWheelState.kt `if (totalMinutes > maxMinutes) copy(` | `if (totalMinutes >= maxMinutes) copy(` | **survived: equivalent** (at total = max the copy is the same state) |
| A24 | DurationWheelState.kt `copy(minutes = maxMinutes - hours * 60) else this` | `copy(minutes = 0) else this` | killed by `24시간을 고르면 분은 00으로 돌아간다` |
| A25 | DurationWheelState.kt `withHours(minutes / 60).withMinutes(minutes % 60)` | `withHours(minutes % 60).withMinutes(minutes / 60)` | killed by `휠이 지나가는 숫자는 고른 값을 바꾸지 않는다` |
| A26 | DurationWheelState.kt `val v = valueMinutes.coerceIn(minMinutes, maxMinutes)` | `val v = valueMinutes` | killed by `목표 시트는 12시간을 넘길 수 없다` |
| A27 | DurationWheelState.kt `if (minutes == LOCK_MAX_MINUTES) "하루"` | `if (minutes != LOCK_MAX_MINUTES) "하루"` | killed by `칩을 누르면 두 휠이 그 값으로 간다` |
| A28 | DurationWheelState.kt `((index % count) + count) % count` | `(index % count) % count` | killed by `분 휠은 59 다음에 00으로 돌아간다` |
| A29 | DurationWheelState.kt `if (loop) index else index.coerceIn(0, count - 1)` | `if (!loop) index else index.coerceIn(0, count - 1)` | killed by `휠이 지나가는 숫자는 고른 값을 바꾸지 않는다` |
| A30 | DurationWheelState.kt `position < 0f -> position * RUBBER_BAND` | `position < 0f -> position` | killed by `시간 휠은 끝에서 멈추고 고무줄처럼 늘어난다` |
| A31 | DurationWheelState.kt `(count - 1) + (position - (count - 1)) * RUBBER_BAND` | `position` | killed by `시간 휠은 끝에서 멈추고 고무줄처럼 늘어난다` |
| A32 | DurationWheelState.kt `val projected = if (reduceMotion) position else` | `val projected = if (false) position else` | killed by `동작 줄이기를 켜면 던지지 않고 가장 가까운 칸으로만 맞춘다` |
| A33 | DurationWheelState.kt `const val FLING_PROJECTION_MS = 380f` | `const val FLING_PROJECTION_MS = 0f` | killed by `손을 떼면 속도만큼 더 가서 가장 가까운 칸에 멈춘다` |
| A34 | DurationWheelState.kt `.roundToInt().coerceIn(MIN_SETTLE_MS, MAX_SETTLE_MS)` | `.roundToInt().coerceAtMost(MAX_SETTLE_MS)` | killed by `손을 떼면 속도만큼 더 가서 가장 가까운 칸에 멈춘다` |
| A35 | DurationWheelState.kt `.roundToInt().coerceIn(MIN_SETTLE_MS, MAX_SETTLE_MS)` | `.roundToInt().coerceAtLeast(MIN_SETTLE_MS)` | killed by `손을 떼면 속도만큼 더 가서 가장 가까운 칸에 멈춘다` |
| A36 | DurationWheelState.kt `return if (d > count / 2) d - count else d` | `return if (d >= count / 2) d - count else d` | killed by `분 휠은 59 다음에 00으로 돌아간다` |
| A37 | DurationWheelState.kt `val s = (dyPx / radiusPx).coerceIn(-0.99f, 0.99f)` | `val s = (dyPx / radiusPx)` | killed by `이웃 숫자를 누르면 그 칸으로 간다` |
| A38 | DurationWheelState.kt `0.1f * (o - 1f).coerceIn(0f, 1.5f)` | `0.1f * (o - 1f).coerceAtLeast(0f)` | killed by `이웃 숫자는 작아지고 가장자리로 갈수록 흐려진다` |
| A39 | DurationWheelState.kt `0.42f * min(o, 1f)` | `0.42f * o` | killed by `이웃 숫자는 작아지고 가장자리로 갈수록 흐려진다` |
| A40 | DurationWheelState.kt `max(0.0, cos(offset * ITEM_DEGREES * PI / 180))` | `cos(offset * ITEM_DEGREES * PI / 180)` | killed by `이웃 숫자는 작아지고 가장자리로 갈수록 흐려진다` |
| A41 | DurationWheelState.kt `(count - 2).coerceAtLeast(0)` | `(count - 2)` | killed by `휠 읽어주기는 2시간처럼 단위를 붙여 읽는다` |
| A42 | (line rewritten since) | | stale: no longer in the code |
| A43 | (line rewritten since) | | stale: no longer in the code |
| A44 | KoreanText.kt `(if (crossesMidnight) "내일 " else "")` | `(if (false) "내일 " else "")` | killed by `확인 시트와 잠금 카드는 24시간 잠금을 받아들인다` |
| A45 | LockConfirmPolicy.kt `val end = KoreanText.endAt(now, minutes)` | `val end = KoreanText.clock(now.plusMinutes(minutes.toLong())` | killed by `확인 시트와 잠금 카드는 24시간 잠금을 받아들인다` |
| A46 | LockStabilitySafety.kt `callState != null -> isCallStateActive(callState)` | `callState != null -> true` | killed by `긴급 다이얼러에서 통화 없이 홈으로 가면 통화 중으로 남지 않는다` |
| A47 | LockStabilitySafety.kt `callState != null -> isCallStateActive(callState)` | `(deleted)` | killed by `긴급 다이얼러에서 통화 없이 홈으로 가면 통화 중으로 남지 않는다` |
| A48 | LockStabilitySafety.kt `isCallAudioMode(audioMode) \|\| LockSafetyDecisions.isInCallOn` | `LockSafetyDecisions.isInCallOnlyPackage(explicitCallPackage)` | killed by `실제 통화 중이면 홈으로 가도 잠금이 통화를 덮지 않는다` |
| A49 | LockStabilitySafety.kt `isCallAudioMode(audioMode) \|\| LockSafetyDecisions.isInCallOn` | `isCallAudioMode(audioMode) -> true` | killed by `권한이 없고 무음으로 전화가 와도 통화 화면이 뜨면 통화로 본다` |
| A50 | LockStabilitySafety.kt `else -> audioMode == null && !explicitCallPackage.isNullOrBl` | `else -> !explicitCallPackage.isNullOrBlank()` | killed by `통화 상태를 못 읽어도 오디오 모드가 보통이면 통화 중이 아니다` |
| A51 | LockStabilitySafety.kt `else -> audioMode == null && !explicitCallPackage.isNullOrBl` | `else -> audioMode == null` | killed by `nullCallStateAloneDoesNotMarkPhoneCallActiveAndRepeatedOverlayAllowIsDeduped` |
| A52 | LockStabilitySafety.kt `): Boolean = isWindowStateChange \|\| activeRootPackage == eve` | `): Boolean = activeRootPackage == eventPackage` | killed by `새로 뜬 통화 화면이나 알람 화면은 바로 앞 화면으로 본다` |
| A53 | LockStabilitySafety.kt `): Boolean = isWindowStateChange \|\| activeRootPackage == eve` | `): Boolean = isWindowStateChange \|\| activeRootPackage != eve` | killed by `뒤로 간 다이얼러의 늦은 이벤트는 앞 화면을 바꾸지 않는다` |
| A54 | LockStabilitySafety.kt `): Boolean = isWindowStateChange \|\| activeRootPackage == eve` | `): Boolean = isWindowStateChange \|\| activeRootPackage == eve` | killed by `뒤로 간 다이얼러의 늦은 이벤트는 앞 화면을 바꾸지 않는다` |
| A55 | LockSafetyDecisions.kt `"com.android.server.telecom", )  private val CALL_UI` | `)  private val CALL_UI` | killed by `callAndAlarmPackagesAreAlwaysAllowedWithoutCallState` |
| A56 | LockSafetyDecisions.kt `fun isInCallOnlyPackage(packageName: String?): Boolean = pac` | `fun isInCallOnlyPackage(packageName: String?): Boolean = pac` | killed by `통화 상태를 못 읽어도 오디오 모드가 보통이면 통화 중이 아니다` |
| A57 | DurationWheelState.kt `target = WheelMath.clampIndex(index, count, loop)` | `target = index` | killed by `휠이 지나가는 숫자는 고른 값을 바꾸지 않는다` |
| A58 | DurationWheelState.kt `val value: Int get() = WheelMath.wrap(target, count)` | `val value: Int get() = target` | killed by `휠이 지나가는 숫자는 고른 값을 바꾸지 않는다` |
| A59 | (line rewritten since) | | stale: no longer in the code |
| A60 | (line rewritten since) | | stale: no longer in the code |
| A61 | (line rewritten since) | | stale: no longer in the code |
| A62 | KoreanText.kt `now.toSecondOfDay() + seconds >= SECONDS_PER_DAY` | `now.toSecondOfDay() + seconds > SECONDS_PER_DAY` | killed by `끝 시각이 자정을 넘으면 내일을 붙인다` |
| A63 | KoreanText.kt `now.toSecondOfDay() + seconds >= SECONDS_PER_DAY` | `seconds >= SECONDS_PER_DAY` | killed by `끝 시각이 자정을 넘으면 내일을 붙인다` |
| A64 | KoreanText.kt `clock(now.plusSeconds(seconds))` | `clock(now.plusMinutes(seconds / 60))` | killed by `잠금 화면과 홈의 잠금 중 카드도 끝 시각이 자정을 넘으면 내일을 붙인다` |
| A65 | KoreanText.kt `fun endAt(now: LocalTime, minutes: Int): String = endAfter(n` | `fun endAt(now: LocalTime, minutes: Int): String = endAfter(n` | killed by `확인 시트와 잠금 카드는 24시간 잠금을 받아들인다` |
| A66 | AllowedAppSessionTracker.kt `launchGraceUntilMs = nowMs + graceMs } }  fu` | `launchGraceUntilMs = nowMs } }  fun isWithin` | killed by `전화 버튼으로 다이얼러가 뜨는 동안 잠깐 보이는 홈 화면은 잠금을 되돌리지 않는다` |
| A67 | AllowedAppSessionTracker.kt `launchingTargetPkg = pkg launchGraceUntilMs = no` | `launchGraceUntilMs = nowMs + graceMs` | killed by `전화 버튼으로 다이얼러가 뜨는 동안 잠깐 보이는 홈 화면은 잠금을 되돌리지 않는다` |
| A68 | AllowedAppSessionTracker.kt `launchingTargetPkg = pkg launchGraceUntilMs = no` | `state = State.IN_ALLOWED_APP(parentPkg = pkg, enteredAtMs = ` | killed by `전화 버튼으로 다이얼러가 뜨는 동안 잠깐 보이는 홈 화면은 잠금을 되돌리지 않는다` |
| A69 | DurationWheelState.kt `aims++` | `(deleted)` | killed by `늦게 온 확인은 새로 겨눈 휠을 되돌리지 않는다` |
| A70 | DurationWheelState.kt `seenAims != aims -> 0` | `(deleted)` | killed by `늦게 온 확인은 새로 겨눈 휠을 되돌리지 않는다` |
| A71 | DurationWheelState.kt `seenAims != aims -> 0` | `seenAims == aims -> 0` | killed by `24시간에서 분 휠을 돌려도 분은 00으로 돌아간다` |
| A72 | (line rewritten since) | | stale: no longer in the code |
| A73 | (line rewritten since) | | stale: no longer in the code |
| A74 | LockStabilitySafety.kt `setOf("android", "com.android.intentresolver")` | `setOf("android")` | killed by `전화 버튼으로 다이얼러가 뜨는 동안 잠깐 보이는 홈 화면은 잠금을 되돌리지 않는다` |
| A75 | LockStabilitySafety.kt `resolvedPackage?.takeIf { it !in CHOOSER_PACKAGES } ?: defau` | `resolvedPackage ?: defaultDialerPackage` | killed by `전화 버튼으로 다이얼러가 뜨는 동안 잠깐 보이는 홈 화면은 잠금을 되돌리지 않는다` |
| B01 | DurationWheelState.kt `loop -> WheelMath.shortestDelta(this.value, value, count)` | `!loop -> WheelMath.shortestDelta(this.value, value, count)` | killed by `휠이 지나가는 숫자는 고른 값을 바꾸지 않는다` |
| B02 | DurationWheelState.kt `loop -> WheelMath.shortestDelta(this.value, value, count)` | `loop -> value - this.value` | killed by `휠이 지나가는 숫자는 고른 값을 바꾸지 않는다` |
| B03 | DurationWheelState.kt `else -> value - target` | `else -> 0` | killed by `늦게 온 확인은 새로 겨눈 휠을 되돌리지 않는다` |

## Coverage of changed lines (JaCoCo, enabled locally only)

Pure code is 100 % covered:

| File | Lines covered |
|---|---|
| LockStabilitySafety | 18/18 |
| LockSafetyDecisions | 6/6 |
| AllowedAppSessionTracker | 6/6 |
| DurationWheelState | 64/64 |
| KoreanText | 3/3 |
| LockConfirmPolicy | 1/1 |

The services, `WheelSheet`, `Controls` and the screens are Android glue that no JVM test loads, so they show 0 %. In total that is 98/465 = 21.1 %.

## verify-gates (final run, base origin/main)

The spec gate only reads js/ts/py/feature test files, so on its own it prints:

```
✗ FIX   Gherkin 시나리오   시나리오 34개 · 테스트 연결 0개
결과: FIX 1 · FLAKY 0 · TODO 2 · WARN 2 · PASS 2 · ACK 0 → 끝 코드 1 (FIX · FLAKY · TODO 를 처리해야 끝나요)
```

The final run uses `--skip spec`. The scenario → test table above is the spec mapping.

```
verify-gates · 기준 origin/main · 바뀐 파일 28개 (소스 15 · 테스트 5 · 화면 5 · 의존성 0)
! WARN  테스트 조작         확인할 변경 1개 — 정당하면 보고서에 이유를 적어요
        WARN test-deleted app/src/test/java/pony/tothemoon/focusguard/ui/components/DurationKeypadStateTest.kt — 테스트 파일을 지웠어요 (단언 0개)
✓ PASS  단위 테스트         통과
- SKIP  바뀐 줄 커버리지      --unit 명령은 커버리지를 못 재요 — --tests 로 node --test 파일을 주면 재요
→ ACK   QA · e2e       화면 파일 5개가 바뀌었어요 — 실제 앱 e2e(컴퓨터 · 폰)를 --e2e 로 돌리고 화면을 찍어 봐요 — 넘긴 이유: Android app; the emulator is run only by the mission checker (common.md). Wheel chips/fling/24h minutes, the 내일 end time and the 전화 tap after a return are on its list
✓ PASS  비밀 키           더한 줄에 키 · 비밀번호 없음
→ ACK   접근성(axe)       화면 파일 5개가 바뀌었어요 — 바뀐 화면 주소를 --a11y-url 로 주거나, 로그인이 필요하면 e2e 안에서 ~/.claude/scripts/a11y-axe.mjs 의 axeCheck(page) 를 불러요 — 넘긴 이유: Compose screens, no web URL for axe; TalkBack adjustable semantics are covered by a unit scenario and checked on the emulator
! WARN  품질 지표          변경 19개 파일 · 1530줄 — 600줄 · 20파일을 넘어요. 나눌 수 있으면 나눠요 · 갈림길 많은 곳 1
        app/src/main/java/pony/tothemoon/focusguard/ui/components/WheelSheet.kt:1–482 갈림길 26 — 함수를 나누면 테스트하기 쉬워요

결과: FIX 0 · FLAKY 0 · TODO 0 · WARN 2 · PASS 2 · ACK 2 → 끝 코드 0 (모두 통과)
```

- WARN test-deleted: `DurationKeypadStateTest.kt` went with the keypad it tested.
- WARN size: the wheel component, its callers, docs and tests.
- ACK e2e / a11y: reasons as printed.
- Flaky tests: none seen.

## Independent reviews

Each review ran in a fresh agent that saw only the diff and the `.feature` file, not the reasoning behind the code.

**Review 1** (`origin/main..1692fcd`, high effort; CHANGES REQUIRED). All findings fixed in `d788a39`:

1. Both wheels built their update from a stale snapshot, so two reports in one frame overwrote each other. Fix: functional updates.
2. An unknown active window let a late dialer event count as the foreground and hide the lock again. Fix: a content change counts only when its window is the active one.
3. Every dialer event asked for the temporary allow again, because `isPhoneCallActive` stays false without a call. Fix: the clause is gone, and the watch loop marks a real call.
4. Without `READ_PHONE_STATE`, a silent ring was not seen as a call. Fix: an in-call-only screen counts.
5. (nit) An app could fake a call through the audio mode. Fix: when telephony is readable, only telephony decides.

A `/simplify` pass followed (`2bce443`): the wheel recomposes only when its item changes, and the in-call package list and the call-flag rule each live in one place.

**Checker round 1** (emulator; review and verify FAIL). The lock return passed on the device. These failed:

- The chips did not reach their value.
- A fast fling left 24시간 with the minutes at 51.
- The lock screen end time had no 내일.
- A tap on 전화 after a return was sometimes ignored.
- (nit) The sheet title and the button style did not match the mockup.

Red tests and fixes are in the table above. The sheet now looks like the mockup (`f535369`): the title is 직접 정하기, 취소 is text only, and 완료 is twice as wide. 완료 keeps the palette's on-accent colour, which matches the mockup's tokens (black on Vermillion, white on Electric Blue).

**Review 2** (`0512bc3..c2c0685`; CHANGES REQUIRED). Fixed in `8ffdb56` (red), `7b20a0a` and `8937c81`:

1. At 24:00, turning the minutes left them at 20. The 24시간 rule kept the value at 00, so nothing triggered a re-check. Fix: every aim bumps `WheelGoal.aims`, and the wheel re-checks after it.
2. A chip or 완료 during a fling used the value from before the fling. Fix: the state takes the target the moment the wheel aims.
3. A press that stopped a moving wheel without a tap left it between two items. Fix: it settles on the nearest item.

Nits fixed in the same commits: the chooser package as the grace target, and a launcher frame within a call's launch grace. One nit was skipped as harmless: a dialer launch that succeeds and then closes at once behaves the same as an allowed-app launch.

**Review 3** (`0512bc3..b14b75f`; APPROVED WITH SUGGESTIONS, nothing important). Its nits were fixed in `727ebe3`/`22f9a8e` and `db3ad31`:

- The Android 14 chooser package.
- The wheel aims inside the input event.
- A press checks whether its own drag happened (counter).
- The tick collector restarts when reduce motion changes.

Left as they are:

- Two fingers (one holding a wheel, one on 완료) can confirm a value other than where the wheel stops.
- The polite live region reads passing values. This was already true before.

## Not verified here

The emulator is run only by the mission checker. These are left for it:

- The Compose wiring of the wheel: chips 0:45 → 하루, 24:00 → 1시간, 8:51 → 30분; a fast fling to 24; turning the minutes at 24:00; a chip during a fling; catching a wheel.
- Haptics, the TalkBack swipe, and the drum's `rotationX` sign and `cameraDistance` units.
- The 내일 end time on the lock screen and the home card.
- A tap on 전화 right after a return; the real EmergencyDialer → HOME (on the checker's emulator the EmergencyDialer closes itself right away).
- The emergency wait sheet (5분–3시간) on a device.
