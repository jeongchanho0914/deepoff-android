# DeepOff Android (`v6.4.4-pro`)

Android focus, phone lock, app lock, website & short-form blocker, reservation scheduler, stats, and social accountability app.

## Build Notes
- Clone and build with the committed Gradle wrapper (Gradle 8.11.1, JDK 17+ and an Android SDK via `ANDROID_HOME` or `local.properties`):
  - `./gradlew :app:assembleDebug` (Windows: `gradlew.bat :app:assembleDebug`)
  - Check: `./gradlew -p . --no-daemon -q :app:testDebugUnitTest :app:compileDebugKotlin`
- The app is distributed as a direct APK download (not Play Store); see [`site/README.md`](site/README.md). Self-update reads the public GitHub Releases API without any token.
- Provide your own `app/google-services.json` for Firebase.

## Documentation
- [Documentation index](docs/README.md)
- [Lock safety behavior](docs/LOCK_SAFETY.md)
- [Security notes and remaining risks](docs/SECURITY-NOTES.md)
- [Testing guide](docs/TESTING.md)
