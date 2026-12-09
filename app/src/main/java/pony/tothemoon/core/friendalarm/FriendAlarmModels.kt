package pony.tothemoon.core.friendalarm

/** Numbers shared by the sender, the receiver and firestore.rules (keep them in sync with the rules). */
object FriendAlarmConfig {
    const val MAX_CUSTOM_TEXT = 16
    const val SLOT_COUNT = 20
    const val MAX_HORIZON_MS = 7L * 24 * 60 * 60 * 1000
    const val STALE_SLOT_MS = 24L * 60 * 60 * 1000
    /** An alarm that could not ring within this time after it was due is skipped instead of ringing late. */
    const val EXPIRY_MS = 30L * 60 * 1000
    const val SNOOZE_MS = 5L * 60 * 1000
    const val REPLY_AWAKE = "일어났어요"
    const val COLLECTION = "friendAlarms"
}

object FriendAlarmStatus {
    const val PENDING = "pending"
    const val DELIVERED = "delivered"
    const val SNOOZED = "snoozed"
    const val DISMISSED = "dismissed"
    const val MISSED = "missed"

    /** What the recipient still has to ring. */
    val ACTIVE = listOf(PENDING, SNOOZED)
}

/** The five preset phrases (design: alarm-send). The id is what is sent; the label is shown. */
enum class AlarmPreset(val id: String, val label: String) {
    WAKE("wake", "지금 일어나"),
    FOCUS("focus", "집중 시작해"),
    REST("rest", "쉬자"),
    SLEEP("sleep", "자러 갈 시간이야"),
    WATER("water", "물 마시자");

    companion object {
        fun fromId(id: String?): AlarmPreset? = entries.firstOrNull { it.id == id }
    }
}

const val ALARM_KIND_PRESET = "preset"
const val ALARM_KIND_CUSTOM = "custom"

/** What goes in the alarm: a preset id or a short own text. Never app names or usage. */
data class AlarmContent(val kind: String, val text: String) {
    /** The line the recipient sees. An unknown preset id (newer app) falls back to a neutral line. */
    fun displayText(): String =
        if (kind == ALARM_KIND_PRESET) AlarmPreset.fromId(text)?.label ?: "알람이 왔어요" else text

    companion object {
        fun preset(preset: AlarmPreset) = AlarmContent(ALARM_KIND_PRESET, preset.id)

        /** Trimmed custom text, or null when blank or longer than [FriendAlarmConfig.MAX_CUSTOM_TEXT]. */
        fun custom(raw: String): AlarmContent? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.length > FriendAlarmConfig.MAX_CUSTOM_TEXT) return null
            return AlarmContent(ALARM_KIND_CUSTOM, trimmed)
        }
    }
}

data class FriendAlarm(
    val id: String,
    val from: String,
    val to: String,
    val content: AlarmContent,
    val fireAtMs: Long,
    val createdAtMs: Long,
    val status: String,
    val reply: String? = null,
)
