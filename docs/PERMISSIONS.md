# 권한 목록 (release 매니페스트)

릴리스 APK의 병합된 매니페스트에 들어가는 권한과 각각이 필요한 이유예요. 사용처는 2026-12-10 기준 `main`(release-polish 브랜치)에서 코드로 확인했어요.
"확인 필요"로 표시한 권한은 지금 코드에서 쓰는 곳을 찾지 못했어요. 운영자가 빼도 되는지 정해 주세요(이 브랜치에서는 매니페스트를 바꾸지 않았어요).

| 권한 | 왜 필요해요 | 어디서 써요 |
|---|---|---|
| `INTERNET` | 로그인, 친구 기능(Firestore), 업데이트 확인과 APK 내려받기 | Firebase, `AppUpdateManager` |
| `ACCESS_NETWORK_STATE` | 라이브러리(Firebase, WorkManager)가 연결 상태를 보려고 스스로 넣어요 | 매니페스트 병합(앱 매니페스트에는 없음) |
| `REQUEST_INSTALL_PACKAGES` | 웹에서 받은 APK의 자체 업데이트 설치 | `AppUpdateManager`, `ShizukuGrayscaleController`(설치 허용 appops) |
| `SYSTEM_ALERT_WINDOW` | 휴대폰 전체 잠금 화면과 차단 안내를 다른 앱 위에 띄워요 | `LockScreenService`, `FloatingBlockOverlay` |
| `FOREGROUND_SERVICE` | 잠금 중에 잠금 서비스가 계속 살아 있어야 해요 | `LockScreenService`, `AppLockService` |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Android 14+에서 위 서비스의 종류(`specialUse`, 집중 잠금) | 매니페스트 `foregroundServiceType="specialUse"` |
| `PACKAGE_USAGE_STATS` | 오늘 사용 시간, 사용 목표, 앞에 뜬 앱 확인(접근성이 꺼졌을 때 앱 잠금 폴백) | `UsageRepository`, `AppUsageCalculator` |
| `WRITE_SECURE_SETTINGS` | Shizuku로 접근성 서비스 자동 복구, 자동 시간 강제(시간 조작 우회 차단) | `ShizukuGrayscaleController` (사용자가 Shizuku로 직접 허용할 때만) |
| `QUERY_ALL_PACKAGES` | 잠글 앱 고르기, 다이얼러·알람 앱 찾기, 차단 화면의 앱 이름과 아이콘 | 앱 목록, `LockSystemPackageResolver`, `MainActivity` |
| `REORDER_TASKS` | **확인 필요.** `moveTaskToFront`를 쓰는 곳이 없어요. `FLAG_ACTIVITY_REORDER_TO_FRONT`에는 이 권한이 필요 없어요 | 없음 |
| `READ_PHONE_STATE` | 통화 중에는 잠금이 통화를 덮지 않게 통화 상태를 읽어요 | `LockScreenService`(`TelephonyCallback`), `LockStabilitySafety` |
| `SCHEDULE_EXACT_ALARM` | 예약 잠금을 정확한 시각에 시작·끝내요 | `LockScheduler`, `AlarmReceivers` |
| `RECEIVE_BOOT_COMPLETED` | 재부팅 뒤 진행 중인 잠금과 예약을 되살려요 | `BootReceiver` |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 배터리 최적화 예외를 요청해 잠금 서비스가 꺼지지 않게 해요 | 설정 화면(`AppShell`) |
| `POST_NOTIFICATIONS` | 잠금 서비스 알림, 목표 알림, 친구 알람 (Android 13+) | `MainActivity`가 처음에 요청 |
| `USE_FULL_SCREEN_INTENT` | 친구 알람을 잠긴 화면에서도 전체 화면으로 울려요 | `FriendAlarmRinger.setFullScreenIntent` |
| `VIBRATE` | 친구 알람 진동 | `FriendAlarmRingActivity` |
| `WAKE_LOCK` | 라이브러리(WorkManager, Firebase)가 작업 중 CPU를 잠깐 깨워요. 앱 코드는 직접 쓰지 않아요 | 매니페스트 병합에도 들어와요 |
| `CAMERA` | **확인 필요.** 매니페스트 주석은 "친구 QR 코드 스캔"이지만 지금 코드에 스캔 화면이 없어요(`zxing-android-embedded` 의존성만 남아 있어요). 빼면 의존성도 같이 빼는 게 좋아요 | 없음 |

## 운영자에게
- `CAMERA`와 `zxing-android-embedded`: QR 스캔을 다시 넣을 계획이 없으면 둘 다 빼는 걸 권해요. 권한 목록이 짧아지고 APK도 작아져요.
- `REORDER_TASKS`: 쓰는 곳이 없어 빼도 동작이 바뀌지 않을 거예요. 빼려면 에뮬레이터에서 잠금 복귀를 한 번 확인해 주세요.
- 서명 설정과 키는 이 저장소에 넣지 않아요.
