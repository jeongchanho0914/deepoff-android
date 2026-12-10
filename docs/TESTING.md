# Testing / 테스트 안내

## Spec-to-test convention

Each Gherkin scenario in `docs/specs/<node>.feature` maps to one test with the same title: a JVM JUnit function name in backticks, or a Firestore rules `it("...")`. The stability spec is `docs/specs/stability.feature` (tests in `app/src/test/java/pony/tothemoon/core/safety/LockSafetyDecisionsTest.kt`). Android service code delegates policy decisions to pure helpers so behavior can be covered without starting a device service in local unit tests.

The time-engine feature spec is `docs/specs/time-engine.feature`. Its scenarios map to `ElapsedCheckpointRemainingTest` (reboot and clock math), `ReservationPriorityTest` (late alarms and lock priority) and `EmergencyUnlockWaitTest` (the emergency wait state machine and early-unlock history), all JVM JUnit tests under `app/src/test/java/pony/tothemoon/`. The emergency button, the reboot behaviour and the late alarm on a real device are verified by the mission checker on its emulator.

## 배포·업데이트 시나리오

`docs/specs/distribution.feature`의 시나리오는 `app/src/test/java/pony/tothemoon/focusguard/update/UpdatePolicyTest.kt`의 같은 제목 테스트로 실행돼요(에셋 선택, 버전 비교, SHA-256 판정, 서명 인증서 판정, 요청 헤더에 Authorization 없음). 소개 페이지는 `site/e2e`의 Playwright 스크립트(`cd site/e2e && npm install && npm test`)로 390px·1280px에서 확인해요.

## Firestore 규칙

규칙 변경과 프로필 경로 변경은 로컬 Firestore 에뮬레이터에서 검증합니다.

규칙 테스트 전에 한 번 `npm ci --prefix firestore-tests`로 테스트 의존성을 설치해요.

```sh
npm ci --prefix firestore-tests
npx firebase-tools@latest emulators:exec --only firestore --project demo-deepoff "npm test --prefix firestore-tests"
```

에뮬레이터 테스트는 `docs/specs/security.feature`의 규칙 시나리오(JUnit은 `security-android.feature`)를 같은 제목의 테스트로 실행합니다. 규칙을 약하게 만든 복사본으로 돌리는 방법은 `firestore-tests/README.md`를 보세요.

## Android 단위 테스트

프로필 동기화 payload, 친구 코드 형식, 사용자 이름 선점 정책, 인증 입력 검증은 JVM 단위 테스트로 확인합니다. Run the unit tests and Kotlin compilation from the repository root using the Gradle wrapper available in your environment and an `ANDROID_HOME` value for your Android SDK:

```text
<gradle-wrapper> -p . --no-daemon -q :app:testDebugUnitTest :app:compileDebugKotlin
```

For a stability node check, also run the mission verify-gates command against the feature spec. Device-only screen-off and incoming-call checks are performed by the mission verifier on its emulator. The mission supplies its shared wrapper and exact local SDK path to each worker.

The short-form feature spec is `docs/specs/shorts-block.feature`. Its scenarios map to the JUnit tests in `app/src/test/java/pony/tothemoon/core/web/` (`UrlNormalizerTest`, `ShortFormUrlRulesTest`, `BrowserSurfacesTest`, `ShortFormScreenDetectorTest`). The property tests there use seeded `java.util.Random` loops of 500 inputs, so a failure is reproducible. Real YouTube, Instagram, TikTok, Naver and Facebook screens can only be checked on a device or emulator where those apps are installed.

The profile character and friend alarm spec is `docs/specs/profile-alarm.feature`. Rules scenarios run in `firestore-tests/test/profile-alarm-rules.test.cjs` (its own emulator project id `demo-deepoff-alarm`, because `node --test` runs the files in parallel and `clearFirestore` is per project). JUnit scenarios live in `app/src/test/java/pony/tothemoon/core/friendalarm/` (`ProfileCharacterTest`, `FriendAlarmPolicyTest`, `FriendAlarmSlotsTest`, `FriendAlarmTextTest` with `FriendAlarmTimingTest`, `FriendAlarmLivePolicyTest`) and `core/safety/FriendAlarmLockPolicyTest`. The ring screen over an active DeepOff lock, the full-screen alarm and the status-bar alarm icon are device behaviour: the mission checker runs them on an emulator. verify-gates cannot read `.kt` tests, so run it with `--skip spec` and keep the scenario → test table in the PR.

