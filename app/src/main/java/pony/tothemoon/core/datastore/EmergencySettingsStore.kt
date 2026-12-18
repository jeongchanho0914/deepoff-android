package pony.tothemoon.core.datastore

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import pony.tothemoon.core.safety.EmergencySettingsSource
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import pony.tothemoon.focusguard.ui.screens.model.LockConfirmPolicy
import javax.inject.Inject
import javax.inject.Singleton

private val WAIT_MINUTES_KEY = intPreferencesKey("emergency_wait_minutes")
private val V18_DEFAULT_CHECKED_KEY = booleanPreferencesKey("emergency_v18_default_checked")

private val Context.emergencyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "emergency_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    produceMigrations = { listOf(KeepOldEmergencyDefault(it)) },
)

/**
 * Once per install, before the first read or write: an install updated from an older version that never
 * saved a wait keeps the old default ([EmergencyUnlockSettings.waitToKeepOnUpdate]); new installs get 3 minutes.
 */
private class KeepOldEmergencyDefault(private val context: Context) : DataMigration<Preferences> {
    /** A fresh install has never been updated: its first and last install times are the same. */
    private fun updatedFromOlderVersion(): Boolean = runCatching {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime != info.lastUpdateTime
    }.getOrDefault(false)

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = currentData[V18_DEFAULT_CHECKED_KEY] != true

    override suspend fun migrate(currentData: Preferences): Preferences = currentData.toMutablePreferences().apply {
        EmergencyUnlockSettings.waitToKeepOnUpdate(this[WAIT_MINUTES_KEY], updatedFromOlderVersion())?.let { this[WAIT_MINUTES_KEY] = it }
        this[V18_DEFAULT_CHECKED_KEY] = true
    }.toPreferences()

    override suspend fun cleanUp() = Unit
}

/** Emergency unlock on/off (default on) and the wait length in minutes (default 3, 3 to 180; a saved value is kept). */
@Singleton
class EmergencySettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : EmergencySettingsSource {
    private val enabledKey = booleanPreferencesKey("emergency_unlock_enabled")
    private val waitMinutesKey = WAIT_MINUTES_KEY
    private val confirmBeforeLockKey = booleanPreferencesKey("confirm_before_lock")

    /** 설정 › 잠금 › 잠그기 전에 확인 (default on). The lock-confirm sheet's "다음부터 묻지 않기" turns it off. */
    val confirmBeforeLockFlow: Flow<Boolean> = context.emergencyDataStore.data.map { it[confirmBeforeLockKey] ?: true }

    suspend fun setConfirmBeforeLock(enabled: Boolean) {
        context.emergencyDataStore.edit { it[confirmBeforeLockKey] = enabled }
    }

    val settingsFlow: Flow<EmergencyUnlockSettings> = context.emergencyDataStore.data.map { prefs ->
        EmergencyUnlockSettings.fromStored(enabled = prefs[enabledKey], waitMinutes = prefs[waitMinutesKey])
    }

    override suspend fun current(): EmergencyUnlockSettings = settingsFlow.first()

    suspend fun setEnabled(enabled: Boolean) {
        context.emergencyDataStore.edit {
            it[enabledKey] = enabled
            // Turning emergency unlock off always brings the lock-confirm question back (DESIGN.md §9).
            it[confirmBeforeLockKey] = LockConfirmPolicy.confirmBeforeLockAfterEmergencyChange(enabled, it[confirmBeforeLockKey] ?: true)
        }
    }

    /** Stores [minutes] clamped to 3 minutes through 3 hours. */
    suspend fun setWaitMinutes(minutes: Int) {
        context.emergencyDataStore.edit { it[waitMinutesKey] = EmergencyUnlockSettings.clampMinutes(minutes).toInt() }
    }
}
