Feature: 재부팅·시계 변경·예약 지연에도 정확한 잠금 시간과 대기형 비상 해제

  # c1: 경과 시간 체크포인트 (BootSession.computeRemainingMillis)
  # 테스트: app/src/test/java/pony/tothemoon/focusguard/core/time/ElapsedCheckpointRemainingTest.kt

  Scenario: sameBootCheckpointCountdownIgnoresForwardAndBackwardWallClock
    Given 같은 부팅 세션에서 남은 1시간짜리 체크포인트가 저장되어 있어요
    When 벽시계를 하루 앞이나 뒤로 돌린 채 실제로 10분이 지나요
    Then 남은 시간은 정확히 50분이에요

  Scenario: rebootWithForwardClockJumpDoesNotUnlockInstantly
    Given 남은 2시간 체크포인트가 저장된 뒤 기기가 재부팅됐어요
    When 사용자가 벽시계를 3일 앞으로 돌렸어요
    Then 잠금이 즉시 풀리지 않고 짧은 유예 시간이 남아요

  Scenario: rebootWithBackwardClockNeverExtendsTheLock
    Given 남은 2시간 체크포인트가 저장된 뒤 기기가 재부팅됐어요
    When 벽시계가 체크포인트 시각보다 과거로 돌아가 있어요
    Then 남은 시간은 체크포인트 남은 시간에서 재부팅 후 가동 시간만 뺀 값이고 더 늘어나지 않아요

  Scenario: rebootWithPlausibleDowntimeSubtractsRealElapsedTime
    Given 신뢰할 수 있는 자동 시간이 켜진 기기에서 남은 5시간 체크포인트가 저장됐어요
    When 기기가 꺼져 있던 시간을 포함해 벽시계로 3시간이 지난 채 재부팅돼요
    Then 남은 시간은 약 2시간이에요

  Scenario: rebootDowntimeIsCappedSoItCannotDrainALongLock
    Given 남은 7일 체크포인트가 저장된 뒤 재부팅됐어요
    When 벽시계가 5일 앞이에요
    Then 빠지는 시간은 최대 허용 비가동 시간까지만이에요

  Scenario: rebootWithUntrustedWallClockCountsOnlyUptime
    Given 자동 시간이 꺼진 기기에서 남은 2시간 체크포인트가 저장됐어요
    When 재부팅 후 벽시계가 3시간 앞이에요
    Then 재부팅 후 가동 시간만 차감돼요

  Scenario: rebootWithoutCheckpointFallsBackToWallClock
    Given 체크포인트가 없는 기존 잠금이 재부팅됐어요
    When 남은 시간을 계산해요
    Then 기존처럼 종료 시각 기준 벽시계로 계산해요

  Scenario: checkpointNeverMakesLockPermanent
    Given 체크포인트 남은 시간이 있고 계속 가동돼요
    When 남은 시간만큼 가동 시간이 지나요
    Then 남은 시간은 0이에요

  # c2: 예약 지연 알람 + 바보폰 우선순위
  # 테스트: app/src/test/java/pony/tothemoon/core/alarm/ReservationPriorityTest.kt

  Scenario: lateAlarmEndsAtScheduledEndInsteadOfFullDuration
    Given 22:00 시작 1시간 예약이 Doze 때문에 22:20에 울렸어요
    When 남은 시간을 계산해요
    Then 40분이에요

  Scenario: lateAlarmPastScheduledEndDoesNotStartLock
    Given 1시간 예약이 시작 후 90분 지나서 울렸어요
    When 남은 시간을 계산해요
    Then 0이라서 잠금을 시작하지 않아요

  Scenario: alarmWithoutScheduledStartUsesFullDuration
    Given 알람에 예정 시각 정보가 없어요
    When 남은 시간을 계산해요
    Then 전체 시간이에요

  Scenario: scheduledStartInTheFutureIsNotShortenedOrExtended
    Given 예정 시각이 지금보다 미래예요 (벽시계 조작)
    When 남은 시간을 계산해요
    Then 전체 시간을 넘지 않아요

  Scenario: shortReservationDoesNotOverwriteIndefiniteDumbPhone
    Given 기간 없는(무기한) 바보폰 잠금이 켜져 있어요
    When 짧은 바보폰 예약이 울려요
    Then 덮어쓰지 않아요

  Scenario: shortPhoneLockReservationDoesNotOverrideIndefiniteDumbPhone
    Given 기간 없는 바보폰 잠금이 켜져 있어요
    When 짧은 폰 잠금 예약이 울려요
    Then 활성화하지 않아요

  Scenario: indefiniteDumbPhoneBlocksEvenWhenFiniteTimerIsActive
    Given 남은 20분의 폰 잠금과 무기한 바보폰이 함께 켜져 있어요
    When 5시간짜리 폰 잠금 예약이 울려요
    Then 무기한 잠금이 있으므로 활성화하지 않아요

  Scenario: reservationStrengthFollowsLockKind
    Given 바보폰, 뽀모도로, 앱 없는 폰 잠금, 앱 잠금 예약이 있어요
    When 예약의 강도를 정해요
    Then 각각 바보폰, 폰 잠금, 폰 잠금, 앱 잠금이에요

  Scenario: longerSameStrengthReservationExtendsActiveLock
    Given 남은 30분의 바보폰 잠금이 있어요
    When 2시간짜리 바보폰 예약이 울려요
    Then 활성화해요

  Scenario: shorterSameStrengthReservationDoesNotShortenActiveLock
    Given 남은 2시간의 앱 잠금이 있어요
    When 30분짜리 앱 잠금 예약이 울려요
    Then 활성화하지 않아요

  Scenario: strongerFiniteReservationUpgradesFiniteLock
    Given 남은 2시간의 앱 잠금이 있어요
    When 10분짜리 폰 잠금 예약이 울려요
    Then 활성화해요

  Scenario: weakerReservationNeverDowngradesActiveLock
    Given 남은 10분의 폰 잠금이 있어요
    When 5시간짜리 앱 잠금 예약이 울려요
    Then 활성화하지 않아요

  Scenario: reservationStartsWhenNothingIsActive
    Given 활성 잠금이 없어요
    When 예약이 울려요
    Then 활성화해요

  # c3: 대기형 비상 해제
  # 테스트: app/src/test/java/pony/tothemoon/core/safety/EmergencyUnlockWaitTest.kt

  Scenario: holdShorterThanThresholdDoesNotStartWait
    Given 비상 해제 버튼을 1.19초만 눌렀어요
    When 손을 떼요
    Then 대기가 시작되지 않아요

  Scenario: holdForThresholdStartsThirtyMinuteWait
    Given 비상 해제 버튼을 1.2초 눌렀어요
    When 길게 누르기가 완료돼요
    Then 30분 대기가 시작돼요

  Scenario: waitCountsDownAndUnlocksOnlyAfterThirtyMinutes
    Given 30분 대기가 진행 중이에요
    When 29분 59초가 지나요
    Then 아직 해제할 수 없고 1초 뒤에는 해제 가능해요

  Scenario: startingWaitAgainWhileWaitingKeepsOriginalDeadline
    Given 대기가 10분째 진행 중이에요
    When 길게 누르기를 다시 완료해요
    Then 대기가 처음부터 다시 시작되지 않아요

  Scenario: cancelClearsTheWait
    Given 대기가 진행 중이에요
    When 사용자가 취소해요
    Then 대기 상태가 없어지고 잠금이 그대로 유지돼요

  Scenario: waitSurvivesRebootWithoutResettingOrSkipping
    Given 대기 20분째에 체크포인트가 저장된 뒤 재부팅됐어요
    When 재부팅 후 5분이 지나요
    Then 남은 대기는 5분 정도이고 벽시계를 앞으로 돌려도 즉시 풀리지 않아요

  Scenario: waitIsNotAffectedByWallClockChangeInSameBoot
    Given 대기가 진행 중이에요
    When 같은 부팅에서 벽시계를 하루 앞으로 돌려요
    Then 대기 남은 시간은 변하지 않아요

  Scenario: emergencyUnlockIsRecordedAsEndedEarly
    Given 대기를 마치고 해제해요
    When 세션 기록을 만들어요
    Then 일찍 끝난 기록으로 표시되어 연속 달성에 포함되지 않아요
