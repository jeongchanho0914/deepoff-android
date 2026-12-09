# 테스트 안내

## Firestore 규칙

규칙 변경과 프로필 경로 변경은 로컬 Firestore 에뮬레이터에서 검증합니다.

```sh
npx firebase-tools@latest emulators:exec --only firestore --project demo-deepoff "npm test --prefix firestore-tests"
```

에뮬레이터 테스트는 `docs/specs/security.feature`의 각 시나리오를 같은 제목의 테스트로 실행합니다.

## Android 단위 테스트

프로필 동기화 payload, 친구 코드 형식, 인증 입력 검증은 JVM 단위 테스트로 확인합니다. 이 저장소에는 Gradle wrapper가 포함되지 않았으므로 작업 환경에서 제공하는 wrapper를 사용합니다.
