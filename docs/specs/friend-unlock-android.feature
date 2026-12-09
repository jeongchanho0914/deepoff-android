Feature: 친구 승인 해제 판단 (Android)
  # Each scenario maps to a JUnit test with the same title in
  # app/src/test/java/pony/tothemoon/core/safety/FriendUnlockPolicyTest.kt.
  # 승인은 현재 잠금 세션에서, 한 번만, 만료 전에 승인된 것만 잠금을 푼다.

  Scenario: 승인된 요청은 현재 잠금 세션에서만 해제된다
    Given 승인된 요청이 현재 잠금 세션 ID를 가졌다
    When 클라이언트가 판단하면
    Then 해제한다

  Scenario: 다른 잠금 세션의 승인은 해제하지 못한다
    Given 승인된 요청의 세션 ID가 현재 잠금과 다르다
    When 판단하면
    Then SESSION_MISMATCH로 거절한다

  Scenario: 이미 사용한 승인은 다시 해제하지 못한다
    Given 요청 ID가 사용한 목록에 있다
    When 판단하면
    Then ALREADY_USED로 거절한다

  Scenario: 대기 중이거나 거절된 요청은 해제하지 못한다
    Given 상태가 pending, denied, expired이다
    When 판단하면
    Then NOT_APPROVED로 거절한다

  Scenario: 만료 시각 이후에 승인된 요청은 해제하지 못한다
    Given 승인 시각이 만료 시각 이후이다
    When 판단하면
    Then 거절하고 1ms 전 승인은 허용한다

  Scenario: 만료 시각이 10분보다 길어도 생성 후 10분으로 제한된다
    Given expiresAt이 생성 후 30분으로 적혀 있다
    When 유효 기한을 구하면
    Then 생성 + 10분이다

  Scenario: 내 요청이 아니거나 승인자가 받는 친구가 아니면 해제하지 못한다
    Given 다른 사람의 요청이거나 승인자가 받는 목록에 없다
    When 판단하면
    Then 거절한다

  Scenario: 승인 시각이 없으면 해제하지 못한다
    Given approvedAt이 없다
    When 판단하면
    Then APPROVAL_TIME_MISSING으로 거절한다

  Scenario: 친구는 받은 대기 요청에만 만료 전에 응답할 수 있다
    Given 대기 요청이 있다
    When 친구 화면이 응답 가능 여부를 정하면
    Then 받은 친구만 만료 전에 응답한다

  Scenario: 남은 시간은 0 아래로 내려가지 않는다
    Given 대기 요청이 있다
    When 만료 후 남은 시간을 구하면
    Then 0이다

  Scenario: 사용한 요청 목록은 최근 50개만 남기고 중복을 넣지 않는다
    Given 요청을 60개 사용했다
    When 목록에 추가하면
    Then 최근 50개만 남고 중복이 없다

  Scenario: 사유는 60자로 줄이고 공백을 정리한다
    Given 긴 사유가 있다
    When 정리하면
    Then 60자 이하이고 공백이 정리된다

  Scenario: 잠금 세션 ID는 잠금을 시작할 때마다 다르다
    Given 잠금 시작 시각이 서로 다르다
    When ID를 만들면
    Then 서로 다르다
