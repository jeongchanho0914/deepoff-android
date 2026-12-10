# 문서 안내 (Documentation)

- [보안 변경과 남은 위험](SECURITY-NOTES.md)
- [보안 시나리오](specs/security.feature)
- [배포·업데이트 시나리오](specs/distribution.feature): 설치처 무관 실행, 토큰 없는 공개 업데이트 채널, SHA-256·서명 검사.
- [소개 페이지와 배포 안내](../site/README.md): 랜딩 페이지 게시 방법, 릴리스 만들기, 서명 키 관리.
- [Lock safety behavior](LOCK_SAFETY.md): screen-off handling, system package exceptions, calls, alarms, reminders, reboot initialization, reboot-proof remaining time, late reservations, and the emergency unlock wait.
- [Stability feature spec](specs/stability.feature): regression scenarios for the stability node.
- [Time engine feature spec](specs/time-engine.feature): scenarios for reboot/clock accuracy, late reservations, lock priority, and the emergency unlock wait.
- [Short-form blocking and URL matching](SHORTS_BLOCK.md): URL normalization, in-app browser and PWA surfaces, short-form screen signatures.
- [Short-form blocking feature spec](specs/shorts-block.feature): scenarios mapped to the JUnit tests in `core/web/`.
- [사용 시간·목표·감정 단계·긴급 해제 설정](USAGE_GOALS.md): 기기 안 사용 시간 계산, 목표, 감정 5단계, 단계 알림, 긴급 해제 켜기/끄기.
- [사용 시간·목표 시나리오](specs/usage-goals.feature): `core/usage/`와 `core/safety/EmergencyUnlockGateTest`의 JUnit 테스트와 같은 제목.
- [Design system](DESIGN_SYSTEM.md): Compose tokens (3 palettes × dark/light), theme settings, fonts, glass, motion, shared components and the debug design gallery.
- [Design system feature spec](specs/ui-foundation.feature): token, settings, emotion, tilt and stack scenarios mapped to the JUnit tests in `focusguard/ui/`.
- [Wheel picker and dialer return spec](specs/wheel-dialer.feature): the 시간/분 wheel (lock up to 24시간, "내일" end times) and the lock coming back after 긴급전화·전화·알람, mapped to `DurationWheelStateTest`, `LockEndTextTest` and `core/safety/TemporaryAllowReturnTest`.
- [Wheel picker and dialer return verification](specs/wheel-dialer-verification.md): red tests, scenario → test map, manual mutants, the independent reviews and what is left to the emulator.
- [App screens spec](specs/ui-screens.feature): lock-confirm rules, home cards, lock projection, lock overlay and wait display, week view, blocked log, usage card and schedule card, mapped to the JUnit tests in `focusguard/ui/screens/model/`. Screens, files, mockups and the screenshot gallery are in [Design system](DESIGN_SYSTEM.md#app-screens-uiscreens).
- [Testing guide / 로컬 테스트 안내](TESTING.md): the local unit-test command and the spec-to-test convention.

- [친구 동기화·권한 시나리오](specs/privacy-perms.feature): 친구가 있을 때만 올리는 집중 시간·잠금 상태, 사용 시간 필드 거부, 뺀 권한. 올리는 항목 표는 [SECURITY-NOTES](SECURITY-NOTES.md#서버에-올리는-것-privacy-perms), 권한 목록은 [PERMISSIONS](PERMISSIONS.md).
- [친구 동기화·권한 검증 기록](specs/privacy-perms-verification.md): 빨간 테스트, 변이, 독립 리뷰, 에뮬레이터에 남긴 확인.
- [프로필 캐릭터와 친구 알람](FRIEND_ALARMS.md): 캐릭터 저장, 친구에게만 보내는 알람, 푸시 없는 전달과 지연, 집중 잠금 중 울림.
- [프로필·알람 시나리오](specs/profile-alarm.feature): 규칙 에뮬레이터 테스트와 JUnit 테스트에 같은 제목으로 연결돼요.

Firestore 규칙을 바꾸면 `firestore-tests/`의 에뮬레이터 시나리오와 이 문서 색인을 함께 확인해 주세요.
