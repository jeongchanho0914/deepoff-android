package pony.tothemoon.focusguard.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.core.datastore.BlockedTodayStore
import pony.tothemoon.core.datastore.EmergencySettingsStore
import pony.tothemoon.core.datastore.UsageGoalsStore
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import pony.tothemoon.core.usage.DayFocus
import pony.tothemoon.core.usage.EmotionRepository
import pony.tothemoon.core.usage.EmotionState
import pony.tothemoon.core.usage.FocusHistoryRepository
import pony.tothemoon.core.usage.UsageGoals
import pony.tothemoon.core.usage.UsageRepository
import pony.tothemoon.core.usage.UsageSnapshot
import pony.tothemoon.focusguard.ui.screens.model.BlockedItem
import pony.tothemoon.focusguard.ui.screens.model.LockConfirmPolicy
import pony.tothemoon.focusguard.ui.theme.ThemeSettings
import javax.inject.Inject

/**
 * The on-device data the redesigned screens read (usage, goals, the character's mood, focus history,
 * emergency-unlock settings, today's blocks, theme). Nothing here leaves the phone.
 * Lock, reservation, friend and account actions stay in `MainViewModel`.
 */
@HiltViewModel
class ScreensViewModel @Inject constructor(
    private val appSettings: AppSettingPreference,
    private val emergency: EmergencySettingsStore,
    private val goalsStore: UsageGoalsStore,
    private val usageRepository: UsageRepository,
    emotionRepository: EmotionRepository,
    focusHistory: FocusHistoryRepository,
    blockedToday: BlockedTodayStore,
) : ViewModel() {
    private val started = SharingStarted.WhileSubscribed(5_000)

    val theme: StateFlow<ThemeSettings> = appSettings.themeSettingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeSettings())
    val emergencySettings: StateFlow<EmergencyUnlockSettings> =
        emergency.settingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, EmergencyUnlockSettings())
    val confirmBeforeLock: StateFlow<Boolean> = emergency.confirmBeforeLockFlow.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val goals: StateFlow<UsageGoals> = goalsStore.goalsFlow.stateIn(viewModelScope, started, UsageGoals.DEFAULT)
    val usage: StateFlow<UsageSnapshot> = usageRepository.snapshot
    val emotion: StateFlow<EmotionState> = emotionRepository.state
    val focusDays: StateFlow<List<DayFocus>> = focusHistory.observe().stateIn(viewModelScope, started, emptyList())
    /** Apps the 잠그기 card locks in "고른 앱만" (the same set the old app-lock screen kept). */
    val lockApps: StateFlow<Set<String>> = appSettings.settingsFlow.map { it.blockedApps }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val blocked: StateFlow<List<BlockedItem>> = blockedToday.todayFlow.stateIn(viewModelScope, started, emptyList())

    fun refreshUsage() {
        viewModelScope.launch { runCatching { usageRepository.refresh(force = true) } }
    }

    fun setTheme(settings: ThemeSettings) {
        viewModelScope.launch { appSettings.setThemeSettings(settings) }
    }

    fun setEmergencyEnabled(enabled: Boolean) {
        viewModelScope.launch { emergency.setEnabled(enabled) }
    }

    fun setEmergencyWait(minutes: Int) {
        viewModelScope.launch { emergency.setWaitMinutes(minutes) }
    }

    fun setConfirmBeforeLock(enabled: Boolean) {
        viewModelScope.launch { emergency.setConfirmBeforeLock(enabled) }
    }

    /** After the hold on the confirm sheet: "다음부터 묻지 않기" turns the question off (emergency on only). */
    fun afterConfirmedLock(skipChecked: Boolean) {
        val next = LockConfirmPolicy.confirmBeforeLockAfterHold(emergencySettings.value.enabled, skipChecked, confirmBeforeLock.value)
        if (next != confirmBeforeLock.value) setConfirmBeforeLock(next)
    }

    fun setDailyGoal(minutes: Int?) {
        viewModelScope.launch { goalsStore.setDailyTotalMinutes(minutes) }
    }

    fun setAppGoal(packageName: String, minutes: Int?) {
        viewModelScope.launch { goalsStore.setAppGoalMinutes(packageName, minutes) }
    }

    fun toggleLockApp(packageName: String) {
        val now = lockApps.value
        viewModelScope.launch { appSettings.setBlockedApps(if (packageName in now) now - packageName else now + packageName) }
    }

    fun setInAppBrowserBlock(enabled: Boolean) {
        viewModelScope.launch { appSettings.setInAppBrowserBlock(enabled) }
    }
}
