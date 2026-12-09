package pony.tothemoon.core.friendalarm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendAlarmLivePolicyTest {
    @Test
    fun `the live listener runs only while the app UI or the lock screen is showing`() {
        fun listen(signedIn: Boolean = true, screenOn: Boolean = true, app: Boolean = false, lock: Boolean = false) =
            FriendAlarmLivePolicy.shouldListen(signedIn, screenOn, app, lock)
        assertTrue(listen(app = true))
        assertTrue(listen(lock = true))
        assertTrue(listen(app = true, lock = true))
        // Background with the screen on: nothing is shown, so no connection is kept.
        assertFalse(listen())
        // Screen off (asleep): never, even if a UI was the last thing shown.
        assertFalse(listen(screenOn = false, app = true))
        assertFalse(listen(screenOn = false, lock = true))
        // Not signed in or email not verified: nothing to listen for.
        assertFalse(listen(signedIn = false, app = true))
    }
}
