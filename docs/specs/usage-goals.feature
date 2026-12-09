Feature: 기기 안에서 계산하는 사용 시간, 목표 대비 감정 5단계, 단계 알림, 긴급 해제 켜기/끄기

  # 모든 시나리오 제목은 같은 이름의 JUnit 테스트(app/src/test/java/pony/tothemoon/...)로 실행돼요.
  # 사용 기록은 이 기기를 떠나지 않아요(업로드 없음). 백그라운드 폴링도 없어요.

  # ---- c1: 사용 시간 집계 (core/usage/UsageAggregatorTest) ----

  Scenario: sumsForegroundTimePerAppFromEvents
    Given 유튜브가 10:00 에 앞으로 나왔다가 10:20 에 뒤로 갔어요
    When 하루 사용 시간을 집계해요
    Then 유튜브는 20분이고 오늘 합계도 20분이에요

  Scenario: screenOffClosesOpenSessions
    Given 앱이 앞에 있는 채로 화면이 꺼졌어요
    When 집계해요
    Then 화면이 꺼진 시각까지만 세어요

  Scenario: stillOpenSessionCountsUpToNow
    Given 앱이 아직 앞에 있어요
    When 지금 시각까지 집계해요
    Then 지금까지의 시간이 더해져요

  Scenario: sessionIsSplitAcrossHourBuckets
    Given 10:50 부터 11:20 까지 쓴 세션이 있어요
    When 시간대별 24칸으로 집계해요
    Then 10시 칸은 10분, 11시 칸은 20분이에요

  Scenario: hourlyBucketsUseTheLocalZoneNotUtc
    Given 서울 시간 00:30 에 쓴 세션이 있어요
    When 서울 시간대로 집계해요
    Then 0시 칸에 들어가요(UTC 15시 칸이 아니에요)

  Scenario: overlappingAppsCountOnceInTheTotal
    Given 분할 화면처럼 두 앱이 같은 10분을 겹쳐 앞에 있었어요
    When 집계해요
    Then 앱별로는 각각 10분이고 합계는 10분이에요

  Scenario: eventsBeforeTheWindowAreClamped
    Given 어제 밤부터 이어진 세션이 있어요
    When 오늘 0시부터 집계해요
    Then 0시 이후만 세어요

  Scenario: emptyEventsGiveAnEmptyAggregate
    Given 이벤트가 하나도 없어요
    When 집계해요
    Then 합계 0, 앱별 비어 있음, 24칸 모두 0이에요

  Scenario: ownAppIsExcludedFromUsage
    Given DeepOff 앱 자신이 앞에 있던 시간이 있어요
    When 집계해요
    Then 앱별·합계·시간대에서 빠져요

  Scenario: springForwardDayKeepsTwentyFourBuckets
    Given 서머타임이 시작하는 날이에요
    When 집계해요
    Then 시간대 칸은 24개이고 사용한 시간은 하나도 사라지지 않아요

  Scenario: yesterdaySameTimeWindowEndsAtTheSameWallClockTime
    Given 오늘 15:30 이에요
    When 어제 같은 시각까지의 구간을 구해요
    Then 어제 0시부터 어제 15:30 까지예요(서머타임 날도 벽시계 기준이에요)

  # ui-screens 후속 수정(리뷰 지적): 활동별 짝 맞추기, 시작 시점에 이미 앞에 있던 앱
  Scenario: switching activities inside one app keeps the app session open
    Given 인스타그램 안에서 피드가 멈추고(PAUSED) 스토리가 열린(RESUMED) 뒤에 피드가 늦게 STOPPED 돼요
    When 집계해요
    Then 스토리가 닫힐 때까지 한 세션으로 30분을 세요(늦은 STOPPED 가 세션을 일찍 닫지 않아요)

  Scenario: a background event without an activity name closes every activity of that app
    Given 활동 이름 없이 앱 전체가 뒤로 가는 이벤트가 와요
    When 집계해요
    Then 그 앱의 모든 활동이 그 시각에 닫혀요

  Scenario: an app already in front before the window counts from the window start
    Given 어제 23:30 에 앞으로 나온 앱이 아직 앞에 있어요
    When 오늘 0시부터 00:40 까지 집계해요
    Then 40분이 0시 칸에 들어가요

  # ---- c1: 앱 종류 (core/usage/UsageCategoriesTest) ----

  Scenario: koreanAppOverrideBeatsTheSystemCategory
    Given 카카오톡은 시스템 분류가 소셜이에요
    When 종류를 정해요
    Then 메신저예요

  Scenario: systemCategoriesMapToVideoAndSocial
    Given 시스템 분류가 영상 또는 소셜이에요
    When 종류를 정해요
    Then 각각 영상, SNS예요

  Scenario: unknownAppIsOther
    Given 분류도 목록도 없는 앱이에요
    When 종류를 정해요
    Then 기타예요

  Scenario: categoryMinutesAreSummedPerCategory
    Given 영상 앱 2개와 메신저 앱 1개를 썼어요
    When 종류별로 합쳐요
    Then 영상은 두 앱의 합, 메신저는 한 앱의 값이에요

  # ---- c1: 잔디(최근 15주 집중 시간) (core/usage/FocusHistoryTest) ----

  Scenario: sessionCrossingMidnightIsSplitBetweenTwoDays
    Given 23:30 에 시작해 00:30 에 끝난 집중 세션이 있어요
    When 날짜별로 나눠요
    Then 첫날 30분, 다음날 30분이에요

  Scenario: historyHasOneHundredFiveDaysEndingToday
    Given 세션이 하루만 있어요
    When 15주 이력을 만들어요
    Then 105칸이고 마지막 칸이 오늘이며 세션 없는 날은 0분이에요

  Scenario: historyIgnoresSessionsOlderThanFifteenWeeks
    Given 16주 전 세션이 있어요
    When 이력을 만들어요
    Then 어느 칸에도 들어가지 않아요

  Scenario: historyNeverCountsTimeAfterNow
    Given 지금(20:00)보다 늦게 끝나는 것으로 기록된 세션이 있어요
    When 이력을 만들어요
    Then 지금까지의 시간만 세어요

  # ---- c1: 캐시와 갱신 (core/usage/UsageSnapshotCacheTest) ----

  Scenario: refreshWithinOneMinuteReusesTheCachedSnapshot
    Given 방금 집계했어요
    When 59초 뒤에 다시 요청해요
    Then 사용 기록을 다시 읽지 않아요

  Scenario: refreshAfterOneMinuteReadsAgain
    Given 방금 집계했어요
    When 60초 뒤에 다시 요청해요
    Then 사용 기록을 다시 읽어요

  Scenario: forcedRefreshBypassesTheCache
    Given 방금 집계했어요
    When 강제로 요청해요
    Then 바로 다시 읽어요

  Scenario: missingUsageAccessGivesEmptySnapshotWithoutQuerying
    Given 사용 정보 접근 권한이 없어요
    When 요청해요
    Then 사용 기록을 읽지 않고 권한 없음 표시가 있는 빈 결과예요

  Scenario: cacheIsDroppedAtLocalMidnight
    Given 23:59:30 에 집계했어요
    When 00:00:10 에 요청해요
    Then 1분이 안 지났어도 새 날로 다시 읽어요

  Scenario: an app in front since before midnight counts from midnight
    Given 앱이 어제 23:30 부터 앞에 있고 자정 뒤로는 이벤트가 없어요
    When 00:40 에 오늘 스냅샷을 만들어요
    Then 자정보다 6시간 앞까지 이벤트를 읽어서 그 앱을 40분으로 세요

  # ---- c1: 목표 저장 (core/datastore/UsageGoalsCodecTest) ----

  Scenario: goalsRoundTripThroughTheStoredString
    Given 하루 목표와 앱별 목표가 있어요
    When 저장 문자열로 바꿨다가 되돌려요
    Then 같은 목표예요

  Scenario: damagedStoredGoalsFallBackToDefaults
    Given 저장된 문자열이 깨졌어요
    When 읽어요
    Then 기본 목표(하루 3시간)로 돌아가요

  Scenario: nonPositiveGoalsAreDropped
    Given 0분이나 음수 목표가 들어왔어요
    When 정리해요
    Then 그 목표는 없는 것으로 봐요

  # ---- c1: 감정 5단계 (core/usage/EmotionEngineTest) ----

  Scenario: belowEightyPercentIsCalm
    Given 하루 목표 100분 중 79분을 썼어요
    When 단계를 정해요
    Then 0단계 평온이에요

  Scenario: eightyPercentIsStageOne
    Given 하루 목표 100분 중 80분을 썼어요
    When 단계를 정해요
    Then 1단계 눈치예요

  Scenario: reachingTheGoalIsStageTwo
    Given 하루 목표를 정확히 채웠어요
    When 단계를 정해요
    Then 2단계 언짢음이에요

  Scenario: twentyNineMinutesOverStaysStageTwo
    Given 목표를 29분 넘겼어요
    When 단계를 정해요
    Then 아직 2단계예요

  Scenario: thirtyMinutesOverIsStageThree
    Given 목표를 30분 넘겼어요
    When 단계를 정해요
    Then 3단계 화남이에요

  Scenario: sixtyMinutesOverIsStageFour
    Given 목표를 60분 넘겼어요
    When 단계를 정해요
    Then 4단계 폭발이에요

  Scenario: twoExceededAppGoalsIsStageFour
    Given 앱 목표 두 개를 모두 넘겼어요
    When 단계를 정해요
    Then 하루 합계와 상관없이 4단계예요

  Scenario: oneExceededAppGoalFollowsItsOwnOverage
    Given 유튜브 목표 40분을 17분 넘겼어요
    When 단계를 정해요
    Then 2단계예요(30분 넘기면 3단계)

  Scenario: worstOfTotalAndPerAppWins
    Given 하루 합계는 1단계이고 한 앱은 3단계예요
    When 단계를 정해요
    Then 3단계예요

  Scenario: noGoalsMeansCalm
    Given 목표가 하나도 없어요
    When 단계를 정해요
    Then 0단계예요

  Scenario: lineNamesTheWorstAppAndMinutesOver
    Given 유튜브 목표 40분을 17분 넘겼어요
    When 한 줄 문구를 만들어요
    Then "유튜브 목표 40분을 17분 넘었어요" 예요

  Scenario: lineFallsBackToTheDailyGoal
    Given 앱 목표는 지켰지만 하루 목표를 17분 넘겼어요
    When 한 줄 문구를 만들어요
    Then 하루 목표를 넘은 분을 말해요

  Scenario: praiseWhenYesterdayStayedWithinGoals
    Given 어제 하루 합계와 앱별 사용이 모두 목표 안이었어요
    When 칭찬 여부를 정해요
    Then 칭찬이에요

  Scenario: noPraiseWhenYesterdayHadNoDataOrWentOver
    Given 어제 기록이 없거나 목표를 넘겼어요
    When 칭찬 여부를 정해요
    Then 칭찬이 아니에요

  # ---- c1: 자정 초기화 (core/usage/DayBoundaryTest) ----

  Scenario: dayKeyFlipsAtLocalMidnightInSeoul
    Given 서울 시간 23:59:59 와 00:00:00 이에요
    When 날짜 키를 구해요
    Then 서로 다른 날이에요(UTC 날짜가 아니라 서울 날짜예요)

  Scenario: nextMidnightIsDstSafe
    Given 자정이 사라지는 서머타임 날(상파울루)이에요
    When 다음 자정을 구해요
    Then 존재하는 첫 시각(01:00)이고 24시간을 더한 값이 아니에요

  # ---- c2: 단계 알림 (core/usage/GoalNotificationPolicyTest) ----

  Scenario: risingToStageOneNotifiesOnce
    Given 오늘 알림을 아직 안 보냈어요
    When 1단계가 돼요
    Then 알림을 보내요

  Scenario: sameStageNeverRepeats
    Given 1단계 알림을 이미 보냈어요
    When 다시 1단계로 평가해요
    Then 보내지 않아요

  Scenario: lowerStageNeverNotifiesAndSameStageAgainStaysQuiet
    Given 3단계 알림을 보낸 뒤 목표를 늘려 2단계로 내려갔다가 다시 3단계가 돼요
    When 평가해요
    Then 같은 3단계는 반복하지 않아요

  Scenario: notificationsAreAtMostOnePerFifteenMinutes
    Given 14분 전에 알림을 보냈어요
    When 단계가 올라요
    Then 보류하고, 15분이 지나면 보내요

  Scenario: noNotificationDuringAnActiveLock
    Given 잠금이 진행 중이에요
    When 단계가 올라요
    Then 보내지 않고 기록도 남기지 않아요

  Scenario: calmNeverNotifies
    Given 0단계예요
    When 평가해요
    Then 보내지 않아요

  Scenario: newDayStartsOver
    Given 어제 4단계 알림을 보냈어요
    When 오늘 1단계가 돼요
    Then 보내요

  Scenario: copyGetsFirmerPerStageWithoutInsults
    Given 1~4단계 알림 문구가 있어요
    When 문구를 읽어요
    Then 디자인 시안의 해요체 문구이고 단계마다 달라요

  # ---- c2: 긴급 해제 켜기/끄기 (core/safety/EmergencyUnlockGateTest) ----

  Scenario: emergencyUnlockDefaultsToOnWithThirtyMinutes
    Given 설정을 바꾸지 않았어요
    When 설정을 읽어요
    Then 켜짐이고 대기 30분이에요

  Scenario: beginIsRefusedWhenEmergencyUnlockIsOff
    Given 긴급 해제가 꺼져 있어요
    When 비상 해제 대기를 시작해요
    Then 거절하고 대기는 저장되지 않아요

  Scenario: beginStartsAWaitOfTheConfiguredLengthWhenOn
    Given 긴급 해제가 켜져 있고 대기가 60분이에요
    When 대기를 시작해요
    Then 60분짜리 대기가 저장돼요

  Scenario: customWaitIsClampedToFiveMinutesThroughThreeHours
    Given 사용자 지정 대기를 1분 또는 500분으로 넣어요
    When 설정을 읽어요
    Then 5분 또는 180분이에요

  Scenario: completeIsRefusedWhenOffEvenAfterTheWait
    Given 대기가 이미 끝났는데 긴급 해제를 껐어요
    When 해제를 완료하려 해요
    Then 거절해요

  Scenario: callsAndAlarmsStayAllowedWhetherEmergencyUnlockIsOnOrOff
    Given 긴급 해제가 꺼져 있어요
    When 전화·알람 앱이 앞에 와요
    Then 잠금이 막지 않아요(항상 허용 판정은 이 설정과 무관해요)
