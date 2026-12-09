# 친구 승인 해제 (Friend-approved unlock)

잠금 중에 친구에게 해제를 요청하고, 친구 한 명이 승인하면 **그 잠금 세션만** 일찍 끝나요(비상 해제처럼 `endedEarly`로 기록). 30분 대기와 별개의 대안 경로이고, 긴급 통화·알람 허용 로직은 건드리지 않아요.

## 흐름

1. 잠금 화면(`LockScreenService`)의 "친구에게 해제 요청"에서 친구를 최대 5명 고르고 보내요. 요청은 10분 뒤 만료돼요.
2. 친구는 친구 화면(`FriendsLeaderboardScreen`)의 "해제 요청" 카드에서 남은 시간을 보고 승인·거절해요.
3. 요청자 기기는 승인된 요청이 **현재 잠금 세션**의 것이고, 만료 전에 승인됐고, 아직 쓰지 않은 것일 때만 해제해요(`FriendUnlockPolicy.decide`, `LockController.completeFriendApprovedUnlock`). 쓴 요청 ID는 해제 전에 `FriendUnlockLocalStore`에 저장해 재사용을 막아요.

## 데이터 (`unlockRequests/{requestId}`)

`requesterUid`, `lockSessionId`(`lock-<잠금 시작 시각 ms>`, 잠금을 시작할 때마다 새 값이고 뽀모도로 단계마다도 새로 시작해요), `recipients`, `status`(pending|approved|denied|expired), `createdAt`(서버 시간), `expiresAt`, 선택 `reason`(60자 이하), 승인 뒤 `approvedBy`·`approvedAt`. 앱 이름과 사용 기록은 규칙이 거부해요. 잠금 화면은 키보드를 받을 수 없는 오버레이라서 지금 UI는 사유를 입력받지 않아요(데이터와 규칙은 지원해요).

## 배터리

스냅샷 리스너는 (요청자) 요청을 기다리는 동안 화면이 켜져 있을 때만, (친구) 친구 화면이 보일 때만 돌아요. 화면이 꺼지면 리스너를 끄고, 켜지면 다시 붙어서 그 사이의 승인을 바로 받아요.

## 테스트

규칙은 `firestore-tests/test/friend-unlock.test.cjs`, 판단 로직은 `FriendUnlockPolicyTest`예요. 실행 방법은 [TESTING.md](TESTING.md)를 보세요. 규칙 배포는 [SECURITY-NOTES.md](SECURITY-NOTES.md)를 보세요.
