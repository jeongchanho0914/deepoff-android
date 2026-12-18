# v18 디자인 반영 (mission-2, node v18-ui)
# Mockup: design/v18 (CHANGES.md, "Round 2" included). Each scenario has a JUnit test with the same title.

Feature: v18 홈 카드 · 설정 스위치 · 긴급 해제 3분 · 첫 실행 밝게 + 딥 퍼플

  # ── c1: 홈 ──

  Scenario: home faces are ordered character, use, record, lock and open on the character
    Given 홈 카드 묶음이 있어요
    When 처음 홈을 열어요
    Then 알약 순서는 까망이 · 사용 · 기록 · 잠그기예요
    And 맨 앞 카드는 까망이예요 (알약 순서 = 카드 순서)

  Scenario: the first pill is named after the chosen character
    Given 고른 캐릭터 이름이 주홍이예요
    When 알약 이름을 만들어요
    Then 주홍이 · 사용 · 기록 · 잠그기예요

  Scenario: a requested front card rotates the stack without reordering it
    Given 디버그로 기록 카드를 앞에 두라고 했어요
    When 카드 순서를 만들어요
    Then 기록 · 잠그기 · 까망이 · 사용 순서로 돌기만 해요
    And 모르는 키는 무시해요

  Scenario: the character card button is a customize button named after the character
    Given 캐릭터 카드가 앞에 있어요
    When 버튼 이름을 만들어요
    Then "까망이 꾸미러 가기"예요 ("지금 잠그기"가 아니에요)

  Scenario: the card stage is as tall as the tallest face for every lock card shape
    Given 잠그기 카드 모양이 한 줄 막대 · 하루 타임라인 · 두 막대 중 하나예요
    When 카드 무대 높이를 정해요
    Then 네 면(사용은 앱 3개까지 보여 줄 때) 중 가장 큰 높이와 같아요
    And 어느 면도 무대보다 크지 않아요

  Scenario: the card stage height ignores the front face, the lock time and the lock type
    Given 카드 무대 높이가 정해졌어요
    When 앞 카드를 바꾸거나, 잠글 시간 · 잠글 범위를 바꾸거나, 이번 주에서 지금으로 돌아와요
    Then 무대 높이는 잠그기 카드 모양에만 달려 있어서 그대로예요 (알약 줄이 움직이지 않아요)

  Scenario: scrolling inside an overflowing card never swaps it
    Given 큰 글꼴이라 앞 카드 내용이 카드보다 길어서 카드 안에서 스크롤돼요
    When 카드 안 내용을 스크롤하고 손을 떼요
    Then 카드는 다음 면으로 넘어가지 않아요 (안쪽 스크롤이 먼저 가져간 끌기는 카드 넘기기가 아니에요)
    And 그냥 탭하거나 카드를 끌어 넘기는 동작은 그대로예요

  Scenario: home has no profile button, no reservation list and a centred view switch
    Given 홈 화면 코드예요
    When 머리 줄과 카드 아래를 봐요
    Then 왼쪽 위 프로필 버튼("내 프로필")이 없어요
    And 예약 잠금 목록과 "모두 보기"가 없어요
    And 지금/이번 주 스위치는 가운데, 종은 오른쪽에 있어요

  # ── c2: 설정 · 긴급 해제 · 테마 ──

  Scenario: settings no longer lists the usage goal and the apps open during a lock
    Given 설정 화면 코드예요
    When 잠금 묶음을 봐요
    Then "사용 목표"와 "잠금 중에도 열 앱" 줄이 없어요
    And 잠금 묶음에는 긴급 해제 사용과 잠그기 전에 확인이 남아 빈 묶음이 없어요
    And 사용 목표 화면은 홈 사용 카드의 목표 버튼으로, 열 앱은 차단 탭으로 여전히 열 수 있어요

  Scenario: each permission switch is on exactly when the permission is granted
    Given 휴대폰의 실제 권한 상태가 섞여 있어요 (어떤 것은 허용, 어떤 것은 아님)
    When 필요한 권한 줄을 만들어요
    Then 줄마다 스위치가 켜졌는지는 그 권한이 허용됐는지와 같아요
    And 접근성 서비스 · 정확한 알람 · 전화 권한 · 배터리 최적화 예외 · Shizuku 줄이 모두 있어요

  Scenario: the Shizuku switch is on only when Shizuku is running and allowed
    Given Shizuku가 설치 안 됨 · 실행 안 됨 · 권한 필요 · 준비됨 중 하나예요
    When Shizuku 줄을 만들어요
    Then 준비됨일 때만 켜져 있어요

  Scenario: tapping a permission switch opens its phone settings screen
    Given 권한 스위치가 켜져 있거나 꺼져 있어요
    When 스위치를 눌러요
    Then 그 권한의 휴대폰 설정 화면을 열어요
    And 스위치 상태는 실제 권한을 다시 읽을 때까지 바뀌지 않아요 (줄은 권한 상태로만 만들어져요)

  Scenario: a granted battery exception opens the list where it can be turned off
    Given 배터리 최적화 예외가 허용돼 있어요
    When 스위치를 눌러 끄려고 해요
    Then 배터리 최적화 목록 화면을 열어요 (허용 요청 창이 아니에요)
    And 허용 안 됐으면 허용 요청 창을 열어요

  Scenario: permission switches carry the settings helper line
    Given 필요한 권한 묶음이에요
    When 묶음 아래를 봐요
    Then "켜거나 끄면 휴대폰 설정 화면이 열려요"라고 써 있어요

  Scenario: a new install waits three minutes for emergency unlock
    Given 긴급 해제 값이 저장된 적이 없어요
    When 설정을 읽어요
    Then 긴급 해제는 켜져 있고 3분 기다려요
    And 저장소가 쓰는 읽기 함수도 같은 값을 줘요

  Scenario: a saved emergency wait is kept after the update
    Given 예전 버전에서 5분 · 10분 · 30분 · 45분 · 60분 · 180분 중 하나를 저장했어요
    When 업데이트 뒤 설정을 읽어요
    Then 저장한 값을 그대로 써요
    And 저장한 켜짐/꺼짐도 그대로예요

  Scenario: an install updated from an older version keeps the 30-minute wait it had
    Given 예전 버전을 쓰던 휴대폰이라 기다리는 시간을 저장한 적 없이 30분(예전 기본값)을 써 왔어요
    When v18로 업데이트하고 처음 열어요
    Then 30분을 한 번 저장해서 계속 30분 기다려요
    And 새로 설치한 휴대폰이나 이미 값을 저장한 휴대폰은 건드리지 않아요

  Scenario: the emergency wait chips are 3, 10, 30 minutes and custom
    Given 설정 › 긴급 해제의 기다리는 시간이에요
    When 칩을 만들어요
    Then 3분 · 10분 · 30분 · 직접이에요
    And 프리셋이 아닌 값(45분)은 직접 칩에 그 값으로 보여요

  Scenario: a custom emergency wait stays between three minutes and three hours
    Given 휠로 직접 고른 값이 범위 밖이에요
    When 저장하거나 읽어요
    Then 3분보다 짧으면 3분, 3시간보다 길면 3시간이에요

  Scenario: every emergency wait copy follows the setting
    Given 긴급 해제 기다리는 시간이 3분이에요 (또는 저장한 다른 값)
    When 설정 도움말 · 잠그기 확인 시트 · 긴급 해제 대기 화면을 만들어요
    Then 모두 그 값을 말해요 ("길게 눌러 풀면 3분 기다려요", "1.2초 꾹 누르고 3분 기다리기", "3분이 지나면 풀려요")
    And 긴급 해제 정책의 기본 기다림도 3분이에요

  Scenario: a fresh install opens in light mode with the deep purple theme
    Given 화면 설정이 저장된 적이 없어요
    When 테마를 읽어요
    Then 밝게 + 딥 퍼플이에요 (설정 › 화면에서 밝게와 딥 퍼플이 선택돼 보여요)

  Scenario: a saved theme and mode are kept
    Given 버밀리언 + 시스템, 또는 블루 + 어둡게를 저장했어요
    When 테마를 읽어요
    Then 저장한 그대로예요
    And 저장했다가 다시 읽어도 같아요

  Scenario: the old dark switch still decides the mode when no mode was saved
    Given 예전 어둡게 스위치만 저장돼 있어요
    When 테마를 읽어요
    Then 켜짐이면 어둡게, 꺼짐이면 밝게예요 (색은 저장이 없으니 딥 퍼플)
