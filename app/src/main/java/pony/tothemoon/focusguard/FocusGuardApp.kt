package pony.tothemoon.focusguard

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pony.tothemoon.app_lock.AppLockService
import pony.tothemoon.core.alarm.LockScheduler
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.safety.LockSafetyDecisions
import pony.tothemoon.feature.timer.service.LockController
import pony.tothemoon.feature.timer.service.LockScreenService
import pony.tothemoon.feature.timer.service.ShizukuGrayscaleController
import pony.tothemoon.focusguard.core.migration.FreshStartResetV620
import pony.tothemoon.focusguard.core.time.BootSession
import pony.tothemoon.focusguard.data.RemoteControlRepository
import javax.inject.Inject

@HiltAndroidApp
class FocusGuardApp : Application() {

    @Inject lateinit var timerPreference: TimerPreference
    @Inject lateinit var appSettingPreference: AppSettingPreference
    @Inject lateinit var lockScheduler: LockScheduler
    @Inject lateinit var lockController: LockController
    @Inject lateinit var remoteControlRepository: RemoteControlRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val remoteControlScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile
    private var unlockedInitializationStarted = false

    private val userUnlockedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_UNLOCKED) {
                unregisterReceiver(this)
                initializeAfterUserUnlock()
            }
        }
    }

    override fun onCreate() {
        val userUnlocked = isUserUnlocked()
        if (LockSafetyDecisions.shouldRunCredentialStorageWork(userUnlocked)) {
            FreshStartResetV620.wipeLocalStorageIfNeeded(this)
        }
        super.onCreate()
        if (userUnlocked) {
            initializeAfterUserUnlock()
        } else {
            ContextCompat.registerReceiver(
                this,
                userUnlockedReceiver,
                IntentFilter(Intent.ACTION_USER_UNLOCKED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    private fun isUserUnlocked(): Boolean =
        getSystemService(UserManager::class.java)?.isUserUnlocked == true

    private fun initializeAfterUserUnlock() {
        if (!LockSafetyDecisions.shouldRunCredentialStorageWork(isUserUnlocked())) return
        if (unlockedInitializationStarted) return
        unlockedInitializationStarted = true
        FreshStartResetV620.wipeLocalStorageIfNeeded(this)
        FreshStartResetV620.signOutFirebaseIfResetRan()
        BootSession.init(this)
        // Friend alarms: a battery-friendly periodic check (no push on the free plan, see docs/FRIEND_ALARMS.md).
        pony.tothemoon.core.friendalarm.FriendAlarmWork.ensurePeriodic(this)
        remoteControlRepository.startListening { targets ->
            remoteControlScope.launch {
                runCatching {
                    lockController.remoteRecoveryUnlock(targets)
                }
            }
        }
        appScope.launch {
            runCatching {
                val metaPrefs = getSharedPreferences("deepoff_terms_prefs", Context.MODE_PRIVATE)
                val prevVersion = metaPrefs.getInt("last_version_code", -1)
                val upgraded = prevVersion != -1 && prevVersion != BuildConfig.VERSION_CODE
                if (prevVersion != BuildConfig.VERSION_CODE) {
                    metaPrefs.edit().putInt("last_version_code", BuildConfig.VERSION_CODE).apply()
                }

                val settings = appSettingPreference.settingsFlow.first()
                val hadAccessibility = metaPrefs.getBoolean("accessibility_was_enabled", false)
                if (upgraded) {
                    lockScheduler.resyncAllEnabledLocks()
                }
                if ((upgraded || settings.shizukuStrictLockEnabled) &&
                    ShizukuGrayscaleController.hasShizukuPermission()
                ) {
                    if (hadAccessibility || settings.shizukuStrictLockEnabled) {
                        ShizukuGrayscaleController.ensureAccessibilityEnabledViaShizuku(this@FocusGuardApp)
                    }
                    if (settings.shizukuStrictLockEnabled) {
                        ShizukuGrayscaleController.enforceAutoTimeViaShizuku()
                    }
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        ShizukuGrayscaleController.runShellCommandViaShizuku(
                            arrayOf("pm", "grant", packageName, android.Manifest.permission.POST_NOTIFICATIONS)
                        )
                    }
                }

                val active = timerPreference.activeTimerFlow.first()
                if (active != null && active.isActive()) {
                    val needsRestore = when (active.lockType) {
                        LockType.PHONE_LOCK -> !LockScreenService.isLockOverlayActive
                        LockType.APP_LOCK -> !AppLockService.isRunning
                    }
                    if (needsRestore) {
                        lockController.restoreActiveLock(active)
                    }
                }
            }
        }
    }
}
