Feature: 잠금 엔진의 절전, 통화·알람 통과, 재부팅 안정성

  Scenario: screenOffSkipsAccessibilityEventsAndAppBringingToFront
    Given 잠금 서비스가 실행 중이고 화면이 꺼져 있어요
    When 접근성 이벤트나 앱 전면 복귀 요청이 들어와요
    Then 전역 UI 동작과 앱 실행을 하지 않아요

  Scenario: powerMenuEventsPassThroughInsteadOfBeingDismissed
    Given 잠금 또는 바보폰 모드가 활성화되어 있어요
    When 전원 메뉴 이벤트가 감지돼요
    Then DeepOff가 전원 메뉴를 닫지 않고 시스템에 전달해요

  Scenario: keyguardRequiresVisibleAuthenticationNodes
    Given 시스템 이벤트의 클래스명에 Keyguard 문자열이 있어요
    When 해당 노드가 사용자에게 보이지 않아요
    Then 키가드 인증 예외로 분류하지 않아요

  Scenario: visibleQuickSettingsAreNotMistakenForKeyguard
    Given 화면에 보이는 노드에 실제 QuickSettings 패널이 있어요
    When 잠금 화면 분류를 실행해요
    Then 퀵 설정을 키가드 인증 화면으로 분류하지 않아요

  Scenario: keyguardAndAodPackagesAreNeverForceStopped
    Given AOD, 다이내믹 잠금, 꿈 화면 또는 전원 메뉴 패키지가 실행 중이에요
    When 강제 종료를 판단해요
    Then 해당 시스템 패키지를 종료하지 않아요

  Scenario: callAndAlarmPackagesAreAlwaysAllowedWithoutCallState
    Given PHONE_LOCK이 활성화되고 통화 상태 조회가 실패해요
    When 기본 다이얼러, InCall UI 또는 시계 앱이 열려요
    Then 통화·알람 앱을 잠금 차단에서 제외해요

  Scenario: dynamicDefaultDialerAlarmLauncherAndImeAreProtected
    Given 기기별 기본 다이얼러, 홈 앱, 현재 IME와 알람 핸들러가 확인돼요
    When 해당 패키지의 강제 종료 여부를 판단해요
    Then 확인된 패키지를 강제 종료하지 않아요

  Scenario: forceStopCooldownIsAtLeastTwoSeconds
    Given 같은 앱을 직전에 강제 종료했어요
    When 마지막 강제 종료 후 2초가 지나지 않았어요
    Then 다시 강제 종료하지 않아요

  Scenario: appLockPollingPausesWhenScreenOffAndBacksOffWithoutShizuku
    Given 앱 잠금 감시 서비스가 실행 중이에요
    When 화면이 꺼졌거나 Shizuku를 사용할 수 없어요
    Then 감시를 멈추거나 최소 1초 이상 간격으로 재시도해요

  Scenario: overlayPollingPausesWhenScreenOff
    Given 잠금 오버레이의 타이머와 복귀 감시가 실행 중이에요
    When 화면이 꺼져 있어요
    Then UI 갱신과 감시 작업을 초당 한 번보다 자주 실행하지 않아요

  Scenario: displayRelayoutRequiresDefaultOnDisplayAndChangedGeometry
    Given 표시 장치가 변경되었어요
    When 기본 디스플레이가 켜져 있고 회전 또는 크기가 바뀌었어요
    Then 잠금 오버레이를 다시 배치해요

  Scenario: phoneLockIsNotPersistedWithoutOverlayPermission
    Given PHONE_LOCK 시작을 요청했지만 오버레이 권한이 없어요
    When 활성 타이머 저장 여부를 결정해요
    Then 고아 잠금 타이머를 저장하지 않아요

  Scenario: restartedAppLockOnlyCompletesAppLockTimers
    Given 앱 잠금 서비스가 재시작되며 활성 PHONE_LOCK 타이머를 읽어요
    When 타이머의 차단 앱 목록이 비어 있어요
    Then PHONE_LOCK을 완료 처리하거나 세션을 해제하지 않아요

  Scenario: foregroundServiceStartFailureIsHandled
    Given Android가 포그라운드 서비스 시작을 거부해요
    When 잠금 시작을 시도해요
    Then 예외가 호출자까지 전파되지 않아요

  Scenario: repeatingReservationIsRescheduledWhenLockStartFails
    Given 반복 예약의 잠금 서비스 시작이 실패해요
    When 예약 알람 처리가 끝나요
    Then 실패와 관계없이 다음 예약을 등록해요

  Scenario: directBootDefersCredentialStorageUntilUserUnlocks
    Given 사용자 저장소가 아직 잠겨 있어요
    When Application이 부팅 중 시작돼요
    Then credential-encrypted 데이터 초기화는 사용자 잠금 해제 후 실행해요

  Scenario: phoneStatePermissionIsRequestedOnlyWhenMissing
    Given 온보딩을 완료하고 통화 상태 권한이 없어요
    When 기존 권한 흐름이 끝나요
    Then READ_PHONE_STATE 런타임 권한을 요청해요

  Scenario: reservationReminderUsesNotificationWithoutStartingActivity
    Given 예약 잠금 10분 전 미리 알림 알람이 도착해요
    When 알림을 전달해요
    Then 화면을 켜는 Activity 대신 기존 알림 채널에 알림을 게시해요

  Scenario: pomodoroBreakRestartUsesNonBlockingBanner
    Given 앱이 뽀모도로 휴식 단계에서 재시작돼요
    When 잠금 오버레이를 복구해요
    Then 전체 화면 터치 차단창 대신 작은 휴식 배너를 표시해요

  Scenario: overlayViewIsPublishedOnlyAfterAddSucceeds
    Given WindowManager가 오버레이 addView를 실패로 반환해요
    When 잠금 화면을 붙여요
    Then overlayView를 저장하지 않고 재시도해요

  Scenario: failedAppLaunchDoesNotPublishForegroundPackage
    Given 허용 앱 실행 요청이 실패해요
    When 현재 포그라운드 패키지를 갱신해요
    Then 실패한 앱을 포그라운드로 기록하지 않아요

  Scenario: userColorCorrectionIsRestoredOnlyAfterDeepOffChangesIt
    Given 사용자 색상 보정이 이미 설정되어 있어요
    When DeepOff가 흑백을 적용하고 나중에 복구해요
    Then DeepOff가 바꾼 상태만 원래 값으로 돌려요

  Scenario: keyguardExcludesNonAuthenticationSystemUiViewsAndDetectsVisibleQuickSettingsIds
    Given 화면에 KeyguardStatusBarView와 보이는 빠른 설정 뷰 ID가 함께 있어요
    When 키가드 예외 여부를 판정해요
    Then 비인증 Keyguard 뷰와 빠른 설정 패널을 키가드 인증 예외로 허용하지 않아요

  Scenario: powerMenuFollowUpAndDialogEventsBypassShadeAndLockSections
    Given 폰 잠금 또는 바보폰 보호가 활성화되어 있고 전원 메뉴가 열려 있어요
    When SystemUI 또는 전원 다이얼로그의 후속 이벤트가 들어와요
    Then 상단바 닫기와 잠금 차단 단계가 전원 메뉴를 닫거나 덮지 않고 통과해요

  Scenario: nullCallStateAloneDoesNotMarkPhoneCallActiveAndRepeatedOverlayAllowIsDeduped
    Given READ_PHONE_STATE 권한이 없고 통화 또는 알람 UI가 이미 오버레이를 숨기고 있어요
    When 빈 패키지로 통화 허용 요청이 오거나 같은 통화·알람 패키지의 이벤트가 반복돼요
    Then null callState만으로 통화 중으로 간주하지 않고 중복 허용 요청을 건너뛰어요

  Scenario: pomodoroBreakRestartCreatesNonBlockingBannerParamsBeforeAttach
    Given 앱이 뽀모도로 휴식 단계에서 오버레이를 처음 생성해요
    When addView 호출 전 창 레이아웃 사양을 계산해요
    Then 전체 화면 터치 차단 대신 포커스 없는 상단 배너 크기와 플래그를 생성해요

  Scenario: alarmReceiverOuterSafetyCatchesUnexpectedActionExceptions
    Given 예약 알람 외의 리시버 액션 처리 중 예외가 발생해요
    When 비동기 리시버 안전 래퍼가 실행돼요
    Then CancellationException을 제외한 예외를 잡아 크래시하지 않고 오류를 기록해요

  Scenario: failedDaltonizerApplyDoesNotRecordOriginalState
    Given WRITE_SECURE_SETTINGS 권한 부족 등으로 시스템 흑백 적용이 실패해요
    When 이후 복구 호출이 실행돼요
    Then 원래 달토나이저 상태를 저장하지 않아 사용자의 색상 보정 설정을 덮어쓰지 않아요

  Scenario: emergencyDialerLaunchFailuresDoNotHideOverlay
    Given 긴급 통화 액티비티 실행이 실패해요
    When 긴급 통화 전환 후 오버레이 숨김 여부를 결정해요
    Then 실행 실패 시 잠금 오버레이를 숨기지 않아요

