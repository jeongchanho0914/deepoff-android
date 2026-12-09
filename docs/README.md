# 문서 안내 (Documentation)

- [보안 변경과 남은 위험](SECURITY-NOTES.md)
- [보안 시나리오](specs/security.feature)
- [Lock safety behavior](LOCK_SAFETY.md): screen-off handling, system package exceptions, calls, alarms, reminders, and reboot initialization.
- [Stability feature spec](specs/stability.feature): regression scenarios for the stability node.
- [Short-form blocking and URL matching](SHORTS_BLOCK.md): URL normalization, in-app browser and PWA surfaces, short-form screen signatures.
- [Short-form blocking feature spec](specs/shorts-block.feature): scenarios mapped to the JUnit tests in `core/web/`.
- [Testing guide / 로컬 테스트 안내](TESTING.md): the local unit-test command and the spec-to-test convention.

Firestore 규칙을 바꾸면 `firestore-tests/`의 에뮬레이터 시나리오와 이 문서 색인을 함께 확인해 주세요.
