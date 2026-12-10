# 프로필 캐릭터와 친구 알람

범위: `docs/specs/profile-alarm.feature`. 규칙 테스트는 `firestore-tests/test/profile-alarm-rules.test.cjs`, 단위 테스트는 `app/src/test/java/pony/tothemoon/core/friendalarm/`와 `core/safety/FriendAlarmLockPolicyTest.kt`예요.
비용은 0원이에요: Firebase Spark의 Firestore 규칙과 WorkManager·AlarmManager만 써요. 푸시(FCM 서버 전송)도 Cloud Functions도 없어요.

## 프로필 캐릭터

- 사용자는 열 가지 캐릭터(까망이·주홍이·아이보리·연어·복숭아·잿빛·불꽃·새싹·왕관·달무리) 중 하나를 골라요(설정 → 계정 → 캐릭터).
- 저장 값은 `users/{uid}.characterId`와 `publicProfiles/{uid}.characterId`예요. id는 `kkamangi, juhongi, ivory, yeoneo, boksunga, jaetbit, bulkkot, saessak, wanggwan, dalmuri`이고, 규칙이 이 열 개만 받아요(`validCharacterId`). 앱의 `ProfileCharacter`와 같은 목록인지 `ProfileCharacterTest`가 규칙 파일을 읽어 비교해요.
- 두 문서는 한 배치로 같이 써야 하고 값이 같아야 해요(규칙 `sameCharacter`). 동기화는 `merge` 쓰기라 고른 캐릭터가 지워지지 않아요.
- 친구는 친구 목록과 친구 상세에서 그 캐릭터를 봐요. 캐릭터를 고른 사용자는 사진 대신 캐릭터가 보여요(고른 쪽이 우선).

## 친구 알람

### 보내기
- 친구에게만 보내요. 규칙은 `users/{from}/friends/{to}`와 `users/{to}/friends/{from}`가 둘 다 있어야 받아요(한쪽이 친구를 끊으면 더 못 보내요).
- 내용은 문구 하나와 시각뿐이에요: `kind`(`preset`/`custom`), `text`(프리셋 id `wake·focus·rest·sleep·water` 또는 1~16자 직접 문구), `fireAt`, `createdAt`(서버 시각이어야 해요), `status`(`pending`으로 시작). 다른 필드는 모두 거부하므로 앱 이름이나 사용 기록은 실을 수 없어요.
- `fireAt`은 서버 시각 이후, 7일 이내예요. "지금"은 `fireAt = 서버 시각`이에요.
- 보낸 사람당 저장된 알람은 20개까지예요. Spark 규칙은 문서 수를 셀 수 없어서 문서 id를 `{uid}_0 … {uid}_19`(슬롯)로 제한했어요. 슬롯은 알람이 끝났을 때(`dismissed`/`missed`)나 울려야 할 시각이 하루 넘게 지났을 때만 다시 쓸 수 있어요. 보낸 사람은 끝났거나 오래된 알람만 지울 수 있어요(대기 중인 알람을 지웠다 다시 보내는 연타를 막아요). 시간당 전송 횟수 같은 속도 제한은 Spark 규칙으로 할 수 없어요(남은 위험은 `SECURITY-NOTES.md`).

### 받기: 푸시 없이, 그래서 지연이 있어요
받는 쪽 앱이 깨어 있을 때만 서버를 확인할 수 있어요.

| 종류 | 언제 울리나 |
| --- | --- |
| 시각 알람 | 받는 폰이 깨어 있을 때 가져와 `AlarmManager.setAlarmClock`으로 예약해요(정확한 시각, 시스템 알람 아이콘이 떠요, Doze에서도 울려요). 예약 뒤에는 인터넷이 없어도 울려요(문구와 보낸 사람을 폰에 저장해 둬요). |
| 지금 알람 | DeepOff 화면이나 잠금 화면이 켜져 있으면 실시간 리스너가 받아 바로 울려요. 그 밖에는 다음에 깨어날 때(앱 열기, 부팅, 약 15분 주기 점검) 울려요. |

