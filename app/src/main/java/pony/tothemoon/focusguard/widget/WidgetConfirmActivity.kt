package pony.tothemoon.focusguard.widget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.model.LockTrigger
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.feature.timer.service.LockController
import javax.inject.Inject

@AndroidEntryPoint
class WidgetConfirmActivity : ComponentActivity() {

    @Inject
    lateinit var lockController: LockController

    @Inject
    lateinit var timerPreference: TimerPreference

    @Inject
    lateinit var appSettingPreference: AppSettingPreference

    private var requestedDurationMinutes by mutableIntStateOf(DEFAULT_DURATION_MINUTES)
    private var requestNonce by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        requestedDurationMinutes = extractDurationMinutes(intent)

        setContent {
            WidgetConfirmContent(
                durationMinutes = requestedDurationMinutes,
                requestNonce = requestNonce,
                loadActiveTimer = {
                    withContext(Dispatchers.IO) {
                        val active = timerPreference.activeTimerFlow.first()?.takeIf { it.isActive() }
                        val dumbPhoneActive = appSettingPreference.settingsFlow.first().isDumbPhoneActive()
                        active != null || dumbPhoneActive
                    }
                },
                onConfirmStart = { minutes ->
                    val startedTimer = withContext(Dispatchers.IO) {
                        val existingActive = timerPreference.activeTimerFlow.first()?.takeIf { it.isActive() }
                        val dumbPhoneActive = appSettingPreference.settingsFlow.first().isDumbPhoneActive()
                        if (existingActive != null || dumbPhoneActive) {
                            return@withContext null
                        }
                        val quickTimer = TimerInfo(
                            hours = minutes / 60,
                            minutes = minutes % 60,
                            lockType = LockType.PHONE_LOCK,
                            lockTrigger = LockTrigger.QUICK_TILE,
                            durationMs = minutes * 60_000L,
                        )
                        lockController.startLock(quickTimer)
                        quickTimer
                    }
                    if (startedTimer != null) {
                        DeepOffWidgetProvider.refreshAllWidgets(this@WidgetConfirmActivity, startedTimer)
                    }
                    finish()
                },
                onDismiss = { finish() },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedDurationMinutes = extractDurationMinutes(intent)
        requestNonce += 1
    }

    private fun extractDurationMinutes(sourceIntent: Intent?): Int {
        return sourceIntent
            ?.getIntExtra(EXTRA_DURATION_MINUTES, DEFAULT_DURATION_MINUTES)
            ?.coerceAtLeast(1)
            ?: DEFAULT_DURATION_MINUTES
    }

    companion object {
        const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"
        private const val DEFAULT_DURATION_MINUTES = 30

        fun createIntent(context: Context, durationMinutes: Int): Intent {
            return Intent(context, WidgetConfirmActivity::class.java).apply {
                action = "pony.tothemoon.focusguard.widget.ACTION_CONFIRM_LOCK_$durationMinutes"
                putExtra(EXTRA_DURATION_MINUTES, durationMinutes)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        }
    }
}

private val ObsidianCardColor = Color(0xFF14161B)
private val ObsidianSurfaceButtonColor = Color(0xFF20242E)
private val AccentOrangeColor = Color(0xFFFF6B00)
private val TextPrimaryColor = Color(0xFFFFFFFF)
private val TextSecondaryColor = Color(0xFF9EA5B5)
private val ScrimColor = Color(0xA6000000)

@Composable
private fun WidgetConfirmContent(
    durationMinutes: Int,
    requestNonce: Int,
    loadActiveTimer: suspend () -> Boolean,
    onConfirmStart: suspend (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var isLoaded by remember(requestNonce) { mutableStateOf(false) }
    var isLockAlreadyActive by remember(requestNonce) { mutableStateOf(false) }
    var isSubmitting by remember(requestNonce) { mutableStateOf(false) }

    LaunchedEffect(requestNonce) {
        isLockAlreadyActive = loadActiveTimer()
        isLoaded = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScrimColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (!isSubmitting) onDismiss() },
            )
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoaded) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(24.dp),
                color = ObsidianCardColor,
                shadowElevation = 16.dp,
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text(
                        text = "DeepOff",
                        color = AccentOrangeColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    if (isLockAlreadyActive) {
                        Text(
                            text = "이미 집중 잠금이 진행 중입니다",
                            color = TextPrimaryColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 25.sp,
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "현재 세션이 종료된 뒤 새 잠금을 시작할 수 있습니다.",
                            color = TextSecondaryColor,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentOrangeColor,
                                contentColor = TextPrimaryColor,
                            ),
                        ) {
                            Text(
                                text = "확인",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else {
                        val durationLabel = formatDurationLabel(durationMinutes)

                        Text(
                            text = "${durationLabel} 폰 전체 잠금을 시작할까요?",
                            color = TextPrimaryColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 25.sp,
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "시작하면 종료 시간까지 중도 해제할 수 없습니다.",
                            color = TextSecondaryColor,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = { if (!isSubmitting) onDismiss() },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ObsidianSurfaceButtonColor,
                                    contentColor = Color(0xFFD5DAE5),
                                ),
                            ) {
                                Text(
                                    text = "취소",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            Button(
                                onClick = {
                                    if (!isSubmitting) {
                                        isSubmitting = true
                                        scope.launch {
                                            onConfirmStart(durationMinutes)
                                        }
                                    }
                                },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentOrangeColor,
                                    contentColor = TextPrimaryColor,
                                ),
                            ) {
                                Text(
                                    text = "잠금 시작",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDurationLabel(durationMinutes: Int): String {
    val hours = durationMinutes / 60
    val minutes = durationMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}시간 ${minutes}분"
        hours > 0 -> "${hours}시간"
        else -> "${minutes}분"
    }
}
