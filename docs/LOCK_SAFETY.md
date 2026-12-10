# Lock safety behavior

## Screen and power controls

Phone lock overlays do not request that Android keep the display on. Accessibility enforcement and app-to-front requests run only while `PowerManager.isInteractive` is true. Screen-off broadcasts cancel shade and grayscale work; delayed checks confirm the screen is still interactive before issuing system UI actions. Power-menu events pass through so Android can finish shutdown or restart.

Only a changed rotation or real size on the powered-on default display relayouts the lock overlay. Timer rendering and service watchdog work run at no more than one-second intervals and skip their active work while the display is off.

## Calls, alarms, and system packages

Incoming call and alarm UI is allowed without relying on phone-state permission. The current default dialer, alarm-clock intent handlers, home launcher, and input method are resolved from Android. Known system call and clock packages are also protected. These packages, Google Play services, Samsung AOD/dynamic lock, Android dreams, and power-menu packages must not be force-stopped.

A friend alarm (`FriendAlarmRingActivity`) is treated like a call or the clock app: a real alarm that must be heard. During an active lock the lock overlay steps aside for it only while the ring screen is in front: leaving it (HOME, back, recents, screen off) snoozes the alarm and restores the overlay at once (10-minute safety timeout as a backstop); DeepOff itself is never force-stopped. See [FRIEND_ALARMS.md](FRIEND_ALARMS.md).

Onboarding requests `READ_PHONE_STATE` when it has not already been granted. This permission supports call-state tracking; call and alarm UI exceptions do not depend on it.

### Coming back after 긴급전화, 전화 and 알람

The lock overlay steps aside for the emergency dialer, the phone shortcut, the alarm shortcut and any call or alarm screen, and comes back as soon as the home launcher or any package that is not allowed is in front (`LockStabilitySafety.shouldRestoreAfterTemporaryAllow`). A dialer on screen is not a call (`shouldMarkPhoneCallActive`): when telephony can be read (`READ_PHONE_STATE`) only it decides, so no app can fake a call through the audio mode. Without that permission a ringing or in-call audio mode (`MODE_RINGTONE`, `MODE_IN_CALL`, call screening or redirect; needs no permission) or an in-call-only screen (`incallui`, `server.telecom`: a silent ring leaves the audio mode normal) counts, so an incoming call is never covered. During a real call the launcher stays usable; the watch loop keeps `isPhoneCallActive` in step with the phone. A content-change event from a dialer or clock counts only when its window is the active one (`isSystemSurfaceEventInForeground`): a late event from a dialer already behind the launcher, or one that arrives mid-transition, cannot hide a lock that just came back, and an already-allowed dialer is not asked for again on every event. Before this, the EmergencyDialer marked the lock as "in a call", and HOME left the launcher usable until another app opened. Scenarios: [specs/wheel-dialer.feature](specs/wheel-dialer.feature); the real dialer, HOME and calls are checked on the emulator.

The 전화 and 긴급전화 buttons give the dialer the same 1.8 s launch grace an allowed app gets (`AllowedAppSessionTracker.startLaunchGrace`): the launcher frame between the lock and the dialer is a transition, not HOME. It is only the grace, not an allowed-app session, so the dialer cannot hand over to another app. With no default dialer the intent resolves to the system chooser (`android`, `com.android.intentresolver`), which never gets the grace (`dialerLaunchPackage`).

## Reservations and boot

Reservation reminders post a notification on the existing reminder channel. Tapping it opens DeepOff; delivery does not start an activity or wake the screen. A failed reservation activation still disables a one-time reservation or schedules the next repeating occurrence.

Credential-encrypted storage is initialized only after `UserManager.isUserUnlocked` becomes true. If the process starts during Direct Boot, credential-storage work is deferred until unlock.

## Lock service recovery

Phone-lock start requires overlay permission before its active timer is saved. Foreground-service start rejection is contained and logged. A restarted app-lock service only completes app-lock timers. Pomodoro breaks use a small banner, and the screen overlay is published only after `WindowManager.addView` succeeds.

Shizuku grayscale restoration writes the saved daltonizer state only when the current state still matches the grayscale state DeepOff applied. This preserves user changes made while DeepOff was active.

## Reboot-proof remaining time

While a phone lock, app lock, dumb-phone lock or block-settings lock runs, DeepOff saves its remaining time with the monotonic clock (`ElapsedCheckpoint`: remaining ms, `elapsedRealtime`, wall time, `BOOT_COUNT`). The accessibility service saves it every minute, on screen-off and on shutdown; the lock service saves it on start; the first restore after a reboot re-anchors the lock to the new boot.

- Same boot: the wall clock is never read, so moving it forward or back changes nothing.
- After a reboot: uptime since boot always counts. Time the device was off counts only from the wall clock, only when Android's automatic time is on (`Settings.Global.AUTO_TIME`), never when the clock went backwards, and at most 12 hours per reboot. A wall-clock jump can never unlock at once: up to 5 minutes of the real remaining time stays and counts down with uptime.
- A lock without a saved checkpoint (older record) keeps the previous wall-clock fallback.
- Locks always count down with uptime, so none can become permanent.

## Reservations while another lock is active

A reservation alarm carries its scheduled start time. If Doze delivers it late, the lock ends at the scheduled end time instead of running the full duration from now; an alarm delivered after the scheduled end starts nothing. `ReservationPriority` decides whether a reservation may start: an indefinite active lock (a dumb-phone lock without an end time) is never replaced, a weaker lock never replaces a stronger one (phone lock > dumb phone > app lock), and the same strength replaces an active lock only when it lasts longer. The boot-time catch-up for reservations already in progress uses the same rule.

## Emergency unlock wait

The phone-lock screen keeps the emergency call button and adds a wait-based emergency unlock. Pressing and holding for 1.2 seconds starts a 30-minute wait; holding again while waiting does not restart it; tapping the countdown cancels it. When the wait ends a tap on "지금 해제하기" ends the lock. The wait is saved with the lock and uses the same checkpoint math, so it survives a reboot and cannot be skipped by changing the clock. The session is saved in history with `endedEarly = true` (database version 7), so it is a broken session and does not count toward the streak. Calls, the dialer and alarms stay reachable the whole time.

