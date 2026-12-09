Feature: 친구 승인 해제 규칙 (Firestore)
  # Each scenario maps to an `it("...")` with the same title in firestore-tests/test/friend-unlock.test.cjs.
  # 요청에는 앱 이름·사용 기록이 없고, 승인은 한 번만, 만료 전에, 받은 친구만 할 수 있다.

  Scenario: 친구에게 해제 요청을 보내면 받은 친구가 승인하고 요청자가 승인 결과를 읽는다
    Given alice와 bob이 친구이고 alice가 잠금 중이다
    When alice가 bob에게 해제 요청을 보내고 bob이 승인하면
    Then alice는 같은 잠금 세션의 approved 요청을 읽고 승인 시각은 만료 시각보다 이르다

  Scenario: 친구는 받은 대기 요청을 목록으로 조회할 수 있다
    Given bob이 받는 목록에 든 대기 요청이 있다
    When bob이 recipients array-contains 쿼리로 조회하면
    Then 요청이 한 건 보인다

  Scenario: 요청자가 아닌 이름으로는 해제 요청을 만들 수 없다
    Given mallory가 alice 이름(requesterUid)으로 요청을 쓰면
    When 규칙이
    Then 거절하고, mallory 자신의 이름과 친구에게는 허용한다

  Scenario: 친구가 아닌 사용자에게는 해제 요청을 보낼 수 없다
    Given mallory는 alice의 친구가 아니다
    When alice가 mallory를 받는 사람에 넣거나 목록을 비우면
    Then 요청 전체가 거절된다

  Scenario: 이메일 인증이 안 된 사용자는 해제 요청을 만들 수 없다
    Given 이메일 인증이 안 된 alice가
    When 요청을 만들면
    Then 거절된다

  Scenario: 해제 요청에는 앱 이름이나 사용 기록을 넣을 수 없다
    Given 요청에 blockedApps, todayUsageMinutes 같은 키나 60자를 넘는 사유가 있으면
    When 규칙이
    Then 거절한다(허용된 키만 받는다)

  Scenario: 해제 요청의 생성 시각은 서버 시간이고 만료는 10분을 넘을 수 없다
    Given createdAt이 서버 시간이 아니거나 expiresAt이 10분을 넘거나 5분 미만이거나 status가 pending이 아니면
    When 요청을 만들 때
    Then 거절되고 올바른 요청만 허용된다

  Scenario: 받는 목록에 없는 사용자는 해제 요청을 승인할 수 없다
    Given dave는 alice의 친구지만 요청을 받지 않았고 mallory는 낯선 사람이다
    When dave, mallory, alice 본인이 승인하면
    Then 모두 거절된다

  Scenario: 만료된 해제 요청은 승인할 수 없다
    Given 생성 11분 지난 대기 요청이 있다
    When bob이 승인하면
    Then 거절된다

  Scenario: 만료 시각이 10분보다 길게 적혀 있어도 생성 10분 뒤에는 승인할 수 없다
    Given expiresAt이 1시간 뒤로 적힌 12분 지난 요청이 있다
    When bob이 승인하면
    Then createdAt + 10분 기준으로 거절된다

  Scenario: 이미 승인되거나 거절된 해제 요청은 다시 바꿀 수 없다
    Given approved 또는 denied인 요청이 있다
    When 다른 친구가 승인하거나 결정을 뒤집으면
    Then 거절된다(재사용 불가)

  Scenario: 승인에서는 상태와 승인자와 승인 시각만 바꿀 수 있다
    Given 대기 요청이 있다
    When bob이 잠금 세션·받는 사람·만료·승인자·승인 시각을 함께 바꾸거나 expired로 쓰면
    Then 거절되고 status·approvedBy·approvedAt만 바꾸는 승인은 허용된다

  Scenario: 친구 관계가 끊긴 뒤에는 해제 요청을 승인할 수 없다
    Given bob이 받는 목록에는 있지만 더는 alice의 친구가 아니다
    When bob이 승인하면
    Then 거절된다

  Scenario: 관련 없는 사용자는 해제 요청을 읽거나 조회할 수 없다
    Given alice가 bob에게 보낸 요청이 있다
    When mallory나 로그인 안 한 사용자가 읽거나 조회하면
    Then 거절되고 alice는 읽을 수 있다

  Scenario: 요청자는 기한이 지난 뒤에만 요청을 만료로 표시하고 삭제할 수 있다
    Given 방금 만든 요청과 11분 지난 요청이 있다
    When alice가 expired로 바꾸면
    Then 기한 전에는 거절, 후에는 허용되며 삭제는 요청자만 할 수 있다
