package pony.tothemoon.core.safety

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.feature.timer.service.AllowedAppSessionTracker

/** docs/specs/wheel-dialer.feature — 긴급전화·전화·알람을 쓴 뒤 잠금이 바로 돌아와요. */
class TemporaryAllowReturnTest {

    @Test
    fun `긴급 다이얼러에서 통화 없이 홈으로 가면 통화 중으로 남지 않는다`() {
        // The EmergencyDialer (com.android.phone) asks for a temporary allow while no call exists.
        val markedInCall = LockStabilitySafety.shouldMarkPhoneCallActive(
            callState = CALL_STATE_IDLE,
            explicitCallPackage = "com.android.phone",
        )
        // A lock that believes a call is running never comes back on the launcher (LockAccessibilityService 0.5).
        assertFalse(markedInCall)
        assertTrue(restore(foreground = LAUNCHER, isHomeLauncher = true, callInProgress = markedInCall))
    }

    @Test
    fun `통화 상태를 못 읽어도 오디오 모드가 보통이면 통화 중이 아니다`() {
        assertFalse(LockStabilitySafety.shouldMarkPhoneCallActive(null, "com.android.phone", MODE_NORMAL))
        assertFalse(LockStabilitySafety.shouldMarkPhoneCallActive(null, null, MODE_NORMAL))
        // Neither source readable: the explicit call screen still counts, so an incoming call is never covered.
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(null, "com.android.phone", null))
        assertFalse(LockStabilitySafety.shouldMarkPhoneCallActive(null, "", null))
    }

    @Test
    fun `실제 통화 중이면 홈으로 가도 잠금이 통화를 덮지 않는다`() {
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(CALL_STATE_OFFHOOK, null, MODE_NORMAL))
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(CALL_STATE_RINGING, null, null))
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(null, null, MODE_IN_CALL))
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(null, null, MODE_RINGTONE))
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(CALL_STATE_OFFHOOK, "com.android.phone", MODE_NORMAL))
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(null, null, MODE_CALL_SCREENING))
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(null, null, MODE_CALL_REDIRECT))
        // VoIP (MODE_IN_COMMUNICATION) is an app, not a phone call: the lock still covers it.
        assertFalse(LockStabilitySafety.shouldMarkPhoneCallActive(null, null, MODE_IN_COMMUNICATION))
        assertFalse(restore(foreground = LAUNCHER, isHomeLauncher = true, callInProgress = true))
        assertFalse(restore(foreground = OTHER_APP, allowed = false, callInProgress = true))
    }

    @Test
    fun `통화 상태를 읽을 수 있으면 오디오 모드만으로 통화라고 보지 않는다`() {
        assertFalse(LockStabilitySafety.shouldMarkPhoneCallActive(CALL_STATE_IDLE, null, MODE_IN_CALL))
        assertFalse(LockStabilitySafety.shouldMarkPhoneCallActive(CALL_STATE_IDLE, null, MODE_RINGTONE))
        assertFalse(LockStabilitySafety.shouldMarkPhoneCallActive(CALL_STATE_IDLE, "com.android.incallui", MODE_RINGTONE))
    }

    @Test
    fun `권한이 없고 무음으로 전화가 와도 통화 화면이 뜨면 통화로 본다`() {
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(null, "com.android.incallui", MODE_NORMAL))
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(null, "com.samsung.android.incallui", MODE_NORMAL))
        assertTrue(LockStabilitySafety.shouldMarkPhoneCallActive(null, "com.android.server.telecom", MODE_NORMAL))
        // A dialer can be open without a call: it is not enough on its own.
        assertFalse(LockStabilitySafety.shouldMarkPhoneCallActive(null, "com.google.android.dialer", MODE_NORMAL))
        assertFalse(restore(foreground = LAUNCHER, isHomeLauncher = true, callInProgress = true))
    }

    @Test
    fun `다이얼러 화면이 이미 허용돼 있으면 이벤트마다 다시 요청하지 않는다`() {
        val allowed = setOf("com.android.phone", "com.android.server.telecom")
        assertFalse(LockStabilitySafety.shouldRequestTemporaryOverlayAllow(false, allowed, "com.android.phone"))
        // The lock came back (overlay visible) or a new package: ask again.
        assertTrue(LockStabilitySafety.shouldRequestTemporaryOverlayAllow(true, allowed, "com.android.phone"))
        assertTrue(LockStabilitySafety.shouldRequestTemporaryOverlayAllow(false, allowed, "com.android.incallui"))
    }

    @Test
    fun `전화 버튼으로 다이얼러가 뜨는 동안 잠깐 보이는 홈 화면은 잠금을 되돌리지 않는다`() {
        val tracker = AllowedAppSessionTracker
        tracker.reset()
        try {
            tracker.startLaunchGrace("com.google.android.dialer", nowMs = 1_000L)
            assertTrue(tracker.isTransitionFrameAllowed(LAUNCHER, nowMs = 1_500L))
            assertTrue(tracker.isTransitionFrameAllowed("com.google.android.dialer", nowMs = 1_500L))
            // Another app is never a transition frame, even inside the grace.
            assertFalse(tracker.isTransitionFrameAllowed("com.google.android.youtube", nowMs = 1_500L))
            // No allowed-app session: the dialer cannot hand over to a further app.
            assertFalse(tracker.isCurrentlyAllowedPackage("com.google.android.dialer"))
            assertTrue(tracker.state is AllowedAppSessionTracker.State.LOCKED)
            // After the grace a launcher is HOME again.
            assertFalse(tracker.isTransitionFrameAllowed(LAUNCHER, nowMs = 1_000L + AllowedAppSessionTracker.LAUNCH_GRACE_MS))
        } finally {
            tracker.reset()
        }
        assertEquals("com.google.android.dialer", LockStabilitySafety.dialerLaunchPackage("com.google.android.dialer", "com.samsung.android.dialer"))
        // No default dialer: the system chooser resolves as "android", never a grace target.
        assertEquals("com.samsung.android.dialer", LockStabilitySafety.dialerLaunchPackage("android", "com.samsung.android.dialer"))
        assertNull(LockStabilitySafety.dialerLaunchPackage("android", null))
        // Android 14+ chooser.
        assertEquals("com.samsung.android.dialer", LockStabilitySafety.dialerLaunchPackage("com.android.intentresolver", "com.samsung.android.dialer"))
        assertNull(LockStabilitySafety.dialerLaunchPackage(null, null))
    }

    @Test
    fun `임시 허용 중 홈 런처가 앞에 오면 잠금이 바로 돌아온다`() {
        assertTrue(restore(foreground = LAUNCHER, isHomeLauncher = true))
        // Even if something lists the launcher as allowed, HOME is never a way out of a phone lock.
        assertTrue(restore(foreground = LAUNCHER, isHomeLauncher = true, allowed = true))
    }

    @Test
    fun `임시 허용 중 허용되지 않은 앱이 앞에 오면 잠금이 바로 돌아온다`() {
        assertTrue(restore(foreground = OTHER_APP, allowed = false))
    }

    @Test
    fun `다이얼러나 알람 앱이 앞에 있는 동안은 잠금을 숨긴 채 둔다`() {
        assertFalse(restore(foreground = "com.android.phone", allowed = true))
        assertFalse(restore(foreground = "com.google.android.deskclock", allowed = true))
    }

    @Test
    fun `앞 화면을 모르면 잠금 상태를 바꾸지 않는다`() {
        assertFalse(restore(foreground = null, allowed = false))
        assertFalse(restore(foreground = null, isHomeLauncher = true))
    }

    @Test
    fun `뒤로 간 다이얼러의 늦은 이벤트는 앞 화면을 바꾸지 않는다`() {
        assertFalse(
            LockStabilitySafety.isSystemSurfaceEventInForeground(
                isWindowStateChange = false,
                eventPackage = "com.android.phone",
                activeRootPackage = LAUNCHER,
            ),
        )
        // Mid-transition the active window can be unknown: a content change then does not count either.
        assertFalse(LockStabilitySafety.isSystemSurfaceEventInForeground(false, "com.android.phone", null))
    }

    @Test
    fun `새로 뜬 통화 화면이나 알람 화면은 바로 앞 화면으로 본다`() {
        assertTrue(LockStabilitySafety.isSystemSurfaceEventInForeground(true, "com.android.incallui", LAUNCHER))
        assertTrue(LockStabilitySafety.isSystemSurfaceEventInForeground(false, "com.android.incallui", "com.android.incallui"))
        assertTrue(LockStabilitySafety.isSystemSurfaceEventInForeground(true, "com.google.android.deskclock", null))
    }

    @Test
    fun `전화와 알람 바로가기도 같은 복귀 규칙을 따른다`() {
        // 전화 shortcut: the default dialer is temporarily allowed; HOME or another app brings the lock back.
        assertTrue(restore(foreground = LAUNCHER, isHomeLauncher = true))
        assertTrue(restore(foreground = OTHER_APP, allowed = false))
        // 알람 shortcut: the clock app stays usable while it is in front.
        assertFalse(restore(foreground = "com.sec.android.app.clockpackage", allowed = true))
    }

    private fun restore(
        foreground: String?,
        isHomeLauncher: Boolean = false,
        allowed: Boolean = false,
        callInProgress: Boolean = false,
    ): Boolean = LockStabilitySafety.shouldRestoreAfterTemporaryAllow(
        foregroundPackage = foreground,
        isHomeLauncher = isHomeLauncher,
        isForegroundAllowed = allowed,
        callInProgress = callInProgress,
    )

    private companion object {
        const val CALL_STATE_IDLE = 0
        const val CALL_STATE_RINGING = 1
        const val CALL_STATE_OFFHOOK = 2
        const val MODE_NORMAL = 0
        const val MODE_RINGTONE = 1
        const val MODE_IN_CALL = 2
        const val MODE_IN_COMMUNICATION = 3
        const val MODE_CALL_SCREENING = 4
        const val MODE_CALL_REDIRECT = 5
        const val LAUNCHER = "com.google.android.apps.nexuslauncher"
        const val OTHER_APP = "com.instagram.android"
    }
}
