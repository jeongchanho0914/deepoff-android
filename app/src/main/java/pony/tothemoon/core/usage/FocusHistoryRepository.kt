package pony.tothemoon.core.usage

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pony.tothemoon.core.database.LockUsageDao
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Focus minutes per day for the last 15 weeks (잔디), from the saved lock sessions. On-device only. */
@Singleton
class FocusHistoryRepository @Inject constructor(
    private val lockUsageDao: LockUsageDao,
) {
    fun observe(
        nowMs: () -> Long = System::currentTimeMillis,
        zone: () -> ZoneId = { ZoneId.systemDefault() },
    ): Flow<List<DayFocus>> {
        val since = FocusHistory.windowStartMs(nowMs(), zone())
        return lockUsageDao.observeSince(since).map { rows ->
            FocusHistory.dailyMinutes(rows.map { it.startAt to it.endAt }, nowMs(), zone())
        }
    }
}
