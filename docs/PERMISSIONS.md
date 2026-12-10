# 권한 목록 (release 매니페스트)

릴리스 APK의 병합된 매니페스트에 들어가는 권한과 각각이 필요한 이유예요. 사용처는 2026-12-10에 privacy-perms 브랜치에서 코드로 확인했어요.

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
| `READ_PHONE_STATE` | 통화 중에는 잠금이 통화를 덮지 않게 통화 상태를 읽어요 | `LockScreenService`(`TelephonyCallback`), `LockStabilitySafety` |
| `SCHEDULE_EXACT_ALARM` | 예약 잠금을 정확한 시각에 시작·끝내요 | `LockScheduler`, `AlarmReceivers` |
| `RECEIVE_BOOT_COMPLETED` | 재부팅 뒤 진행 중인 잠금과 예약을 되살려요 | `BootReceiver` |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 배터리 최적화 예외를 요청해 잠금 서비스가 꺼지지 않게 해요 | 설정 화면(`AppShell`) |
| `POST_NOTIFICATIONS` | 잠금 서비스 알림, 목표 알림, 친구 알람 (Android 13+) | `MainActivity`가 처음에 요청 |
| `USE_FULL_SCREEN_INTENT` | 친구 알람을 잠긴 화면에서도 전체 화면으로 울려요 | `FriendAlarmRinger.setFullScreenIntent` |
| `VIBRATE` | 친구 알람 진동 | `FriendAlarmRingActivity` |
| `WAKE_LOCK` | 라이브러리(WorkManager, Firebase)가 작업 중 CPU를 잠깐 깨워요. 앱 코드는 직접 쓰지 않아요 | 매니페스트 병합에도 들어와요 |

위 표는 `android.permission.*`만 담았어요. 릴리스 APK에는 라이브러리가 넣는 권한이 셋 더 있어요: `com.google.android.providers.gsf.permission.READ_GSERVICES`(Google 로그인 라이브러리), `moe.shizuku.manager.permission.API_V23`(Shizuku를 쓰는 사용자만 허용), 앱 안에서만 쓰는 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`(AndroidX). (2026-12-10 `aapt2 dump permissions`로 확인)

## 뺀 권한
- `CAMERA`: QR 스캔 화면이 없어서 뺐어요. `zxing-android-embedded` 의존성도 같이 지웠고, 카메라 `uses-feature`도 없어요. 라이브러리가 다시 넣지 못하게 매니페스트에 `tools:node="remove"`를 뒀어요.
- `REORDER_TASKS`: `moveTaskToFront`를 쓰는 곳이 없어 뺐어요(`FLAG_ACTIVITY_REORDER_TO_FRONT`에는 필요 없어요). 역시 `tools:node="remove"`예요.

## 서버로 나가는 데이터
`INTERNET` 권한으로 서버에 올리는 것은 [SECURITY-NOTES.md](SECURITY-NOTES.md#서버에-올리는-것-privacy-perms)에 있어요. 로그인하면 친구 검색용 닉네임·친구 코드를 등록하고, 친구가 있을 때만 닉네임·캐릭터·집중 시간·잠금 상태를 올려요. `PACKAGE_USAGE_STATS`로 읽은 사용 시간은 올리지 않아요.

## 운영자에게
- 서명 설정과 키는 이 저장소에 넣지 않아요.