The usage-goals feature spec is `docs/specs/usage-goals.feature`. Its scenarios map to JVM tests in `app/src/test/java/pony/tothemoon/core/usage/` (`UsageAggregatorTest` fed with fake events, `UsageCategoriesTest`, `FocusHistoryTest`, `UsageSnapshotCacheTest` with a fake `UsageSource` and clock, `UsageGoalsCodecTest`, `EmotionEngineTest` boundaries, `DayBoundaryTest` for KST and DST, `GoalNotificationPolicyTest` for throttling) and `core/safety/EmergencyUnlockGateTest` (the on/off refusal, using fake settings and a fake wait store). The Android glue (`UsageRepository`, `GoalStageNotifier`, the DataStore stores, `LockController` wiring) has no JVM test; the real `UsageStatsManager`, the notification and the usage-access settings page are checked on a device or emulator by the mission checker. Time-zone cases use explicit `ZoneId`s (`Asia/Seoul`, `America/Sao_Paulo`, `America/New_York`), so they pass on any machine's local zone.

## 디자인 시스템 시나리오

`docs/specs/ui-foundation.feature`의 시나리오는 같은 제목의 JVM JUnit 테스트로 실행돼요: `app/src/test/java/pony/tothemoon/focusguard/ui/theme/`의 `DeepOffTokensTest`(팔레트·대비)와 `ThemeSettingsAndPolicyTest`(설정 코덱·유리·모션), 그리고 `ui/components/`의 `CharacterLogicTest`, `StackMathTest`. 화면에 그려지는 모습(테마 전환, 유리, 캐릭터 움직임, 카드 드래그)은 디버그 빌드의 디자인 갤러리(`docs/DESIGN_SYSTEM.md`)를 에뮬레이터에서 열어 확인해요. 각 컴포넌트 파일에는 `@Preview`도 있어요.

`docs/specs/wheel-dialer.feature`의 시나리오는 같은 제목의 JVM JUnit 테스트예요: `ui/components/DurationWheelStateTest`(휠 범위·24시간 분 고정·분 휠 순환·튕김 멈춤 칸·눌러 이동·칩·읽어주기), `ui/screens/model/LockEndTextTest`("내일" 끝 시각·24시간 확인 시트·카드 그래프), `core/safety/TemporaryAllowReturnTest`(긴급전화·전화·알람 뒤 잠금 복귀와 통화 판정). 첫 시나리오는 main에서 실패하던 다이얼러 버그 재현이에요. 실제 긴급 다이얼러→HOME, 통화 중 HOME, 햅틱 틱, TalkBack 위아래 쓸기, 휠 모양은 에뮬레이터에서 확인해요(디버그 갤러리 `--es section wheel`, `--ez sheet true`). verify-gates는 `.kt` 테스트를 읽지 못해요. 휠은 지나가는 숫자를 상태에 쓰지 않고, 겨눈 값만 넘기며 겨눌 때마다 다시 확인하는 규칙을 `WheelGoal`로 떼어 JVM에서 시험해요. Compose 연결 자체는 에뮬레이터에서 봐요. 빨간 테스트, 수동 변이, 독립 리뷰 기록은 `docs/specs/wheel-dialer-verification.md`에 있어요.

`docs/specs/ui-screens.feature`의 시나리오는 같은 제목의 JVM JUnit 테스트예요: `app/src/test/java/pony/tothemoon/focusguard/ui/screens/model/`의 `LockConfirmPolicyTest`(확인 시트 규칙), `HomeCardsTest`(카드 순서·칩), `LockProjectionTest`(잠그면 줄어드는 시간), `LockOverlayDisplayTest`(긴급 해제 꺼짐 표시·항상 열린 세 버튼·대기 화면), `WeekViewTest`, `BlockedTodayTest`, `UsageCardTest`, `ScheduleTextTest`. 화면 모양은 에뮬레이터에서 디버그 화면 갤러리(`--ez sample true --es screen <이름>`, `docs/DESIGN_SYSTEM.md`)로 두 테마 이상 찍어 확인해요. verify-gates는 `.kt` 테스트를 읽지 못하니 `--skip spec`으로 돌리고 시나리오 → 테스트 표는 PR에 둬요. 랜딩 페이지는 `site/e2e`(`npm test`)로 확인해요.

`docs/specs/release-polish.feature`의 시나리오는 같은 제목의 JVM JUnit 테스트예요: `ui/screens/model/OnboardingTermsTest`(중립 베타 약관), `release/ReleaseCopyScanTest`(앱 소스·`site/`·`docs/`·README에 학교 전용·배포 금지 문구가 다시 들어오면 실패), `ui/screens/model/AppBlockScreenTest`(앱 잠금 차단 화면: 앱 이름·아이콘·끝 시각·세 버튼), `LockOverlayDisplayTest`(대기보다 잠금이 먼저 끝나면 그 시각), `LockEndSyncTest`(확인 시트 끝 시각 = 잠금 화면 끝 시각), `ui/components/HoldGestureTest`(길게 누르기 시간 상태 기계), `ui/screens/StageSampleTest`(샘플 `stage` 인자와 단계 문구). 실제 누르기 느낌, 시트 드래그와의 충돌, 차단 화면 모양은 에뮬레이터에서 확인해요. 빨간 테스트, 수동 변이, 독립 리뷰 기록은 `docs/specs/release-polish-verification.md`에 있어요.
