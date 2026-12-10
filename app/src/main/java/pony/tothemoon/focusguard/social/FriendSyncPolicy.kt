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

/** Red stub: no end time. */
internal fun lockEndsAtMs(active: TimerInfo?, nowWallMs: Long, nowElapsedMs: Long, bootCount: Int): Long = 0L

/** Red stub: the server row is shown as it is. */
internal fun withMyLocalFocus(
    entries: List<FriendLeaderboardEntry>,
    todayMinutes: Int,
    weekMinutes: Int,
    streakDays: Int,
    isFocusing: Boolean,
): List<FriendLeaderboardEntry> = entries
