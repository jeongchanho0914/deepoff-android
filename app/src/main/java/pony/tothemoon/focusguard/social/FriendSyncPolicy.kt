package pony.tothemoon.focusguard.social

import pony.tothemoon.core.model.TimerInfo

/** What one sync attempt did. */
internal enum class FriendSyncOutcome { UPLOADED, SKIPPED_NO_FRIENDS }

/**
 * Nothing leaves the phone unless the user has at least one friend. The friend count is read first; if that read
 * fails the sync fails closed (no upload) and the error is returned.
 */
internal suspend fun syncOnlyWithFriends(
    friendCount: suspend () -> Int,
    upload: suspend () -> Unit,
): Result<FriendSyncOutcome> = runCatching {
    if (friendCount() <= 0) {
        FriendSyncOutcome.SKIPPED_NO_FRIENDS
    } else {
        upload()
        FriendSyncOutcome.UPLOADED
    }
}

/** Fields older apps uploaded about phone usage. They are no longer written, read or allowed by the rules. */
internal val LEGACY_USAGE_FIELDS: List<String> =
    listOf("todayUsageMinutes", "dailyUsageMinutes", "activityStatus", "isFocusing")

/** Friends rank by focus time only: today, then this week, then streak; ties go to who is focusing, then name. */
internal fun rankFriends(entries: List<FriendLeaderboardEntry>): List<FriendLeaderboardEntry> =
    entries.sortedWith(
        compareByDescending<FriendLeaderboardEntry> { it.todayFocusMinutes }
            .thenByDescending { it.weekFocusMinutes }
            .thenByDescending { it.streakDays }
            .thenByDescending { it.isFocusingNow }
            .thenBy { it.nickname },
    )

/**
 * Wall-clock time at which the running lock ends, 0 without one. It adds the time left (measured on the
 * monotonic clock within a boot) to now, so moving the phone's clock does not stretch or shrink the lock.
 */
internal fun lockEndsAtMs(active: TimerInfo?, nowWallMs: Long, nowElapsedMs: Long, bootCount: Int): Long {
    val left = active?.remainingMillis(nowWallMs, nowElapsedMs, bootCount) ?: 0L
    return if (left > 0L) nowWallMs + left else 0L
}

/**
 * My own row shows this phone's focus numbers, not the server's: without friends nothing is uploaded, so the
 * stored row is empty or old.
 */
internal fun withMyLocalFocus(
    entries: List<FriendLeaderboardEntry>,
    todayMinutes: Int,
    weekMinutes: Int,
    streakDays: Int,
    isFocusing: Boolean,
): List<FriendLeaderboardEntry> = rankFriends(
    entries.map {
        if (!it.isMe) {
            it
        } else {
            it.copy(
                todayFocusMinutes = todayMinutes,
                weekFocusMinutes = weekMinutes,
                streakDays = streakDays,
                isFocusingNow = isFocusing,
            )
        }
    },
)

/** How long an uploaded "focusing" flag is believed when nothing says when the lock ends. */
private const val STALE_FOCUS_WINDOW_MS = 24L * 60L * 60L * 1000L

/**
 * Whether a stored "focusing" flag is still true. The lock's end time wins when it belongs to this lock: the
 * phone that locked may never upload again (app closed, last friend removed).
 */
internal fun isStillFocusing(flag: Boolean, startMs: Long, endsAtMs: Long, nowMs: Long): Boolean {
    val ended = endsAtMs > 0L && endsAtMs >= startMs && nowMs >= endsAtMs
    return flag && !ended && (startMs == 0L || (nowMs - startMs) in 0L..STALE_FOCUS_WINDOW_MS)
}
