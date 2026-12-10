package pony.tothemoon.focusguard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pony.tothemoon.core.model.AppInfo
import pony.tothemoon.core.model.ShortFormPlatform
import pony.tothemoon.focusguard.ui.components.ListDivider
import pony.tothemoon.focusguard.ui.components.ListGroup
import pony.tothemoon.focusguard.ui.components.ListRow
import pony.tothemoon.focusguard.ui.components.PrimaryButton
import pony.tothemoon.focusguard.ui.components.RoundGlassButton
import pony.tothemoon.focusguard.ui.components.RowTrailing
import pony.tothemoon.focusguard.ui.components.SegmentedControl
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

private fun shortFormSub(p: ShortFormPlatform) = when (p) {
    ShortFormPlatform.YOUTUBE -> "쇼츠 탭만 막고 일반 영상은 그대로예요"
    ShortFormPlatform.INSTAGRAM -> "피드와 DM은 그대로예요"
    ShortFormPlatform.TIKTOK -> "앱 전체를 막아요"
    ShortFormPlatform.NAVER_CLIP -> "클립 화면만 막아요"
    ShortFormPlatform.FACEBOOK -> "릴스 화면만 막아요"
}

/** The package whose icon stands for a platform: the installed one if any. */
private fun iconPackage(p: ShortFormPlatform, installed: Set<String>): String =
    p.packages.firstOrNull { it in installed } ?: p.packages.first()

/** 차단 (blocks.html): 숏폼 switches with real icons and the in-app browser card; 열어 둘 앱 with icons. */
@Composable
fun BlocksScreen(
    blockedShortForms: Set<ShortFormPlatform>,
    inAppBrowserBlock: Boolean,
    allowedApps: Set<String>,
    installedApps: List<AppInfo>,
    initialTab: Int,
    onShortForm: (ShortFormPlatform, Boolean) -> Unit,
    onInAppBrowser: (Boolean) -> Unit,
    onToggleAllowed: (String) -> Unit,
    onMore: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var picking by remember { mutableStateOf(false) }
    val installed = remember(installedApps) { installedApps.map { it.packageName }.toSet() }
    val labelOf = remember(installedApps) { installedApps.associate { it.packageName to it.name } }
    ScreenColumn {
        ScreenTitle("차단") { RoundGlassButton(Icons.Rounded.Tune, "더 많은 차단 설정", onMore) }
        SegmentedControl(listOf("숏폼", "열어 둘 앱"), tab, { tab = it })
        Spacer(Modifier.height(18.dp))
        if (tab == 0) {
            ListGroup {
                ShortFormPlatform.entries.forEachIndexed { i, p ->
                    if (i > 0) ListDivider()
                    ListRow(
                        title = p.displayName,
                        sub = shortFormSub(p),
                        icon = { AppIcon(iconPackage(p, installed), p.displayName, size = 40.dp) },
                        trailing = RowTrailing.Switch(p in blockedShortForms) { onShortForm(p, it) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            ListGroup {
                ListRow(
                    title = "앱 안 브라우저에서도 막기",
                    sub = "카카오톡·인스타에서 연 링크까지",
                    icon = { IconTile(Icons.Rounded.Language) },
                    trailing = RowTrailing.Switch(inAppBrowserBlock, onInAppBrowser),
                )
            }
            Caption("앱이 업데이트되면 숏폼 화면을 알아보는 데 시간이 걸릴 수 있어요.", center = true, modifier = Modifier.padding(top = 14.dp))
        } else {
            Text(
                "잠겨 있어도 이 앱들은 열 수 있어요. 긴급전화·전화·알람은 항상 열려 있어요.",
                style = DeepOff.type.body, color = DeepOff.colors.text2, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(10.dp))
            ListGroup {
                val apps = allowedApps.sortedBy { labelOf[it] ?: it }
                if (apps.isEmpty()) {
                    ListRow(title = "아직 고른 앱이 없어요", sub = "지도, 메신저처럼 꼭 필요한 앱만 골라요")
                }
                apps.forEachIndexed { i, pkg ->
                    if (i > 0) ListDivider()
                    ListRow(
                        title = labelOf[pkg] ?: pkg.substringAfterLast('.'),
                        icon = { AppIcon(pkg, labelOf[pkg] ?: pkg, size = 40.dp) },
                        trailing = RowTrailing.Switch(true) { onToggleAllowed(pkg) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton("앱 고르기", { picking = true }, Modifier.fillMaxWidth())
        }
    }
    if (picking) {
        AppPickerSheet(
            title = "열어 둘 앱",
            apps = installedApps,
            selected = allowedApps,
            onToggle = onToggleAllowed,
            onDismiss = { picking = false },
        )
    }
}

/** A search + one-tap check list of installed apps, in the redesign's sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerSheet(
    title: String,
    apps: List<AppInfo>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = DeepOff.colors
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    // Keep the order steady while toggling: selected first as the sheet opened.
    val firstSelected = remember { selected }
    val shown = remember(apps, query) {
        val base = if (query.isBlank()) apps else apps.filter { it.name.contains(query, ignoreCase = true) }
        base.sortedWith(compareByDescending<AppInfo> { it.packageName in firstSelected }.thenBy { it.name })
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Color.Transparent,
        contentColor = c.text,
        tonalElevation = 0.dp,
        shape = DeepOffShapes.Sheet,
        dragHandle = null,
    ) {
        Column(
            Modifier.padding(horizontal = 8.dp).navigationBarsPadding().padding(bottom = 8.dp)
                .glass(glassStyle(solid = true), DeepOffShapes.Sheet).padding(16.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp, 5.dp).clip(DeepOffShapes.Pill).background(c.text3))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = DeepOff.type.h2, color = c.text, modifier = Modifier.weight(1f))
                Text("${selected.size}개", style = DeepOff.type.value, color = c.text2)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp).height(48.dp).clip(DeepOffShapes.Pill).background(c.tile2).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = c.text3, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("앱 이름으로 찾기", style = DeepOff.type.body, color = c.text3)
                    BasicTextField(query, { query = it }, singleLine = true, textStyle = DeepOff.type.body.copy(color = c.text), cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth())
                }
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp).padding(top = 10.dp)) {
                items(shown, key = { it.packageName }) { app ->
                    val on = app.packageName in selected
                    Row(
                        Modifier.fillMaxWidth().height(60.dp).clip(DeepOffShapes.PickerCard)
                            .semantics { role = Role.Checkbox; this.selected = on }
                            .clickable { onToggle(app.packageName) }.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app.packageName, app.name, size = 40.dp)
                        Text(app.name, style = DeepOff.type.rowTitle, color = c.text, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).background(if (on) c.accent else c.tile2),
                            contentAlignment = Alignment.Center,
                        ) { if (on) Icon(Icons.Rounded.Check, null, tint = c.onAccent, modifier = Modifier.size(16.dp)) else Icon(Icons.Rounded.Add, null, tint = c.text3, modifier = Modifier.size(16.dp)) }
                    }
                }
            }
            PrimaryButton("다 골랐어요", onDismiss, Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}
