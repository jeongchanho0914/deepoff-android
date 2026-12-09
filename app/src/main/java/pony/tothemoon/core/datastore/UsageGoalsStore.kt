package pony.tothemoon.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import pony.tothemoon.core.usage.GoalNotifyState
import pony.tothemoon.core.usage.UsageGoals
import pony.tothemoon.core.usage.UsageGoalsCodec
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.usageGoalsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "usage_goals",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Daily total goal, per-app goals and the notification bookkeeping. All of it stays on the device. */
@Singleton
class UsageGoalsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val goalsKey = stringPreferencesKey("goals_json")
    private val notificationsKey = booleanPreferencesKey("goal_notifications_enabled")
    private val notifyDayKey = stringPreferencesKey("notify_day")
    private val notifyStageKey = intPreferencesKey("notify_highest_stage")
    private val notifyAtKey = longPreferencesKey("notify_last_at_ms")

    val goalsFlow: Flow<UsageGoals> = context.usageGoalsDataStore.data.map { UsageGoalsCodec.decode(it[goalsKey]) }

    suspend fun goals(): UsageGoals = goalsFlow.first()

    suspend fun setGoals(goals: UsageGoals) {
        context.usageGoalsDataStore.edit { it[goalsKey] = UsageGoalsCodec.encode(goals) }
    }

    suspend fun setDailyTotalMinutes(minutes: Int?) = update { it.copy(dailyTotalMinutes = minutes) }

    /** A null or non-positive [minutes] removes the app goal. */
    suspend fun setAppGoalMinutes(packageName: String, minutes: Int?) = update { goals ->
        goals.copy(
            perAppMinutes = if (minutes == null || minutes <= 0) goals.perAppMinutes - packageName
            else goals.perAppMinutes + (packageName to minutes),
        )
    }

    private suspend fun update(transform: (UsageGoals) -> UsageGoals) {
        context.usageGoalsDataStore.edit { prefs ->
            prefs[goalsKey] = UsageGoalsCodec.encode(transform(UsageGoalsCodec.decode(prefs[goalsKey])))
        }
    }

    /** Stage notifications on or off (default on). */
    val notificationsEnabledFlow: Flow<Boolean> = context.usageGoalsDataStore.data.map { it[notificationsKey] ?: true }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.usageGoalsDataStore.edit { it[notificationsKey] = enabled }
    }

    suspend fun notifyState(): GoalNotifyState {
        val prefs = context.usageGoalsDataStore.data.first()
        return GoalNotifyState(
            dayKey = prefs[notifyDayKey]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            highestNotified = prefs[notifyStageKey] ?: 0,
            lastNotifiedAtMs = prefs[notifyAtKey] ?: 0L,
        )
    }

    suspend fun saveNotifyState(state: GoalNotifyState) {
        context.usageGoalsDataStore.edit { prefs ->
            state.dayKey?.let { prefs[notifyDayKey] = it.toString() } ?: prefs.remove(notifyDayKey)
            prefs[notifyStageKey] = state.highestNotified
            prefs[notifyAtKey] = state.lastNotifiedAtMs
        }
    }
}
