package pony.tothemoon.core.friendalarm

import pony.tothemoon.focusguard.ui.screens.MockCharacter
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.onClick
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.focusguard.ui.components.GlassButton
import pony.tothemoon.focusguard.ui.components.PrimaryButton
import pony.tothemoon.focusguard.ui.components.character.Character
import pony.tothemoon.focusguard.ui.screens.Caption
import pony.tothemoon.focusguard.ui.screens.InfoChip
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.GlassBackdrop
import pony.tothemoon.focusguard.ui.theme.ThemeSettings
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pony.tothemoon.core.safety.FriendAlarmLockPolicy
import pony.tothemoon.feature.timer.service.LockScreenService
import pony.tothemoon.focusguard.ui.CharacterAvatar
import pony.tothemoon.focusguard.ui.DarkDeepOffPalette
import pony.tothemoon.focusguard.ui.FocusGuardProTheme
import kotlin.math.roundToInt

/**
 * The ring of a friend alarm: a real full-screen alarm (it shows over the lock screen and turns the screen on).
 * Big sender character, their name and phrase, swipe to dismiss, snooze 5 minutes, one "일어났어요" reply.
 * It also rings during an active DeepOff lock: the lock overlay steps aside while this screen is up
 * (FriendAlarmLockPolicy) and returns when it ends.
 */
class FriendAlarmRingActivity : ComponentActivity() {
    private val repo = FriendAlarmRepository()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var store: FriendAlarmLocalStore
    private val queue = mutableStateListOf<String>()
    private var ringtone: Ringtone? = null
    private var steppedAsideForLock = false
    /** Alarms the user answered here (dismissed or snoozed). Leaving the screen snoozes the rest. */
    private val answered = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = FriendAlarmLocalStore(this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enqueue(intent)
        stepAsideLockOverlay()
        startSound()
        setContent {
            val theme by remember { AppSettingPreference(applicationContext).themeSettingsFlow }.collectAsState(initial = ThemeSettings())
            FocusGuardProTheme(settings = theme) {
                val id = queue.firstOrNull()
                if (id == null) {
                    LaunchedEffect(Unit) { finish() }
                } else {
                    RingScreen(
                        id = id,
                        stored = store.alarm(id),
                        lockActive = LockScreenService.isLockOverlayActive,
                        onShown = { appScope.launch { repo.setStatus(id, FriendAlarmStatus.DELIVERED) } },
                        onDismiss = { dismiss(id) },
                        onSnooze = { snooze(id) },
                        onReply = { appScope.launch { repo.replyAwake(id) } },
                        onClose = { next(id) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        enqueue(intent)
    }

    private fun enqueue(intent: Intent?) {
        val id = intent?.getStringExtra(FriendAlarmScheduler.EXTRA_ALARM_ID) ?: return
        if (id !in queue) queue += id
    }

    private fun dismiss(id: String) {
        answered += id
        stopSound()
        store.markHandled(id)
        FriendAlarmRinger.cancelNotification(this, id)
        FriendAlarmScheduler.cancel(this, id)
        appScope.launch { repo.setStatus(id, FriendAlarmStatus.DISMISSED) }
    }

    private fun snooze(id: String) {
        snoozeQuietly(id)
        next(id)
    }

    private fun snoozeQuietly(id: String) {
        answered += id
        stopSound()
        val plan = FriendAlarmPolicy.snooze(System.currentTimeMillis())
        store.setSnooze(id, plan.untilMs)
        store.endRinging(id)
        store.markScheduled(id, plan.untilMs)
        FriendAlarmScheduler.schedule(this, id, plan.untilMs)
        FriendAlarmRinger.cancelNotification(this, id)
        appScope.launch { repo.setStatus(id, plan.remoteStatus) }
    }

    private fun next(id: String) {
        queue.remove(id)
        if (queue.isNotEmpty()) startSound() else finish()
    }

    /** Idempotent: the lock overlay returns as soon as this screen is not in front, and once more on destroy. */
    private fun restoreLockOverlay() {
        if (!steppedAsideForLock) return
        steppedAsideForLock = false
        if (FriendAlarmLockPolicy.shouldRestoreAfterRing(LockScreenService.isLockOverlayActive)) {
            startLockService(LockScreenService.ACTION_RESTORE_OVERLAY)
        }
    }

    override fun onStop() {
        // HOME, back, recents, another app or the screen turning off: the ring is not in front any more, so the lock
        // must not stay open behind it. Unanswered alarms are snoozed (5 min) instead of ringing on unseen.
        val unanswered = queue.filter { it !in answered }
        val decision = FriendAlarmLockPolicy.onLeaveRingScreen(unanswered.size, isChangingConfigurations)
        if (decision.snoozeUnanswered) unanswered.forEach { snoozeQuietly(it) }
        if (decision.endRingAndRestoreLock) {
            stopSound()
            restoreLockOverlay()
            if (!isFinishing) finish()
        }
        super.onStop()
    }

    private fun stepAsideLockOverlay() {
        if (!FriendAlarmLockPolicy.shouldStepAsideForRing(LockScreenService.isLockOverlayActive)) return
        steppedAsideForLock = true
        startLockService(LockScreenService.ACTION_ALLOW_FRIEND_ALARM_RING)
    }

    private fun startLockService(action: String) {
        runCatching { startService(Intent(this, LockScreenService::class.java).setAction(action)) }
    }

    private fun startSound() {
        stopSound()
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                isLooping = true
                play()
            }
        }
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION") getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 500), 0))
        }
    }

    private fun stopSound() {
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator?.cancel()
            } else {
                @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.cancel()
            }
        }
    }

