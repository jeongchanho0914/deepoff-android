# Testing

The stability feature spec is `docs/specs/stability.feature`. Each scenario maps to a JVM JUnit test with the same function name in `app/src/test/java/pony/tothemoon/core/safety/LockSafetyDecisionsTest.kt`. Android service code delegates policy decisions to these pure helpers so behavior can be covered without starting a device service in local unit tests.

Run the mission unit tests and Kotlin compilation from the repository root using the Gradle wrapper available in your environment and an `ANDROID_HOME` value for your Android SDK:

```text
<gradle-wrapper> -p . --no-daemon -q :app:testDebugUnitTest :app:compileDebugKotlin
```

For a stability node check, also run the mission verify-gates command against the feature spec. Device-only screen-off and incoming-call checks are performed by the mission verifier on its emulator. The mission supplies its shared wrapper and exact local SDK path to each worker.

The short-form feature spec is `docs/specs/shorts-block.feature`. Its scenarios map to the JUnit tests in `app/src/test/java/pony/tothemoon/core/web/` (`UrlNormalizerTest`, `ShortFormUrlRulesTest`, `BrowserSurfacesTest`, `ShortFormScreenDetectorTest`). The property tests there use seeded `java.util.Random` loops of 500 inputs, so a failure is reproducible. Real YouTube, Instagram, TikTok, Naver and Facebook screens can only be checked on a device or emulator where those apps are installed.
