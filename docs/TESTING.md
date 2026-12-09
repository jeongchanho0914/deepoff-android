# Testing

The stability feature spec is `docs/specs/stability.feature`. Each scenario maps to a JVM JUnit test with the same function name in `app/src/test/java/pony/tothemoon/core/safety/LockSafetyDecisionsTest.kt`. The time-engine feature spec is `docs/specs/time-engine.feature`. Its scenarios map to `ElapsedCheckpointRemainingTest` (reboot and clock math), `ReservationPriorityTest` (late alarms and lock priority) and `EmergencyUnlockWaitTest` (the emergency wait state machine and early-unlock history), all JVM JUnit tests under `app/src/test/java/pony/tothemoon/`. The emergency button, the reboot behaviour and the late alarm on a real device are verified by the mission checker on its emulator.

Android service code delegates policy decisions to these pure helpers so behavior can be covered without starting a device service in local unit tests.

Run the mission unit tests and Kotlin compilation from the repository root using the Gradle wrapper available in your environment and an `ANDROID_HOME` value for your Android SDK:

```text
<gradle-wrapper> -p . --no-daemon -q :app:testDebugUnitTest :app:compileDebugKotlin
```

For a stability node check, also run the mission verify-gates command against the feature spec. Device-only screen-off and incoming-call checks are performed by the mission verifier on its emulator. The mission supplies its shared wrapper and exact local SDK path to each worker.