    override fun onDestroy() {
        stopSound()
        queue.forEach { store.endRinging(it) }
        restoreLockOverlay()
        super.onDestroy()
    }
}

/** The ring itself; `internal` so the debug screen gallery can show it with a sample alarm. */
@Composable
internal fun RingScreen(
    id: String,
    stored: StoredAlarm?,
    lockActive: Boolean,
    onShown: () -> Unit,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
    onReply: () -> Unit,
    onClose: () -> Unit,
) {
    val c = DeepOff.colors
    var dismissed by remember(id) { mutableStateOf(false) }
    var replied by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) { onShown() }
    val name = stored?.senderName ?: "친구"
    val character = ProfileCharacter.fromId(stored?.senderCharacterId)
    val phrase = stored?.alarm?.content?.displayText() ?: "알람이 울려요"
    val time = remember(id) { SimpleDateFormat("a h:mm", Locale.KOREA).format(Date()) }

    GlassBackdrop(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                InfoChip(if (lockActive) "알람 · 집중 잠금 중" else "알람", large = true)
                InfoChip(time, large = true)
            }
            Spacer(Modifier.weight(1f))
            val pulse = rememberInfiniteTransition(label = "pulse")
            val grow by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1600)), label = "grow")
            Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
                if (!dismissed) {
                    // Three rings travelling outwards (alarm-ring.html `.rings`).
                    for (k in 0 until 3) {
                        val t = (grow + k / 3f) % 1f
                        Box(
                            Modifier.size(170.dp).scale(1f + t * 0.62f).alpha((1f - t) * 0.55f)
                                .border(2.dp, c.accent, CircleShape),
                        )
                    }
                }
                MockCharacter(character.ordinal, box = 156.dp, live = true, sleeping = dismissed && replied, praise = dismissed && !replied)
            }
            Text(
                "${name}님이 보냈어요", style = DeepOff.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.text2,
                modifier = Modifier.padding(top = 14.dp),
            )
            Text(
                phrase, style = DeepOff.type.h1.copy(fontSize = 34.sp), color = c.text,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
            )
            Text(time, style = DeepOff.type.timer.copy(fontSize = 56.sp), color = c.text, modifier = Modifier.padding(top = 10.dp))
            if (lockActive) Caption("알람은 잠금 중에도 항상 울려요", center = true, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.weight(1f))
            if (!dismissed) {
                SwipeToDismiss(onDone = { dismissed = true; onDismiss() })
                Box(
                    Modifier.padding(top = 12.dp).fillMaxWidth().height(52.dp).clip(DeepOffShapes.Pill).clickable(onClick = onSnooze),
                    contentAlignment = Alignment.Center,
                ) { Text("5분 뒤 다시 알림", style = DeepOff.type.rowTitle, color = c.text) }
            } else {
                if (!replied) {
                    PrimaryButton("일어났어요", { replied = true; onReply() }, Modifier.fillMaxWidth())
                } else {
                    Text("답장을 보냈어요", style = DeepOff.type.body, color = c.text2, modifier = Modifier.padding(bottom = 8.dp))
                }
                GlassButton(if (lockActive) "잠금으로 돌아가기" else "닫기", onClose, Modifier.fillMaxWidth().padding(top = 10.dp))
            }
        }
    }
}

/** "길게 밀어서 끄기": drag the knob to the end; letting go early springs it back. */
@Composable
private fun SwipeToDismiss(onDone: () -> Unit) {
    val c = DeepOff.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val knob = 56.dp
    val knobPx = with(density) { knob.toPx() }
    val inset = with(density) { 4.dp.toPx() }
    val offset = remember { Animatable(0f) }
    var widthPx by remember { mutableStateOf(0f) }
    val maxTravel = maxOf(0f, widthPx - knobPx - 2 * inset)
    Box(
        Modifier.fillMaxWidth().height(64.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .glass(glassStyle(raised = true), DeepOffShapes.Pill)
            .semantics { contentDescription = "길게 밀어서 끄기"; onClick(label = "끄기") { onDone(); true } }
            .pointerInput(maxTravel) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch { if (offset.value >= maxTravel * 0.9f) onDone() else offset.animateTo(0f) }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                ) { change, drag ->
                    change.consume()
                    scope.launch { offset.snapTo((offset.value + drag).coerceIn(0f, maxTravel)) }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text("길게 밀어서 끄기", style = DeepOff.type.body.copy(fontWeight = FontWeight.Medium), color = c.text2, modifier = Modifier.align(Alignment.Center))
        Box(
            Modifier.offset { IntOffset((offset.value + inset).roundToInt(), 0) }
                .size(knob).clip(CircleShape).background(c.accent),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = c.onAccent) }
    }
}
