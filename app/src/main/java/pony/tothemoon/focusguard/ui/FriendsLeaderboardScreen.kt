package pony.tothemoon.focusguard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import pony.tothemoon.focusguard.social.ActivityStatus
import pony.tothemoon.focusguard.social.FriendLeaderboardEntry
import pony.tothemoon.focusguard.social.FriendRequestItem

@Composable
fun FriendsLeaderboardScreen(
    myFriendCode: String,
    entries: List<FriendLeaderboardEntry>,
    incomingRequests: List<FriendRequestItem>,
    isLoading: Boolean,
    statusMessage: String?,
    onRefresh: () -> Unit,
    onSendFriendRequest: (input: String) -> Unit,
    onAcceptRequest: (fromUid: String) -> Unit,
    onRejectRequest: (fromUid: String) -> Unit,
    onRemoveFriend: (friendUid: String) -> Unit,
    onClearStatus: () -> Unit,
    sentAlarms: List<pony.tothemoon.core.friendalarm.FriendAlarm> = emptyList(),
    onSendAlarm: (toUid: String, content: pony.tothemoon.core.friendalarm.AlarmContent, fireAtMs: Long?, onResult: (Boolean, String) -> Unit) -> Unit = { _, _, _, _ -> },
    onOpenAlarmSend: () -> Unit = {},
) {
    val palette = LocalDeepOffPalette.current

    var showAddDialog by remember { mutableStateOf(false) }
    var selectedFriend by remember { mutableStateOf<FriendLeaderboardEntry?>(null) }
    var pendingRemoveFriend by remember { mutableStateOf<FriendLeaderboardEntry?>(null) }

    val sortedEntries = remember(entries) {
        entries.sortedWith(
            compareByDescending<FriendLeaderboardEntry> { it.isMe }
                .thenByDescending { it.isFocusingNow }
                .thenByDescending { it.todayFocusMinutes }
                .thenBy { it.nickname },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "친구",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        letterSpacing = (-0.4).sp,
                    )
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.surface)
                            .clickable(enabled = !isLoading) { onRefresh() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = palette.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "새로고침",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // 상태 알림 배너
            if (!statusMessage.isNullOrBlank()) {
                item {
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = statusMessage,
                                color = palette.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onClearStatus, modifier = Modifier.size(24.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "닫기",
                                    tint = palette.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 받은 친구 요청 섹션 (쌍방 수락 필요)
            if (incomingRequests.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "받은 친구 요청",
                                color = palette.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.accentSoft)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "${incomingRequests.size}",
                                    style = TabularTextStyle,
                                    color = palette.accent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(palette.surface),
                        ) {
                            incomingRequests.forEachIndexed { idx, req ->
                                val displayName = req.fromDisplayName.trim()
                                    .ifBlank { req.fromUsername.trim() }
                                    .ifBlank { req.fromFriendCode.trim() }
                                val subtitleId = req.fromUsername.trim()
                                    .takeIf { it.isNotBlank() && !it.equals(displayName, ignoreCase = true) }
                                    .orEmpty()

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AvatarWithLiveDot(
                                        photoBase64 = "",
                                        fallbackName = displayName,
                                        size = 40.dp,
                                        isFocusingNow = false,
                                        dotBorderColor = palette.surface,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = displayName,
                                            color = palette.textPrimary,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (subtitleId.isNotBlank()) {
                                            Text(
                                                text = subtitleId,
                                                style = TabularTextStyle,
                                                color = palette.textTertiary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(palette.surfaceElevated)
                                                .clickable(enabled = !isLoading) { onRejectRequest(req.fromUid) }
                                                .padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "거절",
                                                color = palette.textSecondary,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(palette.accent)
                                                .clickable(enabled = !isLoading) { onAcceptRequest(req.fromUid) }
                                                .padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "수락",
                                                color = palette.onAccent,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }

                                if (idx < incomingRequests.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = palette.divider,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 쌍방 수락된 친구 목록
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.surface),
                ) {
                    if (sortedEntries.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "아직 추가된 친구가 없습니다",
                                color = palette.textPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "우측 하단 + 버튼으로 아이디 또는 QR 코드로 친구 요청을 보내 보세요.",
                                color = palette.textTertiary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 19.sp,
                            )
                        }
                    } else {
                        sortedEntries.forEachIndexed { idx, entry ->
                            val primaryName = entry.nickname.trim().ifBlank { entry.username.trim() }
                            val subtitleUsername = entry.username.trim()
                                .takeIf { it.isNotBlank() && !it.equals(primaryName, ignoreCase = true) }
                                .orEmpty()

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedFriend = entry }
                                    .padding(horizontal = 18.dp, vertical = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                AvatarWithLiveDot(
                                    photoBase64 = entry.photoBase64,
                                    fallbackName = entry.nickname.ifBlank { entry.username },
                                    size = 42.dp,
                                    isFocusingNow = entry.isFocusingNow,
                                    dotBorderColor = palette.surface,
                                    characterId = entry.characterId,
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = if (entry.isMe) "$primaryName (나)" else primaryName,
                                        color = palette.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (subtitleUsername.isNotBlank()) {
                                        Text(
                                            text = subtitleUsername,
                                            style = TabularTextStyle,
                                            color = palette.textTertiary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                LiveStatusBadge(
                                    entry = entry,
                                    maxWidth = 148.dp,
                                )

                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            if (idx < sortedEntries.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = palette.divider,
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 통일된 58dp 원형 + FAB (Alignment.BottomEnd)
        Surface(
            onClick = { showAddDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 16.dp)
                .size(58.dp),
            shape = CircleShape,
            color = palette.accent,
            contentColor = palette.onAccent,
            shadowElevation = 6.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "친구 추가",
                    tint = palette.onAccent,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }

    // 친구 상세 다이얼로그
    var alarmTarget by remember { mutableStateOf<FriendLeaderboardEntry?>(null) }
    alarmTarget?.let { target ->
        SendAlarmDialog(
            friend = target,
            sent = sentAlarms,
            onSend = { content, fireAt, done -> onSendAlarm(target.uid, content, fireAt, done) },
            onDismiss = { alarmTarget = null },
        )
    }
    selectedFriend?.let { friend ->
        FriendDetailDialog(
            entry = friend,
            onSendAlarm = { alarmTarget = friend; selectedFriend = null; onOpenAlarmSend() },
            onDismiss = { selectedFriend = null },
            onRequestRemove = {
                selectedFriend = null
                pendingRemoveFriend = friend
            },
        )
    }

    // 친구 추가 다이얼로그 (아이디 입력 | QR 코드)
    if (showAddDialog) {
        AddFriendDialog(
            myUsername = myFriendCode,
            onDismiss = { showAddDialog = false },
            onSendFriendRequest = { input ->
                onSendFriendRequest(input)
                showAddDialog = false
            },
        )
    }

    // 친구 삭제 확인 다이얼로그 (쌍방 삭제)
    pendingRemoveFriend?.let { friend ->
        val friendDisplayName = friend.nickname.trim().ifBlank { friend.username.trim() }
        AlertDialog(
            onDismissRequest = { pendingRemoveFriend = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "${friendDisplayName}님 삭제",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Text(
                    text = "친구 목록에서 삭제할까요? 상대방 목록에서도 함께 삭제됩니다.",
                    color = palette.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveFriend = null }) {
                    Text("취소", color = palette.textSecondary, fontWeight = FontWeight.Medium)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveFriend(friend.uid)
                        pendingRemoveFriend = null
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.danger,
                        contentColor = Color.White,
                    ),
                ) {
                    Text("삭제", fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun LiveStatusBadge(
    entry: FriendLeaderboardEntry,
    maxWidth: Dp = 156.dp,
) {
    val palette = LocalDeepOffPalette.current
    val skyBlue = if (palette.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)

    val label: String
    val textColor: Color
    val bgColor: Color
    val dotColor: Color?

    when {
        entry.isFocusingNow -> {
            label = "집중 중"
            textColor = palette.accent
            bgColor = palette.accentSoft
            dotColor = palette.accent
        }
        entry.activityStatus != ActivityStatus.IDLE -> {
            // Only the privacy-safe category is shared; friends never see app names.
            label = ActivityStatus.toKoreanLabel(entry.activityStatus)
            textColor = skyBlue
            bgColor = skyBlue.copy(alpha = 0.15f)
            dotColor = skyBlue
        }
        else -> {
            label = "대기 중"
            textColor = palette.textTertiary
            bgColor = palette.surfaceElevated
            dotColor = null
        }
    }

    Row(
        modifier = Modifier
            .widthIn(max = maxWidth)
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
        Text(
            text = label,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = if (dotColor != null) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AddFriendDialog(
    myUsername: String,
    onDismiss: () -> Unit,
    onSendFriendRequest: (input: String) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    val context = LocalContext.current
    val cleanMyUsername = myUsername.trim()

    var selectedTab by remember { mutableIntStateOf(0) }
    var friendInput by remember { mutableStateOf("") }

    val qrBitmap = remember(cleanMyUsername) {
        if (cleanMyUsername.isBlank()) null else generateQrBitmap("deepoff://friend?id=$cleanMyUsername", 512)
    }

    val qrScanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents?.trim().orEmpty()
        if (raw.isNotBlank()) {
            val extracted = extractFriendIdFromQr(raw)
            if (extracted.isNotBlank()) {
                onSendFriendRequest(extracted)
            } else {
                Toast.makeText(context, "유효하지 않은 QR 코드입니다", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.surface)
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "친구 추가",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "닫기",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                SlidingLiquidSegmentedControl(
                    items = listOf("아이디 입력", "QR 코드"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                )

                if (selectedTab == 0) {
                    // Tab 1: 아이디 입력
                    MyUsernameCopyCard(
                        myUsername = cleanMyUsername,
                        onCopy = { copyFriendId(context, cleanMyUsername) },
                    )

                    OutlinedTextField(
                        value = friendInput,
                        onValueChange = { friendInput = it.take(32) },
                        placeholder = { Text("친구 아이디 입력", color = palette.textTertiary) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedContainerColor = palette.surfaceElevated,
                            unfocusedContainerColor = palette.surfaceElevated,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = palette.accent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        text = "상대방이 요청을 수락하면 서로의 목록에 표시됩니다.",
                        color = palette.textTertiary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = "취소",
                                color = palette.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Button(
                            onClick = { onSendFriendRequest(friendInput.trim()) },
                            enabled = friendInput.trim().length >= 3,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                                disabledContainerColor = palette.surfaceElevated,
                                disabledContentColor = palette.textTertiary,
                            ),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(46.dp),
                        ) {
                            Text(
                                text = "친구 요청 보내기",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                } else {
                    // Tab 2: QR 코드 표시 + QR 스캔
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(216.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White)
                                .padding(14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "내 친구 QR 코드",
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = "QR 코드 준비 중",
                                    color = Color(0xFF5D6472),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        MyUsernameCopyCard(
                            myUsername = cleanMyUsername,
                            onCopy = { copyFriendId(context, cleanMyUsername) },
                        )

                        Button(
                            onClick = {
                                val options = ScanOptions().apply {
                                    setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                    setPrompt("친구의 DeepOff QR 코드를 스캔하세요")
                                    setBeepEnabled(false)
                                    setOrientationLocked(false)
                                }
                                qrScanLauncher.launch(options)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "QR 스캔해서 추가",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyUsernameCopyCard(
    myUsername: String,
    onCopy: () -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceElevated)
            .clickable(enabled = myUsername.isNotBlank()) { onCopy() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "내 아이디: ${myUsername.ifBlank { "준비 중" }}",
            style = TabularTextStyle,
            color = palette.textPrimary,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "복사",
                tint = palette.accent,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun FriendDetailDialog(
    entry: FriendLeaderboardEntry,
    onSendAlarm: () -> Unit,
    onDismiss: () -> Unit,
    onRequestRemove: () -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = palette.canvas,
                border = BorderStroke(0.5.dp, palette.divider),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Header: ProfileAvatar + Name + optional clean username + Live Status Pill + Close X
                    val primaryName = entry.nickname.trim().ifBlank { entry.username.trim() }
                    val subtitleUsername = entry.username.trim()
                        .takeIf { it.isNotBlank() && !it.equals(primaryName, ignoreCase = true) }
                        .orEmpty()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AvatarWithLiveDot(
                            photoBase64 = entry.photoBase64,
                            fallbackName = entry.nickname.ifBlank { entry.username },
                            size = 48.dp,
                            isFocusingNow = entry.isFocusingNow,
                            dotBorderColor = palette.canvas,
                            characterId = entry.characterId,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (entry.isMe) "$primaryName (나)" else primaryName,
                                color = palette.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitleUsername.isNotBlank()) {
                                Text(
                                    text = subtitleUsername,
                                    style = TabularTextStyle,
                                    color = palette.textTertiary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            LiveStatusBadge(
                                entry = entry,
                                maxWidth = 220.dp,
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "닫기",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    // 오늘 폰 사용 + 오늘 집중 (내 통계와 동일한 듀얼 카드)
                    TodaySummaryDualCard(
                        todayUsageMinutes = entry.todayUsageMinutes,
                        todayFocusMinutes = entry.todayFocusMinutes,
                    )

                    // 최근 7일 미니 차트
                    Recent7DaysMiniChart(
                        dailyUsageMinutes = entry.dailyUsageMinutes,
                        dailyFocusMinutes = entry.dailyFocusMinutes,
                    )

                    // 친구에게 알람 보내기 (친구만 가능; 규칙이 한 번 더 막아요)
                    if (!entry.isMe) {
                        Button(
                            onClick = onSendAlarm,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                        ) {
                            Text(text = "알람 보내기", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Footer: 친구 삭제 버튼
                    if (!entry.isMe) {
                        Button(
                            onClick = onRequestRemove,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.dangerSoft,
                                contentColor = palette.danger,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                        ) {
                            Text(
                                text = "친구 삭제",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AvatarWithLiveDot(
    photoBase64: String,
    fallbackName: String,
    size: Dp,
    isFocusingNow: Boolean,
    dotBorderColor: Color,
    characterId: String? = null,
) {
    val palette = LocalDeepOffPalette.current
    val dotSize = if (size >= 44.dp) 13.dp else 11.dp

    Box(modifier = Modifier.size(size)) {
        ProfileAvatar(
            photoBase64 = photoBase64,
            fallbackName = fallbackName,
            size = size,
            characterId = characterId,
        )
        if (isFocusingNow) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(palette.live)
                    .border(2.dp, dotBorderColor, CircleShape),
            )
        }
    }
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? {
    return runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }.getOrNull()
}

private fun extractFriendIdFromQr(raw: String): String {
    val trimmed = raw.trim()
    val candidate = if (trimmed.startsWith("deepoff://", ignoreCase = true)) {
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
        uri?.getQueryParameter("id")?.trim()?.takeIf { it.isNotBlank() }
            ?: uri?.getQueryParameter("uid")?.trim()?.takeIf { it.isNotBlank() }
            ?: uri?.getQueryParameter("code")?.trim()?.takeIf { it.isNotBlank() }
            ?: ""
    } else {
        trimmed
    }
    return candidate
        .replace(Regex("[/?#\\s]"), "")
        .take(40)
}

private fun copyFriendId(context: Context, myUsername: String) {
    if (myUsername.isBlank()) return
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("DeepOff ID", myUsername))
    Toast.makeText(context, "내 아이디가 복사되었습니다", Toast.LENGTH_SHORT).show()
}
