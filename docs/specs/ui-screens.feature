Feature: 확정 시안대로 다시 만든 앱 화면 (홈 카드 스택, 잠금 확인, 잠금·긴급 대기, 차단·예약·친구·프로필·목표·알람·설정)

  # 화면의 규칙은 Compose 밖의 순수 Kotlin 객체(focusguard/ui/screens/model/)에 있고,
  # 시나리오 제목은 같은 이름의 JUnit 테스트(app/src/test/java/pony/tothemoon/focusguard/ui/screens/model/)예요.
  # 화면 모습(3테마 × 어둡게/밝게)은 디버그 빌드의 화면 인텐트로 에뮬레이터에서 찍어 확인해요(docs/DESIGN_SYSTEM.md).

  # ---- c2: 잠금 확인 시트 (LockConfirmPolicyTest, DESIGN.md §9) ----

  Scenario: emergency on asks before locking with a short hold and a skip option
    Given 긴급 해제가 켜져 있고 "다음부터 묻지 않기"를 고른 적이 없어요
    When 지금 잠그기를 눌러요
    Then 확인 시트가 열리고 1.2초 길게 눌러야 잠기며 "다음부터 묻지 않기"가 보여요

  Scenario: emergency on with skip chosen locks without asking
    Given 긴급 해제가 켜져 있고 "다음부터 묻지 않기"를 골랐어요
    When 지금 잠그기를 눌러요
    Then 시트 없이 바로 잠가요

  Scenario: emergency off always asks with a longer hold, a warning and no skip option
    Given 긴급 해제가 꺼져 있어요(예전에 "다음부터 묻지 않기"를 골랐더라도)
    When 지금 잠그기를 눌러요
    Then 시트가 늘 열리고 2초를 눌러야 하며 "긴급 해제가 꺼져 있어요" 경고가 있고 묻지 않기 선택지는 없어요

  Scenario: holding to the end with skip checked stops asking next time
    Given 긴급 해제가 켜진 시트에서 "다음부터 묻지 않기"를 체크했어요
    When 끝까지 길게 눌러 잠가요
    Then "잠그기 전에 확인"이 꺼진 상태로 저장돼요

  Scenario: turning emergency unlock off brings the question back
    Given "잠그기 전에 확인"이 꺼져 있어요
    When 설정에서 긴급 해제를 꺼요
    Then "잠그기 전에 확인"이 다시 켜져요

  Scenario: the sheet summary names the end time, the scope and the early unlock wait
    Given 오후 8시 40분에 1시간 휴대폰 전체 잠금을 고르고 대기 시간은 30분이에요
    When 확인 시트를 만들어요
    Then 제목은 "1시간 잠글까요?", 줄은 "오후 9:40까지 · 휴대폰 전체", 일찍 풀려면 "1.2초 꾹 누르고 30분 기다리기"예요

  Scenario: the apps-only summary counts the chosen apps
    Given 고른 앱 4개만 잠가요
    When 확인 시트를 만들어요
    Then 잠겨요 줄은 "고른 앱 4개"이고 범위는 "고른 앱만"이에요

  Scenario: a scheduled lock started by hand uses its own title
    Given 예약 "업무 집중"을 손으로 지금 시작해요
    When 확인 시트를 만들어요
    Then 제목은 "업무 집중을 지금 시작할까요?"예요

  # ---- c1: 홈 카드 스택 (HomeCardsTest) ----

  Scenario: home cards are use, record, character and lock with lock in front by default
    Given 홈을 처음 열어요
    When 카드 순서를 정해요
    Then 사용 · 기록 · 캐릭터 · 잠그기 네 장이고 잠그기 카드가 맨 앞이에요

  Scenario: a requested front card rotates the stack without reordering it
    Given 디버그 인텐트가 기록 카드를 앞으로 요청해요
    When 카드 순서를 정해요
    Then 기록 · 캐릭터 · 잠그기 · 사용 순서예요

  Scenario: the character tab is named after the chosen character
    Given 프로필 캐릭터가 주홍이에요
    When 카드 탭 이름을 만들어요
    Then 세 번째 탭 이름이 "주홍이"예요

  Scenario: the lock card offers 30 minutes, 1 hour, 2 hours and a custom time
    Given 잠그기 카드를 열어요
    When 시간 칩을 그려요
    Then 30분 · 1시간 · 2시간 · 직접 이고 1시간이 골라져 있어요

  Scenario: a custom time replaces the custom chip label
    Given 직접 45분을 입력했어요
    When 시간 칩을 그려요
    Then 네 번째 칩이 "45분"으로 바뀌고 골라져 있어요

  # ---- c1: 잠그기 카드 그래프 (LockProjectionTest) ----

  Scenario: locking removes the usual use inside the lock window from today's expected total
    Given 지금 20시이고 오늘 2시간을 썼고 남은 시간에 보통 시간당 30분씩 써요
    When 1시간 잠그는 그래프를 계산해요
    Then 안 잠그면 4시간, 잠그면 3시간 30분, 30분 줄어요

  Scenario: a lock that runs past midnight only counts until midnight
    Given 지금 23시이고 2시간 잠가요
    When 그래프를 계산해요
    Then 잠금 구간은 자정까지만 세요

  Scenario: with no usual use the card says nothing changes
    Given 남은 시간에 보통 쓰는 시간이 없어요
    When 그래프를 계산해요
    Then 줄어드는 시간이 0이고 "변화 없음"이에요

  Scenario: the usual pattern spreads yesterday's rest of day over the hours left
    Given 어제 이 시각 뒤로 3시간을 더 썼어요
    When 지금 21시의 보통 패턴을 만들어요
    Then 21·22·23시에 시간당 1시간씩 나뉘어요

  # ---- c1: 예약 카드 (ScheduleTextTest) ----

  Scenario: a reservation card names its days, length and start time
    Given 평일 9시부터 11시, 또는 23시부터 다음 날 6시 예약이 있어요
    When 카드 글자를 만들어요
    Then "월–금", "2시간", "오전 9:00" / "7시간", "오후 11:00"이에요

  Scenario: a reservation's percent is the share of this week's runs kept to the end
    Given 이번 주 월요일은 끝까지 지켰고 화요일은 긴급 해제로 일찍 풀었어요
    When 수요일 10시에 지킨 비율을 계산해요
    Then 예정된 3번 중 1번이라 33%예요(손으로 건 잠금은 세지 않아요)

  Scenario: the next scheduled start reads today, tomorrow or a date
    Given 다음 예약 시작이 내일 오전 9시예요
    When 예약 화면 머리의 칩을 만들어요
    Then "내일 오전 9:00"이에요

  # ---- c2: 잠금 화면 · 긴급 해제 대기 (LockOverlayDisplayTest) ----

  Scenario: emergency off hides the hold button and shows the settings hint
    Given 긴급 해제가 꺼져 있어요
    When 잠금 화면 아래쪽을 정해요
    Then 길게 누르기 버튼이 없고 "긴급 해제를 꺼 두었어요 (설정에서 켤 수 있어요)"가 보여요

  Scenario: emergency on shows the hold-to-unlock button
    Given 긴급 해제가 켜져 있고 대기 중이 아니에요
    When 잠금 화면 아래쪽을 정해요
    Then "길게 눌러 일찍 풀기" 버튼이 1.2초 길게 누르기로 보여요

  Scenario: emergency call, phone and alarm are offered whatever the settings
    Given 긴급 해제가 켜져 있든 꺼져 있든, 대기 중이든 아니든
    When 항상 열린 버튼을 정해요
    Then 긴급전화 · 전화 · 알람 세 개예요

  Scenario: a running wait shows the countdown and a way back to focus
    Given 30분 대기 중 29분 40초가 남았어요
    When 대기 화면을 정해요
    Then "29:40"과 "30분이 지나면 풀려요", "계속 집중하기"가 보여요

  Scenario: a finished wait offers to unlock
    Given 대기가 끝났어요
    When 대기 화면을 정해요
    Then "지금 풀기"를 누를 수 있어요

  Scenario: the lock countdown uses minutes and seconds under an hour and hours above
    Given 남은 시간이 42분 17초, 또는 1시간 2분 3초예요
    When 카운트다운을 써요
    Then "42:17", "1:02:03"이에요

  # ---- c1: 이번 주 · 막은 것 · 사용 카드 (WeekViewTest, BlockedTodayTest, UsageCardTest) ----

  Scenario: this week runs Monday to Sunday with today marked
    Given 오늘이 2026-12-09 수요일이에요
    When 이번 주를 만들어요
    Then 월~일 7칸이고 수요일이 오늘이며 제목은 "12월 7–13일"이에요

  Scenario: a day's ring fills with its focus time up to two hours
    Given 월요일 집중 1시간, 화요일 3시간이에요
    When 고리를 채워요
    Then 월요일은 절반, 화요일은 가득이에요(넘쳐도 가득)

  Scenario: blocked items keep today's newest first up to twenty
    Given 오늘 25번 막았어요
    When 막은 것 목록을 저장해요
    Then 최신 20개만 최신순으로 남아요

  Scenario: yesterday's blocked items are dropped at midnight
    Given 어제 막은 기록과 오늘 막은 기록이 있어요
    When 오늘 목록을 읽어요
    Then 오늘 것만 보여요

  Scenario: a damaged blocked log reads as empty
    Given 저장된 막은 것 기록이 깨졌어요
    When 읽어요
    Then 빈 목록이에요

  Scenario: the use card shows time left or over against the daily goal
    Given 하루 목표 3시간에 2시간 10분, 또는 3시간 25분을 썼어요
    When 사용 카드를 만들어요
    Then "50분 남았어요", 또는 "25분 넘었어요"예요

  Scenario: app rows list only apps with a goal, the most used first, at most three
    Given 목표가 있는 앱 4개와 목표 없는 앱이 있어요
    When 사용 카드의 앱 줄을 만들어요
    Then 목표 있는 앱 중 많이 쓴 순서로 3개만 나와요

  # ---- 에뮬레이터에서 확인(체커가 스크린샷으로): 단위 테스트가 아닌 화면 동작 ----
  # 홈 카드 스택 밀기·탭 전환, 확인 시트 길게 누르기와 잠금 화면 전환, 잠금 화면의 긴급전화·전화·알람 열기,
  # 긴급 해제 꺼짐 문구, 대기 화면, 차단·예약·친구·프로필·목표·알람 보내기/목록/울림·설정 화면의 3테마 × 어둡게/밝게.
