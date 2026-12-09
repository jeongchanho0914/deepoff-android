package pony.tothemoon.core.friendalarm

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * The periodic check for alarms that were sent while this phone was not looking. 15 minutes is WorkManager's
 * minimum and Android batches it into the system's maintenance windows, so it costs one small query now and then,
 * only with a network and not on a low battery. It does nothing when no verified user is signed in.
 */
class FriendAlarmWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { FriendAlarmCoordinator.sync(applicationContext) }
        return Result.success()
    }
}

object FriendAlarmWork {
    private const val NAME = "friend_alarm_check"

    fun ensurePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<FriendAlarmWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }

    fun cancel(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(NAME) }
    }
}
