package pony.tothemoon.core.friendalarm

/** What this phone remembers about alarms (SharedPreferences, see FriendAlarmLocalStore). */
data class LocalAlarmState(
    /** Ids that already rang and were dismissed or skipped here: never ring them again. */
    val handledIds: Set<String> = emptySet(),
    /** id -> trigger time of the AlarmManager entry that is set for it. */
    val scheduled: Map<String, Long> = emptyMap(),
    /** id -> time the user's snooze ends. */
    val snoozeUntil: Map<String, Long> = emptyMap(),
    /** Ids whose ring screen is up right now. */
    val ringing: Set<String> = emptySet(),
)

sealed interface SyncAction {
    data class Schedule(val id: String, val atMs: Long) : SyncAction
    data class Cancel(val id: String) : SyncAction
    data class RingNow(val id: String) : SyncAction
    data class MarkMissed(val id: String) : SyncAction
}

data class SnoozePlan(val untilMs: Long, val remoteStatus: String)

/**
 * The scheduling / dedupe decision, kept free of Android so it is unit-tested. Delivery has no push (zero cost):
 * the app calls this whenever it is awake (foreground, boot, a 15-minute check, the live listener) with the pending
 * alarms it fetched, and applies the actions.
 */
object FriendAlarmPolicy {
    /**
     * @param alarms the recipient's alarms still to ring (pending or snoozed), as fetched
     * @param complete true when [alarms] is the whole list (a finished fetch or snapshot), so scheduled entries that
     *   are no longer in it (deleted by the sender, answered elsewhere) can be cancelled
     */
    fun plan(
        alarms: List<FriendAlarm>,
        nowMs: Long,
        state: LocalAlarmState,
        complete: Boolean = true,
    ): List<SyncAction> {
        val actions = mutableListOf<SyncAction>()
        val seen = HashSet<String>()
        for (alarm in alarms.sortedBy { it.fireAtMs }) {
            if (!seen.add(alarm.id)) continue
            val scheduledAt = state.scheduled[alarm.id]
            if (alarm.status !in FriendAlarmStatus.ACTIVE || alarm.id in state.handledIds) {
                if (scheduledAt != null) actions += SyncAction.Cancel(alarm.id)
                continue
            }
            if (alarm.id in state.ringing) continue
            val dueAt = state.snoozeUntil[alarm.id] ?: alarm.fireAtMs
            if (dueAt > nowMs + FriendAlarmConfig.MAX_HORIZON_MS + FriendAlarmConfig.EXPIRY_MS) continue
            when {
                nowMs > dueAt + FriendAlarmConfig.EXPIRY_MS -> {
                    if (scheduledAt != null) actions += SyncAction.Cancel(alarm.id)
                    actions += SyncAction.MarkMissed(alarm.id)
                }
                dueAt <= nowMs -> {
                    if (scheduledAt != null) actions += SyncAction.Cancel(alarm.id)
                    actions += SyncAction.RingNow(alarm.id)
                }
                scheduledAt == dueAt -> Unit
                else -> actions += SyncAction.Schedule(alarm.id, dueAt)
            }
        }
        if (complete) {
            state.scheduled.keys.filter { it !in seen }.sorted().forEach { actions += SyncAction.Cancel(it) }
        }
        return actions
    }

    /** Two triggers (AlarmManager and the live listener) can ask for the same alarm: only one ring starts. */
    fun shouldStartRing(id: String, state: LocalAlarmState): Boolean =
        id !in state.ringing && id !in state.handledIds

    fun snooze(nowMs: Long): SnoozePlan =
        SnoozePlan(untilMs = nowMs + FriendAlarmConfig.SNOOZE_MS, remoteStatus = FriendAlarmStatus.SNOOZED)

    /** The sender's wording for a status, honest about the missing push: a "now" alarm may not have rung yet. */
    fun senderStatusLabel(status: String, fireAtMs: Long, nowMs: Long, reply: String?): String = when {
        reply != null -> "일어났어요라고 답했어요"
        status == FriendAlarmStatus.DISMISSED -> "껐어요"
        status == FriendAlarmStatus.SNOOZED -> "5분 뒤 다시 울려요"
        status == FriendAlarmStatus.DELIVERED -> "전달됐어요"
        status == FriendAlarmStatus.MISSED -> "시간이 지나 울리지 못했어요"
        fireAtMs > nowMs -> "예약됨"
        else -> "아직 전달 안 됨"
    }
}

/** Which alarm slot a new alarm takes: the sender can store at most [FriendAlarmConfig.SLOT_COUNT] (rules enforce it). */
object FriendAlarmSlots {
    data class Slot(val index: Int, val status: String, val fireAtMs: Long)

    fun docId(uid: String, slot: Int): String = "${uid}_$slot"

    /** The lowest free slot, else the lowest finished or stale one, else null (all 20 are active). */
    fun pick(existing: List<Slot>, nowMs: Long): Int? {
        val byIndex = existing.associateBy { it.index }
        (0 until FriendAlarmConfig.SLOT_COUNT).firstOrNull { it !in byIndex }?.let { return it }
        return (0 until FriendAlarmConfig.SLOT_COUNT).firstOrNull { index ->
            val slot = byIndex.getValue(index)
            slot.status == FriendAlarmStatus.DISMISSED ||
                slot.status == FriendAlarmStatus.MISSED ||
                slot.fireAtMs < nowMs - FriendAlarmConfig.STALE_SLOT_MS
        }
    }
}

/** When the realtime listener (for "now" alarms) may run: only while the screen is on and DeepOff is showing. */
object FriendAlarmLivePolicy {
    fun shouldListen(
        signedInAndVerified: Boolean,
        screenInteractive: Boolean,
        appUiVisible: Boolean,
        lockOverlayShowing: Boolean,
    ): Boolean = signedInAndVerified && screenInteractive && (appUiVisible || lockOverlayShowing)
}

/** The sender's "when": now, in 10 minutes, or a time of day (the next time the clock shows it). */
object FriendAlarmTiming {
    const val TEN_MINUTES_MS = 10L * 60 * 1000

    /** @return epoch ms of the next [minutesOfDay] strictly after [nowMs] in [zone]. Always within the next 24 hours. */
    fun nextOccurrenceMs(minutesOfDay: Int, nowMs: Long, zone: java.time.ZoneId): Long {
        val minutes = ((minutesOfDay % 1440) + 1440) % 1440
        val now = java.time.Instant.ofEpochMilli(nowMs).atZone(zone)
        var target = now.toLocalDate().atTime(minutes / 60, minutes % 60).atZone(zone)
        if (!target.toInstant().isAfter(now.toInstant())) target = target.plusDays(1)
        return target.toInstant().toEpochMilli()
    }
}
