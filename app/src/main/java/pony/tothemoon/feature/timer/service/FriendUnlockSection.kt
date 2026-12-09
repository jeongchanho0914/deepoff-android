package pony.tothemoon.feature.timer.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.core.safety.FriendUnlockPolicy
import pony.tothemoon.core.safety.UnlockRequest
import pony.tothemoon.core.safety.UnlockRequestStatus
import pony.tothemoon.focusguard.social.FriendUnlockRepository
import pony.tothemoon.focusguard.social.UnlockFriend
import pony.tothemoon.focusguard.ui.FocusColors

private sealed interface FriendUnlockUi {
    data object Closed : FriendUnlockUi
    data object Loading : FriendUnlockUi
    data class Picking(val friends: List<UnlockFriend>, val selected: Set<String>) : FriendUnlockUi
    data object Sending : FriendUnlockUi
    data class Waiting(val requestId: String, val expiresAtMs: Long) : FriendUnlockUi
    data class Notice(val text: String) : FriendUnlockUi
}

/** True while the screen is on. The snapshot listener below runs only then, so a sleeping phone is not woken. */
@Composable
private fun rememberScreenOn(): Boolean {
    val context = LocalContext.current
    var screenOn by remember {
        mutableStateOf((context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive == true)
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                screenOn = intent?.action == Intent.ACTION_SCREEN_ON
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        context.registerReceiver(receiver, filter)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return screenOn
}

/**
 * "친구에게 해제 요청" for the lock screen: pick friends, send, wait up to 10 minutes. One approval ends only
 * this lock session. The request holds no app names or usage details.
 */
@Composable
internal fun FriendUnlockSection(
    timer: TimerInfo,
    repository: FriendUnlockRepository,
    onApproved: (UnlockRequest) -> Unit,
    fontSizeSp: Int,
) {
    val sessionId = remember(timer.startWallTimeMs) { FriendUnlockPolicy.lockSessionId(timer.startWallTimeMs) }
    val screenOn = rememberScreenOn()
    val scope = rememberCoroutineScope()
    var ui by remember(sessionId) {
        mutableStateOf<FriendUnlockUi>(
            repository.store.pendingFor(sessionId)
                ?.takeIf { it.expiresAtMs > System.currentTimeMillis() }
                ?.let { FriendUnlockUi.Waiting(it.requestId, it.expiresAtMs) }
                ?: FriendUnlockUi.Closed,
        )
    }

    val waiting = ui as? FriendUnlockUi.Waiting
    var deadlineMs by remember(waiting?.requestId) { mutableLongStateOf(waiting?.expiresAtMs ?: 0L) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Snapshot listener: only while a request is waiting AND the screen is on.
    LaunchedEffect(waiting?.requestId, screenOn) {
        val id = waiting?.requestId ?: return@LaunchedEffect
        if (!screenOn) return@LaunchedEffect
        repository.observeRequest(id).collect { request ->
            if (request == null) return@collect
            deadlineMs = FriendUnlockPolicy.effectiveExpiryMs(request)
            when (request.status) {
                UnlockRequestStatus.APPROVED -> onApproved(request)
                UnlockRequestStatus.DENIED -> {
                    repository.remove(id)
                    ui = FriendUnlockUi.Notice("친구가 해제 요청을 거절했어요.")
                }
                else -> Unit
            }
        }
    }
    // Countdown tick, also only while the screen is on.
    LaunchedEffect(waiting?.requestId, screenOn) {
        val id = waiting?.requestId ?: return@LaunchedEffect
        while (screenOn) {
            nowMs = System.currentTimeMillis()
            if (nowMs >= deadlineMs) {
                repository.expireAndRemove(id)
                ui = FriendUnlockUi.Notice("요청이 만료됐어요. 다시 보낼 수 있어요.")
                return@LaunchedEffect
            }
            delay(1_000L)
        }
    }

    val labelColor = FocusColors.TextSecondary
    val size = (fontSizeSp - 1).sp
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        when (val current = ui) {
            FriendUnlockUi.Closed -> LinkText("친구에게 해제 요청", labelColor, size) {
                ui = FriendUnlockUi.Loading
                scope.launch {
                    repository.loadFriends().fold(
                        onSuccess = { friends ->
                            ui = if (friends.isEmpty()) {
                                FriendUnlockUi.Notice("요청을 보낼 친구가 아직 없어요.")
                            } else {
                                FriendUnlockUi.Picking(friends, emptySet())
                            }
                        },
                        onFailure = { ui = FriendUnlockUi.Notice("친구 목록을 불러오지 못했어요.") },
                    )
                }
            }
            FriendUnlockUi.Loading -> Text("친구 목록을 불러오는 중…", color = labelColor, fontSize = size)
            is FriendUnlockUi.Picking -> {
                Text("승인해 줄 친구 (최대 ${FriendUnlockPolicy.MAX_RECIPIENTS}명)", color = labelColor, fontSize = size)
                current.friends.take(8).forEach { friend ->
                    val picked = friend.uid in current.selected
                    LinkText(
                        text = (if (picked) "✓ " else "○ ") + friend.nickname,
                        color = if (picked) FocusColors.PureWhite else labelColor,
                        size = size,
                        bold = picked,
                    ) {
                        val next = if (picked) current.selected - friend.uid else current.selected + friend.uid
                        if (next.size <= FriendUnlockPolicy.MAX_RECIPIENTS) ui = current.copy(selected = next)
                    }
                }
                if (current.selected.isNotEmpty()) {
                    LinkText("요청 보내기 (${current.selected.size}명)", FocusColors.PureWhite, size, bold = true) {
                        ui = FriendUnlockUi.Sending
                        scope.launch {
                            repository.sendRequest(sessionId, current.selected.toList()).fold(
                                onSuccess = { ui = FriendUnlockUi.Waiting(it.requestId, it.expiresAtMs) },
                                onFailure = {
                                    ui = FriendUnlockUi.Notice("요청을 보내지 못했어요. 휴대폰 시간이 맞는지 확인해 주세요.")
                                },
                            )
                        }
                    }
                }
                LinkText("닫기", labelColor, size) { ui = FriendUnlockUi.Closed }
            }
            FriendUnlockUi.Sending -> Text("요청을 보내는 중…", color = labelColor, fontSize = size)
            is FriendUnlockUi.Waiting -> {
                val sec = ((deadlineMs - nowMs) / 1000L).coerceAtLeast(0L)
                Text(
                    text = String.format("친구 승인을 기다리는 중 %02d:%02d", sec / 60, sec % 60),
                    color = labelColor,
                    fontSize = size,
                )
            }
            is FriendUnlockUi.Notice -> LinkText(current.text, labelColor, size) { ui = FriendUnlockUi.Closed }
        }
    }
}

@Composable
private fun LinkText(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    size: androidx.compose.ui.unit.TextUnit,
    bold: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        color = color,
        fontSize = size,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
