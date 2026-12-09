package pony.tothemoon.core.safety

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendAlarmLockPolicyTest {
    private val own = "pony.tothemoon.focusguard"
    private val ring = FriendAlarmLockPolicy.RING_ACTIVITY_CLASS
    private val packages = SystemPackageSnapshot()

    private fun appFile(path: String): File =
        listOf(File(path), File("app/$path")).first { it.isFile }

    @Test
    fun `the lock engine never force-stops or covers DeepOff's own alarm screen`() {
        // Never force-stop DeepOff itself; other packages are still stopped as before.
        assertFalse(LockSafetyDecisions.shouldForceStopPackage(own, packages, ownPackage = own))
        assertTrue(LockSafetyDecisions.shouldForceStopPackage("com.example.game", packages, ownPackage = own))
        // The overlay steps aside for a ring while a lock is on screen.
        assertTrue(FriendAlarmLockPolicy.shouldStepAsideForRing(lockOverlayActive = true))
        assertTrue(FriendAlarmLockPolicy.isOwnPackage(own, own))
    }

    @Test
    fun `the lock overlay comes back when the ring ends`() {
        assertTrue(FriendAlarmLockPolicy.shouldRestoreAfterRing(lockOverlayActive = true))
        val steppedAside = 1_000_000L
        assertFalse(FriendAlarmLockPolicy.shouldRestoreOnTimeout(steppedAside + 9 * 60_000L, steppedAside))
        assertTrue(FriendAlarmLockPolicy.shouldRestoreOnTimeout(steppedAside + 10 * 60_000L, steppedAside))
    }

    @Test
    fun `leaving the ring screen restores the lock and snoozes unanswered alarms`() {
        // HOME, back, recents or screen off with an alarm still ringing: snooze it, end the ring, bring the lock back.
        val leave = FriendAlarmLockPolicy.onLeaveRingScreen(unansweredCount = 2, changingConfigurations = false)
        assertTrue(leave.snoozeUnanswered)
        assertTrue(leave.endRingAndRestoreLock)
        // Already answered (dismissed, waiting on the reply screen): nothing to snooze, but the lock still returns.
        val answered = FriendAlarmLockPolicy.onLeaveRingScreen(unansweredCount = 0, changingConfigurations = false)
        assertFalse(answered.snoozeUnanswered)
        assertTrue(answered.endRingAndRestoreLock)
        // Rotation is not leaving.
        val rotate = FriendAlarmLockPolicy.onLeaveRingScreen(unansweredCount = 1, changingConfigurations = true)
        assertFalse(rotate.snoozeUnanswered)
        assertFalse(rotate.endRingAndRestoreLock)
    }

    @Test
    fun `no lock means no overlay change`() {
        assertFalse(FriendAlarmLockPolicy.shouldStepAsideForRing(lockOverlayActive = false))
        assertFalse(FriendAlarmLockPolicy.shouldRestoreAfterRing(lockOverlayActive = false))
    }

    @Test
    fun `the ring activity class name matches the manifest and the source file`() {
        val manifest = appFile("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:name=\"$ring\""))
        val simpleName = ring.substringAfterLast('.')
        val source = appFile("src/main/java/${ring.replace('.', '/')}.kt").readText()
        assertTrue(source.contains("class $simpleName"))
        assertEquals("FriendAlarmRingActivity", simpleName)
    }
}
