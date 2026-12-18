package pony.tothemoon.core.safety

/**
 * The user's emergency-unlock setting: on or off (default on) and how long the wait is
 * (presets 3 / 10 / 30 minutes or a custom 3 minutes to 3 hours, default 3 since v18; a value
 * saved earlier is kept).
 * Calls, alarms and emergency numbers are never affected by this setting.
 */
data class EmergencyUnlockSettings(
    val enabled: Boolean = DEFAULT_ENABLED,
    val waitMinutes: Int = DEFAULT_WAIT_MINUTES,
) {
    val waitMs: Long get() = clampMinutes(waitMinutes) * 60_000L

    companion object {
        const val DEFAULT_ENABLED = true
        const val DEFAULT_WAIT_MINUTES = 3
        const val MIN_WAIT_MINUTES = 3
        const val MAX_WAIT_MINUTES = 180
        val PRESET_WAIT_MINUTES = listOf(3, 10, 30)

        fun clampMinutes(minutes: Int): Long = minutes.coerceIn(MIN_WAIT_MINUTES, MAX_WAIT_MINUTES).toLong()

        /** The default before v18. */
        const val PRE_V18_DEFAULT_WAIT_MINUTES = 30

        /**
         * The 3-minute default is for new installs. An install updated from an older version that never
         * saved a wait has been waiting the old default, so that value is saved once; anything else is kept.
         */
        fun waitToKeepOnUpdate(storedWait: Int?, updatedFromOlderVersion: Boolean): Int? =
            if (storedWait == null && updatedFromOlderVersion) PRE_V18_DEFAULT_WAIT_MINUTES else null

        /** Reads the stored values; a value never saved falls back to the default. */
        fun fromStored(enabled: Boolean?, waitMinutes: Int?): EmergencyUnlockSettings = EmergencyUnlockSettings(
            enabled = enabled ?: DEFAULT_ENABLED,
            waitMinutes = clampMinutes(waitMinutes ?: DEFAULT_WAIT_MINUTES).toInt(),
        )
    }
}

/** A point in time on all three clocks the lock engine uses. */
data class ClockMoment(val wallMs: Long, val elapsedMs: Long, val bootCount: Int)

interface EmergencySettingsSource {
    suspend fun current(): EmergencyUnlockSettings
}

/** Where the active lock's emergency wait lives; [T] is whatever the store hands back (the timer). */
interface EmergencyWaitStore<T> {
    suspend fun update(transform: (EmergencyWait?) -> EmergencyWait?): T?
    suspend fun currentWait(): EmergencyWait?
}

/**
 * Applies the on/off setting to the emergency wait. With emergency unlock off, no wait can begin and a wait
 * that is already over cannot be completed, so the lock only ends when its time is up.
 */
class EmergencyUnlockGate<T>(
    private val settings: EmergencySettingsSource,
    private val store: EmergencyWaitStore<T>,
    private val now: () -> ClockMoment,
) {
    /** Starts the wait with the configured length, or returns null (and stores nothing) when off. */
    suspend fun begin(): T? {
        val config = settings.current()
        if (!config.enabled) return null
        val moment = now()
        return store.update { existing ->
            EmergencyUnlockPolicy.begin(existing, moment.wallMs, moment.elapsedMs, moment.bootCount, config.waitMs)
        }
    }

    /** True only when emergency unlock is on and the stored wait has finished. */
    suspend fun mayComplete(): Boolean {
        if (!settings.current().enabled) return false
        val moment = now()
        return EmergencyUnlockPolicy.stateOf(
            store.currentWait(), moment.wallMs, moment.elapsedMs, moment.bootCount,
        ) == EmergencyUnlockState.Ready
    }
}
