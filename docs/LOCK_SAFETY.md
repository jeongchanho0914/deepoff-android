# Lock safety behavior

## Screen and power controls

Phone lock overlays do not request that Android keep the display on. Accessibility enforcement and app-to-front requests run only while `PowerManager.isInteractive` is true. Screen-off broadcasts cancel shade and grayscale work; delayed checks confirm the screen is still interactive before issuing system UI actions. Power-menu events pass through so Android can finish shutdown or restart.

Only a changed rotation or real size on the powered-on default display relayouts the lock overlay. Timer rendering and service watchdog work run at no more than one-second intervals and skip their active work while the display is off.

## Calls, alarms, and system packages

Incoming call and alarm UI is allowed without relying on phone-state permission. The current default dialer, alarm-clock intent handlers, home launcher, and input method are resolved from Android. Known system call and clock packages are also protected. These packages, Google Play services, Samsung AOD/dynamic lock, Android dreams, and power-menu packages must not be force-stopped.

Onboarding requests `READ_PHONE_STATE` when it has not already been granted. This permission supports call-state tracking; call and alarm UI exceptions do not depend on it.

## Reservations and boot

Reservation reminders post a notification on the existing reminder channel. Tapping it opens DeepOff; delivery does not start an activity or wake the screen. A failed reservation activation still disables a one-time reservation or schedules the next repeating occurrence.

Credential-encrypted storage is initialized only after `UserManager.isUserUnlocked` becomes true. If the process starts during Direct Boot, credential-storage work is deferred until unlock.

## Lock service recovery

Phone-lock start requires overlay permission before its active timer is saved. Foreground-service start rejection is contained and logged. A restarted app-lock service only completes app-lock timers. Pomodoro breaks use a small banner, and the screen overlay is published only after `WindowManager.addView` succeeds.

Shizuku grayscale restoration writes the saved daltonizer state only when the current state still matches the grayscale state DeepOff applied. This preserves user changes made while DeepOff was active.
