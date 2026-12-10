package pony.tothemoon.focusguard.debug

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.focusguard.ui.components.CardStack
import pony.tothemoon.focusguard.ui.components.DeepOffChip
import pony.tothemoon.focusguard.ui.components.DeepOffSwitch
import pony.tothemoon.focusguard.ui.components.DurationWheel
import pony.tothemoon.focusguard.ui.components.DurationWheelState
import pony.tothemoon.focusguard.ui.components.FloatingTabBar
import pony.tothemoon.focusguard.ui.components.GlassButton
import pony.tothemoon.focusguard.ui.components.WheelSheet
import pony.tothemoon.focusguard.ui.components.formatDuration
import pony.tothemoon.focusguard.ui.components.ListDivider
import pony.tothemoon.focusguard.ui.components.ListGroup
import pony.tothemoon.focusguard.ui.components.ListRow
import pony.tothemoon.focusguard.ui.components.PrimaryButton
import pony.tothemoon.focusguard.ui.components.RowIconTile
import pony.tothemoon.focusguard.ui.components.RowTrailing
import pony.tothemoon.focusguard.ui.components.SegmentedControl
import pony.tothemoon.focusguard.ui.components.TabBarDefaults
import pony.tothemoon.focusguard.ui.components.TimeChip
import pony.tothemoon.focusguard.ui.components.ToastItem
import pony.tothemoon.focusguard.ui.components.ToastStack
import pony.tothemoon.focusguard.ui.components.character.Character
import pony.tothemoon.focusguard.ui.components.character.CharacterCatalog
import pony.tothemoon.focusguard.ui.components.character.MoodStages
import pony.tothemoon.focusguard.ui.components.character.angerShake
import pony.tothemoon.focusguard.ui.components.rememberCardStackState
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.DeepOffTheme
import pony.tothemoon.focusguard.ui.theme.GlassBackdrop
import pony.tothemoon.focusguard.ui.theme.GlassSurface
import pony.tothemoon.focusguard.ui.theme.HomeCardShape
import pony.tothemoon.focusguard.ui.theme.PaletteId
import pony.tothemoon.focusguard.ui.theme.ThemeMode
import pony.tothemoon.focusguard.ui.theme.ThemeSettings
import javax.inject.Inject

/**
 * Debug-only design-system gallery (not in release builds). The mission checker opens it on the
 * emulator to screenshot the theme switching and every shared component:
 *
 * ```
 * adb shell am start -n pony.tothemoon.focusguard/pony.tothemoon.focusguard.debug.DesignGalleryActivity \
 *   --es palette purple --es mode light --es section characters
 * ```
 * Extras (all optional): `palette` vermillion|purple|blue, `mode` system|dark|light, `card` 1|2|3,
 * `reduce` true|false (reduce transparency) — written to the real theme settings in DataStore, so
 * the gallery shows what the stored settings produce; `section` all|theme|characters|stages|cards|
 * toasts|wheel|list|controls; `stage` 0–4 for the large character; `sheet` true opens the wheel sheet.
 */
@AndroidEntryPoint
class DesignGalleryActivity : ComponentActivity() {
    @Inject
    lateinit var appSettingPreference: AppSettingPreference

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val extras = intent.extras
        if (extras != null && savedInstanceState == null) {
            lifecycleScope.launch {
                val current = appSettingPreference.themeSettingsFlow.first()
                appSettingPreference.setThemeSettings(
                    current.copy(
                        palette = PaletteId.fromKey(extras.getString("palette")) ?: current.palette,
                        mode = ThemeMode.fromKey(extras.getString("mode")) ?: current.mode,
                        homeCardShape = HomeCardShape.fromNumber(extras.getString("card")?.toIntOrNull()) ?: current.homeCardShape,
                        reduceTransparency = extras.getString("reduce")?.toBooleanStrictOrNull() ?: current.reduceTransparency,
                    ),
                )
            }
        }
        val section = extras?.getString("section") ?: "all"
        val bigStage = extras?.getString("stage")?.toIntOrNull()?.coerceIn(0, 4) ?: 4
        val openSheet = extras?.getString("sheet") == "true"
        setContent {
            val settings by appSettingPreference.themeSettingsFlow.collectAsState(initial = ThemeSettings())
            DeepOffTheme(settings = settings) {
                Gallery(
                    settings = settings,
                    onSettings = { s -> lifecycleScope.launch { appSettingPreference.setThemeSettings(s) } },
                    section = section,
                    bigStage = bigStage,
                    openSheet = openSheet,
                )
            }
        }
    }
}

