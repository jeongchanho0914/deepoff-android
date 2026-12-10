package pony.tothemoon.focusguard.ui.screens.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId

/** What was blocked: a short-form screen, a whole app, or a link inside an in-app browser. */
enum class BlockedKind { SHORTS, REELS, CLIP, APP, IN_APP_BROWSER, SITE }

@Serializable
data class BlockedItem(val timeMs: Long, val packageName: String, val kind: BlockedKind)

/**
 * 홈 › 이번 주 › 막은 것: today's blocks, newest first, at most [MAX]. Kept on the device only
 * (a small JSON list in local preferences); yesterday's items drop out at local midnight.
 */
object BlockedToday {
    const val MAX = 20
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(BlockedItem.serializer())

    fun read(raw: String?, nowMs: Long, zone: ZoneId): List<BlockedItem> {
        if (raw.isNullOrBlank()) return emptyList()
        val all = runCatching { json.decodeFromString(serializer, raw) }.getOrNull() ?: return emptyList()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return all
            .filter { Instant.ofEpochMilli(it.timeMs).atZone(zone).toLocalDate() == today }
            .sortedByDescending { it.timeMs }
            .take(MAX)
    }

    fun add(raw: String?, item: BlockedItem, nowMs: Long, zone: ZoneId): String =
        json.encodeToString(serializer, (listOf(item) + read(raw, nowMs, zone)).sortedByDescending { it.timeMs }.take(MAX))
}
