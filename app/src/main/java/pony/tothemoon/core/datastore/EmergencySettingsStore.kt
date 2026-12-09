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
import pony.tothemoon.core.safety.EmergencySettingsSource
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import javax.inject.Inject
import javax.inject.Singleton

private val Context.emergencyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "emergency_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Emergency unlock on/off (default on) and the wait length in minutes (default 30, 5 to 180). */
@Singleton
class EmergencySettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : EmergencySettingsSource {
    private val enabledKey = booleanPreferencesKey("emergency_unlock_enabled")
    private val waitMinutesKey = intPreferencesKey("emergency_wait_minutes")

    val settingsFlow: Flow<EmergencyUnlockSettings> = context.emergencyDataStore.data.map { prefs ->
        EmergencyUnlockSettings(
            enabled = prefs[enabledKey] ?: EmergencyUnlockSettings.DEFAULT_ENABLED,
            waitMinutes = EmergencyUnlockSettings.clampMinutes(
                prefs[waitMinutesKey] ?: EmergencyUnlockSettings.DEFAULT_WAIT_MINUTES,
            ).toInt(),
        )
    }

    override suspend fun current(): EmergencyUnlockSettings = settingsFlow.first()

    suspend fun setEnabled(enabled: Boolean) {
        context.emergencyDataStore.edit { it[enabledKey] = enabled }
    }

    /** Stores [minutes] clamped to 5 minutes through 3 hours. */
    suspend fun setWaitMinutes(minutes: Int) {
        context.emergencyDataStore.edit { it[waitMinutesKey] = EmergencyUnlockSettings.clampMinutes(minutes).toInt() }
    }
}