@Composable
private fun Gallery(
    settings: ThemeSettings,
    onSettings: (ThemeSettings) -> Unit,
    section: String,
    bigStage: Int,
    openSheet: Boolean,
) {
    val c = DeepOff.colors
    val t = DeepOff.type
    var tab by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf(openSheet) }
    fun show(name: String) = section == "all" || section == name

    GlassBackdrop(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = TabBarDefaults.ContentBottomPadding),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            item { Text("디자인 갤러리", style = t.h1, color = c.text) }
            if (show("theme")) item {
                ListGroup(title = "화면") {
                    ListRow(
                        "색 테마",
                        icon = { RowIconTile(Icons.Rounded.Palette, filled = true) },
                        value = settings.palette.label,
                        below = {
                            SegmentedControl(PaletteId.entries.map { it.label }, settings.palette.ordinal, { onSettings(settings.copy(palette = PaletteId.entries[it])) })
                        },
                    )
                    ListDivider()
                    ListRow(
                        "화면 모드",
                        icon = { RowIconTile(Icons.Rounded.DarkMode) },
                        value = settings.mode.label,
                        below = {
                            SegmentedControl(ThemeMode.entries.map { it.label }, settings.mode.ordinal, { onSettings(settings.copy(mode = ThemeMode.entries[it])) })
                        },
                    )
                    ListDivider()
                    ListRow(
                        "잠그기 카드 모양",
                        icon = { RowIconTile(Icons.Rounded.Timer) },
                        value = settings.homeCardShape.label,
                        below = {
                            SegmentedControl(HomeCardShape.entries.map { "${it.number} · ${it.label}" }, settings.homeCardShape.ordinal, { onSettings(settings.copy(homeCardShape = HomeCardShape.entries[it])) })
                        },
                    )
                    ListDivider()
                    ListRow(
                        "투명도 줄이기",
                        sub = "유리: ${DeepOff.glassMode} · API ${Build.VERSION.SDK_INT} · 움직임 ${if (DeepOff.motion.reduceMotion) "줄임" else "보통"}",
                        trailing = RowTrailing.Switch(settings.reduceTransparency) { onSettings(settings.copy(reduceTransparency = it)) },
                    )
                }
            }
            if (show("characters")) item {
                Section("캐릭터 10종") {
                    CharacterCatalog.all.chunked(5).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            row.forEach { v ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Character(v.index, size = 62.dp)
                                    Text(v.name, style = t.caption, color = c.text2)
                                }
                            }
                        }
                    }
                }
            }
            if (show("stages")) item {
                Section("감정 단계") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (s in 0..4) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Character(0, size = 62.dp, stage = s)
                                Text(MoodStages.NAMES[s], style = t.caption, color = c.text2)
                            }
                        }
                    }
                    GlassSurface(Modifier.fillMaxWidth(), shape = DeepOffShapes.HeroCard, hero = true) {
                        Row(Modifier.padding(20.dp).angerShake(bigStage), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Character(0, size = 132.dp, stage = bigStage)
                            Column {
                                Text(MoodStages.NAMES[bigStage], style = t.h2, color = c.text)
                                Text("목표를 한참 넘겼어요! 지금 멈춰요.", style = t.rowSub, color = c.text2)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Character(9, size = 96.dp, sleeping = true)
                            Text("잠자기", style = t.caption, color = c.text2)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Character(8, size = 96.dp, praise = true)
                            Text("칭찬", style = t.caption, color = c.text2)
                        }
                    }
                }
            }
            if (show("cards")) item {
                Section("카드 스택") {
                    val cards = listOf("잠그기", "사용", "기록", "까망이")
                    val state = rememberCardStackState(cards)
                    CardStack(cards, state = state, cardHeight = { if (it == "기록") 200.dp else 236.dp }) { name, _ ->
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(name, style = t.label, color = c.text2)
                            Text("1시간", style = t.heroNumberLarge, color = c.text)
                            Text("오후 9:55에 끝나요", style = t.body, color = c.text2)
                            TimeChip("−21분")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cards.forEach { DeepOffChip(it, state.front == it, { state.bringToFront(it) }) }
                    }
                }
            }
            if (show("toasts")) item {
                Section("토스트 스택") {
                    val toasts = remember {
                        mutableStateListOf(
                            ToastItem(3, "유튜브 쇼츠를 막았어요", "오후 9:41 · 오늘 3번째", "▶", action = "괜찮아요"),
                            ToastItem(2, "인스타그램 릴스를 막았어요", "오후 9:12", "◎"),
                            ToastItem(1, "틱톡을 막았어요", "오후 8:55", "♪"),
                        )
                    }
                    ToastStack(toasts, onDismiss = { toasts.remove(it) })
                }
            }
            if (show("wheel")) item {
                Section("시간 휠") {
                    var s by remember { mutableStateOf(DurationWheelState.open(85)) }
                    GlassSurface(Modifier.fillMaxWidth(), shape = DeepOffShapes.Sheet, solid = true) {
                        DurationWheel(
                            s, { f -> s = f(s) }, onCancel = { s = DurationWheelState.open(85) }, onConfirm = {},
                            note = { "${formatDuration(it)} 잠가요" }, title = "직접 정하기", chips = DurationWheelState.LOCK_CHIPS,
                        )
                    }
                    GlassButton("시트로 열기", { sheet = true }, Modifier.fillMaxWidth())
                }
            }
            if (show("list")) item {
                ListGroup(title = "잠금") {
                    var emer by remember { mutableStateOf(true) }
                    ListRow(
                        "긴급 해제 사용",
                        sub = "길게 누르면 기다린 뒤 풀려요",
                        icon = { RowIconTile(Icons.Rounded.Lock, filled = true) },
                        trailing = RowTrailing.Switch(emer) { emer = it },
                        below = if (emer) ({ SegmentedControl(listOf("10분", "30분", "60분", "직접"), 1, {}) }) else null,
                    )
                    ListDivider()
                    ListRow("사용 목표", icon = { RowIconTile(Icons.Rounded.Timer) }, value = "3시간", trailing = RowTrailing.Chevron, onClick = {})
                }
            }
            if (show("controls")) item {
                Section("버튼과 칩") {
                    var chip by remember { mutableIntStateOf(1) }
                    var on by remember { mutableStateOf(true) }
                    PrimaryButton("지금 잠그기", {}, Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("30분", "1시간", "2시간", "직접").forEachIndexed { i, l -> DeepOffChip(l, chip == i, { chip = i }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        DeepOffSwitch(on, { on = it })
                        TimeChip("오전 9:00")
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter)) {
            FloatingTabBar(tab, { tab = it }, onLockNow = {})
        }
        if (sheet) {
            WheelSheet(
                initialMinutes = 30, onDismiss = { sheet = false }, onConfirm = { sheet = false }, note = { "길게 눌러 풀면 ${formatDuration(it)} 기다려요" },
                title = "긴급 해제 대기", minMinutes = 5, maxMinutes = 180, chips = listOf(5, 15, 45, 90),
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = DeepOff.type.groupTitle, color = DeepOff.colors.text)
        content()
    }
}
