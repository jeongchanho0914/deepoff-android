package pony.tothemoon.core.datastore

import android.content.Context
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
import kotlinx.coroutines.flow.onStart
import pony.tothemoon.core.safety.EmergencySettingsSource
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import pony.tothemoon.focusguard.ui.screens.model.LockConfirmPolicy
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

private val Context.emergencyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "emergency_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Emergency unlock on/off (default on) and the wait length in minutes (default 3, 3 to 180; a saved value is kept). */
@Singleton
class EmergencySettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : EmergencySettingsSource {
    private val enabledKey = booleanPreferencesKey("emergency_unlock_enabled")
    private val waitMinutesKey = intPreferencesKey("emergency_wait_minutes")
    private val confirmBeforeLockKey = booleanPreferencesKey("confirm_before_lock")
    private val v18DefaultCheckedKey = booleanPreferencesKey("emergency_v18_default_checked")
    private val v18DefaultChecked = AtomicBoolean(false)

    /** A fresh install has never been updated: its first and last install times are the same. */
    private fun updatedFromOlderVersion(): Boolean = runCatching {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime != info.lastUpdateTime
    }.getOrDefault(false)

    /** Once per install: an updated install that never saved a wait keeps the old default (see [EmergencyUnlockSettings.waitToKeepOnUpdate]). */
    private suspend fun keepOldDefaultOnUpdate() {
        if (v18DefaultChecked.get()) return
        try {
            context.emergencyDataStore.edit { prefs ->
                if (prefs[v18DefaultCheckedKey] != true) {
                    EmergencyUnlockSettings.waitToKeepOnUpdate(prefs[waitMinutesKey], updatedFromOlderVersion())?.let { prefs[waitMinutesKey] = it }
                    prefs[v18DefaultCheckedKey] = true
                }
            }
            v18DefaultChecked.set(true)
        } catch (e: IOException) {
            // A failed write never blocks reading the settings; the next read tries again.
        }
    }

    /** 설정 › 잠금 › 잠그기 전에 확인 (default on). The lock-confirm sheet's "다음부터 묻지 않기" turns it off. */
    val confirmBeforeLockFlow: Flow<Boolean> = context.emergencyDataStore.data.map { it[confirmBeforeLockKey] ?: true }

    suspend fun setConfirmBeforeLock(enabled: Boolean) {
        context.emergencyDataStore.edit { it[confirmBeforeLockKey] = enabled }
    }

    val settingsFlow: Flow<EmergencyUnlockSettings> = context.emergencyDataStore.data.onStart { keepOldDefaultOnUpdate() }.map { prefs ->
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
