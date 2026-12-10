package pony.tothemoon.focusguard.social

/** What one sync attempt did. */
internal enum class FriendSyncOutcome { UPLOADED, SKIPPED_NO_FRIENDS }

/** Old behaviour (red stub): uploads whether or not the user has friends. */
internal suspend fun syncOnlyWithFriends(
    friendCount: suspend () -> Int,
    upload: suspend () -> Unit,
): Result<FriendSyncOutcome> = runCatching {
    upload()
    FriendSyncOutcome.UPLOADED
}

/** Old behaviour (red stub): nothing is ever cleaned up. */
internal val LEGACY_USAGE_FIELDS: List<String> = emptyList()

internal fun legacyUsageDeletes(cleanupDone: Boolean, deleteMarker: Any): Map<String, Any> = emptyMap()

internal fun rankFriends(entries: List<FriendLeaderboardEntry>): List<FriendLeaderboardEntry> =
    entries.sortedWith(
        compareByDescending<FriendLeaderboardEntry> { it.todayFocusMinutes }
            .thenByDescending { it.weekFocusMinutes }
            .thenByDescending { it.streakDays }
            .thenByDescending { it.isFocusingNow }
            .thenBy { it.nickname },
    )
