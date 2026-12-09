package pony.tothemoon.core.safety

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyUnlockGateTest {
    private val minute = 60_000L
    private val wall = 1_750_000_000_000L
    private var moment = ClockMoment(wall, 3_600_000L, 7)

    private class Settings(var value: EmergencyUnlockSettings = EmergencyUnlockSettings()) : EmergencySettingsSource {
        override suspend fun current() = value
    }

    private class Store : EmergencyWaitStore<String> {
        var wait: EmergencyWait? = null
        var updates = 0
        override suspend fun update(transform: (EmergencyWait?) -> EmergencyWait?): String? {
            updates++
            wait = transform(wait)
            return "timer"
        }
        override suspend fun currentWait() = wait
    }

    private val settings = Settings()
    private val store = Store()
    private val gate = EmergencyUnlockGate(settings, store) { moment }

    private fun later(ms: Long) { moment = moment.copy(wallMs = moment.wallMs + ms, elapsedMs = moment.elapsedMs + ms) }

    @Test
    fun emergencyUnlockDefaultsToOnWithThirtyMinutes() {
        val s = EmergencyUnlockSettings()
        assertTrue(s.enabled)
        assertEquals(30, s.waitMinutes)
        assertEquals(30 * minute, s.waitMs)
        assertEquals(listOf(10, 30, 60), EmergencyUnlockSettings.PRESET_WAIT_MINUTES)
    }

    @Test
    fun beginIsRefusedWhenEmergencyUnlockIsOff() = runBlocking {
        settings.value = EmergencyUnlockSettings(enabled = false)
        assertNull(gate.begin())
        assertEquals(0, store.updates)
        assertNull(store.wait)
    }

    @Test
    fun beginStartsAWaitOfTheConfiguredLengthWhenOn() = runBlocking {
        settings.value = EmergencyUnlockSettings(enabled = true, waitMinutes = 60)
        assertNotNull(gate.begin())
        assertEquals(60 * minute, store.wait!!.durationMs)
        // pressing again keeps the original deadline
        later(10 * minute)
        gate.begin()
        assertEquals(wall, store.wait!!.startWallMs)
    }

    @Test
    fun customWaitIsClampedToFiveMinutesThroughThreeHours() {
        assertEquals(5 * minute, EmergencyUnlockSettings(waitMinutes = 1).waitMs)
        assertEquals(180 * minute, EmergencyUnlockSettings(waitMinutes = 500).waitMs)
        assertEquals(5L, EmergencyUnlockSettings.clampMinutes(5))
        assertEquals(180L, EmergencyUnlockSettings.clampMinutes(180))
        assertEquals(5L, EmergencyUnlockSettings.clampMinutes(4))
        assertEquals(180L, EmergencyUnlockSettings.clampMinutes(181))
    }

    @Test
    fun completeIsAllowedOnlyAfterTheWaitWhenOn() = runBlocking {
        settings.value = EmergencyUnlockSettings(waitMinutes = 10)
        gate.begin()
        later(9 * minute)
        assertFalse(gate.mayComplete())
        later(minute)
        assertTrue(gate.mayComplete())
    }

    @Test
    fun completeIsRefusedWhenOffEvenAfterTheWait() = runBlocking {
        settings.value = EmergencyUnlockSettings(waitMinutes = 10)
        gate.begin()
        later(11 * minute)
        assertTrue(gate.mayComplete())
        settings.value = settings.value.copy(enabled = false)
        assertFalse(gate.mayComplete())
    }

    @Test
    fun aRunningWaitKeepsItsOwnLengthWhenTheSettingChanges() = runBlocking {
        settings.value = EmergencyUnlockSettings(waitMinutes = 10)
        gate.begin()
        settings.value = EmergencyUnlockSettings(waitMinutes = 120)
        later(10 * minute)
        assertTrue(gate.mayComplete())
    }

    @Test
    fun callsAndAlarmsStayAllowedWhetherEmergencyUnlockIsOnOrOff() {
        // The always-allowed decision takes no emergency setting at all, so turning the setting off
        // cannot reach it: dialer and alarm packages pass the lock either way.
        val packages = SystemPackageSnapshot(defaultDialerPackage = "com.dialer", alarmPackages = setOf("com.clock"))
        for (enabled in listOf(true, false)) {
            settings.value = EmergencyUnlockSettings(enabled = enabled)
            assertTrue(LockSafetyDecisions.isAlwaysAllowedPackage("com.dialer", packages))
            assertTrue(LockSafetyDecisions.isAlwaysAllowedPackage("com.clock", packages))
            assertFalse(LockSafetyDecisions.isAlwaysAllowedPackage("com.game", packages))
        }
    }
}