깨어나는 순간은 네 가지예요: 앱 화면 켜짐, 부팅(저장해 둔 예약을 다시 걸고 서버 확인), 패키지 업데이트·시간 변경, 약 15분 주기 점검(WorkManager).
- 주기 점검은 WorkManager 최소 간격(15분)이고, 인터넷이 있고 배터리가 부족하지 않을 때만 돌아요. 시스템이 점검 시간을 모아 실행하므로 실제로는 더 드물 수 있어요. 로그인하지 않았으면 아무것도 안 해요.
- 실시간 리스너는 `FriendAlarmLivePolicy`가 정해요: 화면이 켜져 있고 DeepOff 화면 또는 잠금 오버레이가 보일 때만 붙고, 화면이 꺼지면 바로 떼요(잠든 동안 연결을 유지하지 않아요).
- 그래서 보낸 사람 화면은 솔직하게 말해요: "예약됨", "아직 전달 안 됨", "전달됐어요", "껐어요", "5분 뒤 다시 울려요", "시간이 지나 울리지 못했어요".

### 중복·만료
`FriendAlarmPolicy`가 정해요(JUnit으로 검증):
- 이미 같은 시각으로 예약된 알람은 그대로 둬요. 시각이 바뀌면 다시 예약해요. 이미 울렸거나 껐거나 서버에서 끝난 알람은 울리지 않고 남은 예약을 취소해요.
- 울려야 할 시각에서 30분이 지난 알람은 울리지 않고 `missed`로 표시해요(늦게 울려 놀라게 하지 않아요).
- AlarmManager와 실시간 리스너가 같은 알람을 동시에 울리려 해도 한 번만 울려요(`shouldStartRing`).
- 다시 알림(5분)은 로컬에 다음 시각을 저장하고, 서버 상태는 `snoozed`로 바꿔요.

### 울림 화면과 집중 잠금
`FriendAlarmRingActivity`는 잠금 화면 위에 켜지고 화면을 켜요(`showWhenLocked`, `turnScreenOn`). 진짜 알람이라서 허용한 예외예요(예약 잠금 알림은 화면을 켜지 않아요). 큰 보낸 사람 캐릭터, 이름, 문구, 길게 밀어서 끄기, 5분 뒤 다시 알림, 끈 뒤 "일어났어요" 답장 한 번이에요. 전체 화면 알림(`USE_FULL_SCREEN_INTENT`)과 함께 시도하고, 오버레이 권한(이미 잠금에 필요)이 있으면 백그라운드에서도 바로 열려요.

집중 잠금 중에도 울려요: 잠금 오버레이(`LockScreenService`)는 `ACTION_ALLOW_FRIEND_ALARM_RING`을 받으면 비켜서고(`hideOverlayForTemporaryPackage`), 울림이 끝나면 `ACTION_RESTORE_OVERLAY`로 돌아와요. 잠금이 안 켜져 있으면 아무것도 건드리지 않아요. 울림 화면이 앞에서 벗어나는 순간(HOME·뒤로·최근 앱·화면 꺼짐) 아직 답하지 않은 알람은 5분 뒤 다시 알림으로 돌리고 오버레이를 바로 복원해요(HOME으로 잠금을 우회할 수 없어요). 화면이 앞에 계속 떠 있는 경우를 위해 10분 안전장치도 있어요. DeepOff 자신은 접근성 엔진·앱 잠금의 강제 종료 대상이 아니에요(`shouldForceStopPackage(..., ownPackage)`). 결정은 `core/safety/FriendAlarmLockPolicy.kt`, 실제 화면은 에뮬레이터에서 확인해요. 울림 화면은 저장된 테마를 따르고(`alarm-ring.html`), 디버그 빌드에서는 `--es screen alarm-ring`으로 샘플 울림을 볼 수 있어요(`docs/DESIGN_SYSTEM.md`). 보내기·목록 화면은 `ui/screens/GoalsAlarmsScreens.kt`예요.

## 남은 위험·한계
- 푸시가 없으니 "지금" 알람도 받는 폰이 깨어 있지 않으면 즉시 울리지 않아요(최대 약 15분, Doze에서는 더 길 수 있어요). 앱을 강제 종료했거나 배터리 최적화가 강하게 걸린 기기에서는 더 늦어요.
- 시간당 전송 횟수는 제한할 수 없어요. 다만 슬롯은 알람이 끝나야(받는 사람이 끄거나 놓친 뒤) 다시 쓰이므로, 연달아 보내는 속도는 받는 사람의 응답에 묶여요. 받는 사람은 친구를 끊어 막을 수 있어요.
- 보낸 사람은 자기가 보낸 알람 문서를 읽어요(상태 표시용). 받는 사람은 자기에게 온 알람만 읽고 상태·답장만 바꿔요.
