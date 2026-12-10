# 사용 시간 · 목표 · 감정 단계 · 긴급 해제 설정

사용 기록과 목표는 **이 기기 안에서만** 계산하고 저장해요. 서버나 친구에게 보내지 않아요(친구에게는 집중 시간만 보여요). 시나리오는 [`specs/usage-goals.feature`](specs/usage-goals.feature)이고, 각 시나리오는 같은 이름의 JUnit 테스트로 실행돼요(`core/usage/*Test`, `core/safety/EmergencyUnlockGateTest`).

## 사용 시간 (`core/usage`)

- `UsageAccess`: `PACKAGE_USAGE_STATS` 권한 확인과 설정 화면 딥링크. 기존 권한 화면(설정 › 필요한 권한, 온보딩)이 이걸 써요.
- `UsageAggregator`(순수 함수): 앞/뒤/화면 꺼짐 이벤트 → 앱별 시간, 오늘 합계, 시간대별 24칸. 앞/뒤는 **활동(클래스)별로** 짝을 맞춰서, 한 앱 안에서 화면을 옮길 때 늦게 오는 STOPPED 가 세션을 일찍 닫지 않아요. 창 시작 전 이벤트는 시작 시각으로 당겨 세므로, 자정에 이미 앞에 있던 앱도 자정부터 세요(캐시는 창보다 6시간 앞부터 이벤트를 읽어요, `SEED_LOOKBACK_MS`). 겹친 앱(분할 화면)은 합계에 한 번만 세어요. DeepOff 자신은 빼요. 시간대 칸은 현지 시계 기준이라 KST·서머타임 모두 안전해요.
- `UsageCategories`: 영상·SNS·메신저·기타. 안드로이드 `ApplicationInfo.category`를 쓰되, 카카오톡 같은 한국 앱은 작은 예외 목록이 우선해요.
- `UsageSnapshotCache` / `UsageRepository`: 한 번 계산한 결과(`UsageSnapshot`: 오늘 합계, 시간대별, 어제 같은 시각, 앱별, 종류별, 앱 이름, 어제 전체)를 **1분** 동안 재사용해요. 새 날, 시계 되감기, `force`는 바로 다시 계산해요. 권한이 없으면 아무것도 읽지 않고 빈 결과(`accessGranted=false`)를 줘요. 앱이 보이는 동안(`MainActivity.onResume`~`onPause`)에만 1분마다 갱신하고, 보이지 않을 땐 돌지 않아요.
- `FocusHistory` / `FocusHistoryRepository`: 잠금 세션 DB(`lock_usages`)로 최근 15주(105일) 날짜별 집중 분. 자정을 넘긴 세션은 날짜별로 나눠요.

## 목표 · 감정 단계

- `UsageGoalsStore`(DataStore `usage_goals`): 하루 합계 목표(기본 3시간)와 앱별 목표(기본: 유튜브 40·인스타그램 40·틱톡 20·네이버 30분). 0 이하는 "목표 없음"이에요.
- `EmotionEngine`(순수 함수): 0 평온(<80%) · 1 눈치(≥80%) · 2 언짢음(≥100%) · 3 화남(+30분) · 4 폭발(+60분 또는 목표를 **넘긴**(>) 앱이 2개 이상). 하루 합계와 앱별 중 가장 센 단계를 써요. 한 줄 문구("유튜브 목표 40분을 17분 넘었어요")와, 어제 목표를 지켰을 때의 칭찬 표시(`praise`)도 여기서 나와요.
- 자정 초기화: 사용량은 현지 자정(`DayBoundary`)부터 다시 세고, 알림 기록도 날짜가 바뀌면 처음부터예요. 서머타임으로 자정이 없거나 25시간인 날도 맞아요.
- UI는 `EmotionRepository.state`(StateFlow), `UsageRepository.snapshot`, `UsageGoalsStore.goalsFlow`, `FocusHistoryRepository.observe()`를 읽으면 돼요.

## 단계 알림

- `GoalNotificationPolicy`(순수 함수): 오늘 이미 보낸 가장 높은 단계보다 **오를 때만**, 15분에 최대 1번, 잠금이 진행 중이면 보내지 않고, 평온에서는 보내지 않아요. 보류된 알림은 기록하지 않아서 조건이 풀리면 다음 평가에서 가요.
- 문구(`GoalNotificationCopy`)는 디자인의 해요체 제목을 그대로 쓰고 한 줄은 감정 문구예요. 기존 코칭 알림 채널(`nudge_notification_channel`)로 보내고, "지금 잠그기" 동작은 홈을 `extra_goal_lock_now`와 함께 열어요.
- 평가는 앱이 보일 때와, 이미 등록돼 있는 `ACTION_TIME_TICK`(화면이 켜진 동안만 오는 1분 틱)에서만 해요. 새 알람·서비스·깨우기를 만들지 않고, 화면이 꺼져 있으면 돌지 않아요.

## 긴급 해제 켜기/끄기

- `EmergencySettingsStore`(DataStore `emergency_settings`): 켜짐(기본 켜짐)과 대기 길이(10·30·60분 또는 직접 5분~3시간, 기본 30분).
- `EmergencyUnlockGate`가 `LockController.beginEmergencyWait()`(꺼져 있으면 `null`을 돌려주고 아무것도 저장하지 않음)와 `completeEmergencyUnlock()`(꺼져 있으면 대기가 끝났어도 거절)을 지켜요. 이미 시작한 대기는 시작할 때의 길이를 유지해요.
- 긴급전화·전화·알람은 이 설정과 상관없이 늘 열려 있어요(`LockSafetyDecisions.isAlwaysAllowedPackage`는 이 설정을 받지 않아요).
- 긴급 해제가 꺼져 있으면 잠금 화면은 길게 누르기 버튼 대신 "긴급 해제를 꺼 두었어요 (설정에서 켤 수 있어요)"를 보여 줘요(`LockOverlayDisplay.control`).
- "잠그기 전에 확인"(`confirm_before_lock`, 기본 켜짐)도 같은 저장소에 있어요. 긴급 해제가 꺼져 있으면 항상 물어보고(2초 길게 누르기, "다음부터 묻지 않기" 없음), 긴급 해제를 끄면 이 값도 다시 켜져요(`LockConfirmPolicy`).

## 오늘 막은 것

접근성 서비스가 막을 때마다 `BlockedTodayStore`(SharedPreferences `blocked_today`)에 시각·패키지·종류(쇼츠·릴스·클립·앱·앱 안 브라우저·사이트)를 남겨요. 오늘 것만, 최대 20개를 보관하고 홈의 "이번 주 › 막은 것"에 보여 줘요. 이 휴대폰 밖으로 나가지 않아요. 앱 안 브라우저 검사는 차단 화면의 "앱 안 브라우저에서도 막기"(`in_app_browser_block`, 기본 켜짐)를 따라요.
