# DeepOff Android (`v6.4.4-pro`)

Android focus, phone lock, app lock, website & short-form blocker, reservation scheduler, stats, and social accountability app.

## Build Notes
- Clone and build with the committed Gradle wrapper (Gradle 8.11.1, JDK 17+ and an Android SDK via `ANDROID_HOME` or `local.properties`):
  - `./gradlew :app:assembleDebug` (Windows: `gradlew.bat :app:assembleDebug`)
  - Check: `./gradlew -p . --no-daemon -q :app:testDebugUnitTest :app:compileDebugKotlin`
- The app is distributed as a direct APK download (not Play Store); see [`site/README.md`](site/README.md). Self-update reads the public GitHub Releases API without any token.
- Provide your own `app/google-services.json` for Firebase.

## 서버에 올리는 것
- 로그인하면 친구 기능에서 찾을 수 있게 닉네임·아이디·친구 코드(직접 고른 캐릭터·사진 포함)를 등록해요.
- 친구가 있을 때만 닉네임·캐릭터·집중 시간·잠금 상태(연속 일수 포함)를 올려요. 휴대폰 사용 시간과 앱 이름은 올리지 않아요.

## Documentation
- [Documentation index](docs/README.md)
- [Lock safety behavior](docs/LOCK_SAFETY.md)
- [Security notes and remaining risks](docs/SECURITY-NOTES.md)
- [Testing guide](docs/TESTING.md)
