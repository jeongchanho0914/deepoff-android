package pony.tothemoon.focusguard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import pony.tothemoon.core.safety.FriendUnlockPolicy
import pony.tothemoon.core.safety.UnlockRequest

/**
 * "해제 요청" cards for the friends screen: a friend asks to end their current lock early. The card shows who
 * asked, the optional short reason and the time left: nothing about which apps are blocked.
 */
@Composable
fun FriendUnlockApprovalSection(
    requests: List<UnlockRequest>,
    myUid: String,
    nameOf: (String) -> String,
    onApprove: (String) -> Unit,
    onDeny: (String) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(requests.isNotEmpty()) {
        while (requests.isNotEmpty()) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val open = requests.filter { FriendUnlockPolicy.canRespond(it, myUid, nowMs) }
    if (open.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "해제 요청",
            color = palette.textPrimary,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.surface),
        ) {
            open.forEach { request ->
                val left = FriendUnlockPolicy.remainingMs(request, nowMs) / 1000L
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${nameOf(request.requesterUid)}님이 잠금을 풀어 달라고 해요",
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (request.reason.isNotBlank()) {
                            Text(
                                text = request.reason,
                                color = palette.textSecondary,
                                fontSize = 12.5.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = String.format("남은 시간 %02d:%02d · 지금 잠금 한 번만 풀려요", left / 60, left % 60),
                            style = TabularTextStyle,
                            color = palette.textTertiary,
                            fontSize = 12.sp,
                        )
                    }
                    ActionChip("거절", palette.surfaceElevated, palette.textSecondary) { onDeny(request.id) }
                    ActionChip("승인", palette.accent, palette.onAccent) { onApprove(request.id) }
                }
            }
        }
    }
}

@Composable
private fun ActionChip(
    label: String,
    background: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, color = content, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}
