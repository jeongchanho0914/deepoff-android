package pony.tothemoon.feature.timer.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.model.LockTrigger
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.model.TimerInfo
import javax.inject.Inject

/**
 * 업그레이드 기능: 알림창 Quick Settings Tile 원터치 즉시 집중(30분 폰 잠금).
 */
@AndroidEntryPoint
class QuickFocusTileService : TileService() {

    @Inject lateinit var timerPreference: TimerPreference
    @Inject lateinit var lockController: LockController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        scope.launch {
            val active = timerPreference.activeTimerFlow.first()?.isActive() == true
            qsTile?.apply {
                state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                updateTile()
            }
        }
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val active = timerPreference.activeTimerFlow.first()?.isActive() == true
            if (!active) {
                val quickTimer = TimerInfo(
                    minutes = 30,
                    lockType = LockType.PHONE_LOCK,
                    lockTrigger = LockTrigger.QUICK_TILE,
                    durationMs = 30 * 60 * 1000L,
                )
                lockController.startLock(quickTimer)
                qsTile?.apply {
                    state = Tile.STATE_ACTIVE
                    updateTile()
                }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
