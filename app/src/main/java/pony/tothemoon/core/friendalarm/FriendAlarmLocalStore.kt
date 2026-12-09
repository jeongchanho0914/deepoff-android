package pony.tothemoon.core.friendalarm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** An alarm as this phone remembers it, so a scheduled alarm can ring with no network. Only phrase and sender. */
data class StoredAlarm(
    val alarm: FriendAlarm,
    val senderName: String,
    val senderCharacterId: String?,
)

/** SharedPreferences-backed state for [FriendAlarmPolicy]. Everything is small (a handful of ids). */
class FriendAlarmLocalStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("friend_alarm_local", Context.MODE_PRIVATE)

    @Synchronized
    fun state(nowMs: Long = System.currentTimeMillis()): LocalAlarmState = LocalAlarmState(
        handledIds = readList(KEY_HANDLED).toSet(),
        scheduled = readMap(KEY_SCHEDULED),
        snoozeUntil = readMap(KEY_SNOOZE),
        ringing = readMap(KEY_RINGING).filterValues { nowMs - it < RINGING_STALE_MS }.keys,
    )

    @Synchronized fun markScheduled(id: String, atMs: Long) = putMap(KEY_SCHEDULED, readMap(KEY_SCHEDULED) + (id to atMs))
    @Synchronized fun clearScheduled(id: String) = putMap(KEY_SCHEDULED, readMap(KEY_SCHEDULED) - id)
    @Synchronized fun markRinging(id: String, nowMs: Long) = putMap(KEY_RINGING, readMap(KEY_RINGING) + (id to nowMs))
    @Synchronized fun endRinging(id: String) = putMap(KEY_RINGING, readMap(KEY_RINGING) - id)
    @Synchronized fun setSnooze(id: String, untilMs: Long) = putMap(KEY_SNOOZE, readMap(KEY_SNOOZE) + (id to untilMs))

    /** Dismissed or skipped: never ring again, and forget everything else about it. */
    @Synchronized
    fun markHandled(id: String) {
        val handled = (readList(KEY_HANDLED) + id).distinct().takeLast(MAX_HANDLED)
        prefs.edit()
            .putString(KEY_HANDLED, JSONArray(handled).toString())
            .putString(KEY_SCHEDULED, mapJson(readMap(KEY_SCHEDULED) - id))
            .putString(KEY_SNOOZE, mapJson(readMap(KEY_SNOOZE) - id))
            .putString(KEY_RINGING, mapJson(readMap(KEY_RINGING) - id))
            .remove(alarmKey(id))
            .apply()
    }

    @Synchronized
    fun saveAlarm(stored: StoredAlarm) {
        val a = stored.alarm
        val json = JSONObject()
            .put("id", a.id).put("from", a.from).put("to", a.to)
            .put("kind", a.content.kind).put("text", a.content.text)
            .put("fireAt", a.fireAtMs).put("createdAt", a.createdAtMs).put("status", a.status)
            .put("name", stored.senderName).put("char", stored.senderCharacterId ?: "")
        prefs.edit().putString(alarmKey(a.id), json.toString()).apply()
    }

    @Synchronized
    fun alarm(id: String): StoredAlarm? = prefs.getString(alarmKey(id), null)?.let(::parse)

    /** Alarms still to ring that this phone knows (used after a reboot, before any network). */
    @Synchronized
    fun activeAlarms(): List<FriendAlarm> {
        val handled = readList(KEY_HANDLED).toSet()
        return prefs.all.keys.filter { it.startsWith(ALARM_PREFIX) }
            .mapNotNull { key -> prefs.getString(key, null)?.let(::parse)?.alarm }
            .filter { it.id !in handled && it.status in FriendAlarmStatus.ACTIVE }
    }

    private fun parse(raw: String): StoredAlarm? = runCatching {
        val j = JSONObject(raw)
        StoredAlarm(
            alarm = FriendAlarm(
                id = j.getString("id"), from = j.getString("from"), to = j.getString("to"),
                content = AlarmContent(j.getString("kind"), j.getString("text")),
                fireAtMs = j.getLong("fireAt"), createdAtMs = j.getLong("createdAt"), status = j.getString("status"),
            ),
            senderName = j.optString("name", "친구").ifBlank { "친구" },
            senderCharacterId = j.optString("char", "").ifBlank { null },
        )
    }.getOrNull()

    private fun alarmKey(id: String) = ALARM_PREFIX + id

    private fun readList(key: String): List<String> = runCatching {
        val arr = JSONArray(prefs.getString(key, "[]"))
        (0 until arr.length()).map { arr.getString(it) }
    }.getOrDefault(emptyList())

    private fun readMap(key: String): Map<String, Long> = runCatching {
        val obj = JSONObject(prefs.getString(key, "{}"))
        obj.keys().asSequence().associateWith { obj.getLong(it) }
    }.getOrDefault(emptyMap())

    private fun mapJson(map: Map<String, Long>): String = JSONObject(map as Map<*, *>).toString()
    private fun putMap(key: String, map: Map<String, Long>) = prefs.edit().putString(key, mapJson(map)).apply()

    private companion object {
        const val KEY_HANDLED = "handled"
        const val KEY_SCHEDULED = "scheduled"
        const val KEY_SNOOZE = "snooze"
        const val KEY_RINGING = "ringing"
        const val ALARM_PREFIX = "alarm_"
        const val MAX_HANDLED = 200
        /** A ring that never reached the screen must not block the same alarm forever. */
        const val RINGING_STALE_MS = 10L * 60 * 1000
    }
}
