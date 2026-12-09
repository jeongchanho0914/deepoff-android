package pony.tothemoon.core.friendalarm

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Runs [FriendAlarmPolicy] against what the app can reach and applies the actions. Called whenever the app is awake:
 * foreground, the periodic check, boot, a package update, and the live listener. No push is involved.
 */
object FriendAlarmCoordinator {
    private val repo by lazy { FriendAlarmRepository() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Fetch this user's pending alarms and plan. A failed fetch changes nothing (entries stay scheduled). */
    suspend fun sync(context: Context) {
        val uid = repo.currentVerifiedUid() ?: return
        val alarms = repo.fetchActiveForMe(uid) ?: return
        apply(context, alarms, complete = true)
    }

    /** From the realtime listener: runs off the main thread. */
    fun onLiveSnapshot(context: Context, alarms: List<FriendAlarm>) {
        val app = context.applicationContext
        scope.launch { apply(app, alarms, complete = true) }
    }

    /** After a reboot or a clock change AlarmManager is empty: re-arm from what this phone stored, then try the network. */
    suspend fun restoreFromLocal(context: Context) {
        val store = FriendAlarmLocalStore(context)
        val state = store.state().copy(scheduled = emptyMap())
        execute(context, FriendAlarmPolicy.plan(store.activeAlarms(), System.currentTimeMillis(), state, complete = false), emptyList())
        sync(context)
    }

    suspend fun apply(context: Context, alarms: List<FriendAlarm>, complete: Boolean) {
        val store = FriendAlarmLocalStore(context)
        val actions = FriendAlarmPolicy.plan(alarms, System.currentTimeMillis(), store.state(), complete)
        execute(context, actions, alarms)
    }

    private suspend fun execute(context: Context, actions: List<SyncAction>, fetched: List<FriendAlarm>) {
        val store = FriendAlarmLocalStore(context)
        val byId = fetched.associateBy { it.id }
        for (action in actions) {
            when (action) {
                is SyncAction.Schedule -> {
                    remember(store, byId[action.id])
                    FriendAlarmScheduler.schedule(context, action.id, action.atMs)
                    store.markScheduled(action.id, action.atMs)
                }
                is SyncAction.Cancel -> {
                    FriendAlarmScheduler.cancel(context, action.id)
                    store.clearScheduled(action.id)
                }
                is SyncAction.RingNow -> {
                    remember(store, byId[action.id])
                    FriendAlarmRinger.start(context, action.id)
                }
                is SyncAction.MarkMissed -> {
                    store.markHandled(action.id)
                    repo.setStatus(action.id, FriendAlarmStatus.MISSED)
                }
            }
        }
    }

    /** Keeps phrase and sender next to the alarm so it can ring with no network later. */
    private suspend fun remember(store: FriendAlarmLocalStore, alarm: FriendAlarm?) {
        alarm ?: return
        val existing = store.alarm(alarm.id)
        val sender = if (existing != null && existing.alarm.from == alarm.from) {
            SenderInfo(existing.senderName, existing.senderCharacterId)
        } else {
            repo.senderInfo(alarm.from)
        }
        store.saveAlarm(StoredAlarm(alarm, sender.name, sender.characterId))
    }
}
