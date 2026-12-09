package pony.tothemoon.focusguard.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pony.tothemoon.core.database.LockUsageDao
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.focusguard.MainActivity
import pony.tothemoon.focusguard.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DeepOffWidgetProvider : AppWidgetProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun timerPreference(): TimerPreference
        fun lockUsageDao(): LockUsageDao
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val activeTimer = readActiveTimer(context)
                val todayFocusMinutes = readTodayFocusMinutes(context)
                cachedTodayFocusMinutes = todayFocusMinutes
                for (appWidgetId in appWidgetIds) {
                    updateAppWidget(
                        context = context,
                        appWidgetManager = appWidgetManager,
                        appWidgetId = appWidgetId,
                        options = appWidgetManager.getAppWidgetOptions(appWidgetId),
                        activeTimer = activeTimer,
                        todayFocusMinutes = todayFocusMinutes,
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val activeTimer = readActiveTimer(context)
                val todayFocusMinutes = readTodayFocusMinutes(context)
                cachedTodayFocusMinutes = todayFocusMinutes
                updateAppWidget(
                    context = context,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    options = newOptions,
                    activeTimer = activeTimer,
                    todayFocusMinutes = todayFocusMinutes,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val REQUEST_OPEN_APP = 1001
        private const val REQUEST_LOCK_30 = 1030
        private const val REQUEST_LOCK_60 = 1060

        private const val WIDTH_WIDE_THRESHOLD_DP = 210
        private const val HEIGHT_DASHBOARD_THRESHOLD_DP = 110

        private const val COLOR_ACCENT_ORANGE = 0xFFFF6B00.toInt()
        private const val COLOR_TEXT_PRIMARY = 0xFFFFFFFF.toInt()
        private const val COLOR_TEXT_MUTED = 0xFF8E95A5.toInt()

        @Volatile
        private var cachedTodayFocusMinutes: Long = 0L

        fun updateAllWidgets(context: Context) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                val activeTimer = readActiveTimer(context)
                val todayFocusMinutes = readTodayFocusMinutes(context)
                cachedTodayFocusMinutes = todayFocusMinutes
                refreshAllWidgets(context, activeTimer, todayFocusMinutes)
            }
        }

        fun refreshAllWidgets(
            context: Context,
            activeTimer: TimerInfo?,
            todayFocusMinutes: Long = cachedTodayFocusMinutes,
        ) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, DeepOffWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
            for (appWidgetId in appWidgetIds) {
                updateAppWidget(
                    context = context,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    options = appWidgetManager.getAppWidgetOptions(appWidgetId),
                    activeTimer = activeTimer,
                    todayFocusMinutes = todayFocusMinutes,
                )
            }
        }

        private suspend fun readActiveTimer(context: Context): TimerInfo? {
            return runCatching {
                val entryPoint = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    WidgetEntryPoint::class.java,
                )
                entryPoint.timerPreference()
                    .activeTimerFlow
                    .first()
                    ?.takeIf { it.isActive() }
            }.getOrNull()
        }

        private suspend fun readTodayFocusMinutes(context: Context): Long {
            return runCatching {
                val entryPoint = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    WidgetEntryPoint::class.java,
                )
                val totalMillis = entryPoint.lockUsageDao()
                    .observeTotalLockedMillisSince(startOfTodayMillis())
                    .first()
                (totalMillis / 60_000L).coerceAtLeast(0L)
            }.getOrDefault(cachedTodayFocusMinutes)
        }

        private fun startOfTodayMillis(): Long {
            return Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        private fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle,
            activeTimer: TimerInfo?,
            todayFocusMinutes: Long,
        ) {
            val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)

            val layoutId = when {
                minHeight >= HEIGHT_DASHBOARD_THRESHOLD_DP -> R.layout.widget_deepoff_dashboard
                minWidth >= WIDTH_WIDE_THRESHOLD_DP -> R.layout.widget_deepoff_wide
                else -> R.layout.widget_deepoff_compact
            }

            val views = RemoteViews(context.packageName, layoutId)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
            }
            val openAppPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_OPEN_APP,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val lock30PendingIntent = createConfirmLockPendingIntent(
                context = context,
                durationMinutes = 30,
                requestCode = REQUEST_LOCK_30,
            )
            val lock60PendingIntent = createConfirmLockPendingIntent(
                context = context,
                durationMinutes = 60,
                requestCode = REQUEST_LOCK_60,
            )

            views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent)
            views.setOnClickPendingIntent(R.id.btn_lock_30, lock30PendingIntent)

            when (layoutId) {
                R.layout.widget_deepoff_compact -> {
                    if (activeTimer != null) {
                        val remainText = formatRemaining(activeTimer.remainingMillis())
                        views.setTextViewText(R.id.widget_status_text, "잠금 중 · $remainText")
                        views.setTextColor(R.id.widget_status_text, COLOR_ACCENT_ORANGE)
                    } else {
                        views.setTextViewText(R.id.widget_status_text, "대기 중")
                        views.setTextColor(R.id.widget_status_text, COLOR_TEXT_MUTED)
                    }
                }

                R.layout.widget_deepoff_wide -> {
                    views.setOnClickPendingIntent(R.id.btn_lock_60, lock60PendingIntent)
                    views.setTextViewText(
                        R.id.widget_today_summary,
                        formatTodayFocus(todayFocusMinutes),
                    )
                    if (activeTimer != null) {
                        val remainText = formatRemaining(activeTimer.remainingMillis())
                        views.setTextViewText(R.id.widget_status_text, "잠금 중 · $remainText 남음")
                        views.setTextColor(R.id.widget_status_text, COLOR_ACCENT_ORANGE)
                    } else {
                        views.setTextViewText(R.id.widget_status_text, "대기 중")
                        views.setTextColor(R.id.widget_status_text, COLOR_TEXT_PRIMARY)
                    }
                }

                R.layout.widget_deepoff_dashboard -> {
                    views.setOnClickPendingIntent(R.id.btn_lock_60, lock60PendingIntent)
                    if (activeTimer != null) {
                        val remainingMs = activeTimer.remainingMillis()
                        val remainText = formatRemaining(remainingMs)
                        val endTimeText = formatEndTime(remainingMs)
                        val progress = computeProgressPercent(activeTimer)

                        views.setTextViewText(R.id.widget_status_badge, "잠금 중")
                        views.setTextColor(R.id.widget_status_badge, COLOR_ACCENT_ORANGE)
                        views.setTextViewText(R.id.widget_countdown_text, "$remainText 남음")
                        views.setTextColor(R.id.widget_countdown_text, COLOR_TEXT_PRIMARY)
                        views.setTextViewText(R.id.widget_end_time_text, endTimeText)
                        views.setProgressBar(R.id.widget_progress, 100, progress, false)
                    } else {
                        views.setTextViewText(R.id.widget_status_badge, "대기 중")
                        views.setTextColor(R.id.widget_status_badge, COLOR_TEXT_MUTED)
                        views.setTextViewText(R.id.widget_countdown_text, "대기 중")
                        views.setTextColor(R.id.widget_countdown_text, COLOR_TEXT_PRIMARY)
                        views.setTextViewText(
                            R.id.widget_end_time_text,
                            formatTodayFocus(todayFocusMinutes),
                        )
                        views.setProgressBar(R.id.widget_progress, 100, 0, false)
                    }
                }
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun createConfirmLockPendingIntent(
            context: Context,
            durationMinutes: Int,
            requestCode: Int,
        ): PendingIntent {
            val intent = WidgetConfirmActivity.createIntent(context, durationMinutes)
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun formatRemaining(remainingMs: Long): String {
            val totalMinutes = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
            val hours = totalMinutes / 60L
            val minutes = totalMinutes % 60L
            return when {
                hours > 0L && minutes > 0L -> "${hours}시간 ${minutes}분"
                hours > 0L -> "${hours}시간"
                else -> "${minutes}분"
            }
        }

        private fun formatTodayFocus(todayFocusMinutes: Long): String {
            val clamped = todayFocusMinutes.coerceAtLeast(0L)
            val hours = clamped / 60L
            val minutes = clamped % 60L
            return when {
                hours > 0L && minutes > 0L -> "오늘 집중 ${hours}시간 ${minutes}분"
                hours > 0L -> "오늘 집중 ${hours}시간"
                else -> "오늘 집중 ${minutes}분"
            }
        }

        private fun formatEndTime(remainingMs: Long): String {
            val endMs = System.currentTimeMillis() + remainingMs
            val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
            return "${formatter.format(Date(endMs))} 종료"
        }

        private fun computeProgressPercent(activeTimer: TimerInfo): Int {
            val duration = activeTimer.durationMs
            if (duration <= 0L) return 0
            val remaining = activeTimer.remainingMillis()
            val elapsed = (duration - remaining).coerceIn(0L, duration)
            return ((elapsed * 100L) / duration).toInt().coerceIn(0, 100)
        }
    }
}
