package pony.tothemoon.focusguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pony.tothemoon.focusguard.ui.components.PrimaryButton
import pony.tothemoon.focusguard.ui.screens.model.AlwaysOpen
import pony.tothemoon.focusguard.ui.screens.model.AppBlockScreenModel
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.GlassBackdrop

/**
 * Shown when app lock sends a blocked app back to DeepOff: the app's icon and name (never its package),
 * when the lock ends, the always-open 긴급전화 · 전화 · 알람 row, and 확인. Same glass as the lock screen.
 */
@Composable
fun AppBlockedScreen(model: AppBlockScreenModel, onAlwaysOpen: (AlwaysOpen) -> Unit, onDismiss: () -> Unit) {
    val c = DeepOff.colors
    GlassBackdrop(Modifier.fillMaxSize().semantics { paneTitle = model.title }) {
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                    .padding(horizontal = ScreenSide, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                InfoChip(model.chip)
                Spacer(Modifier.height(18.dp))
                HeroGlass(padding = PaddingValues(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 26.dp)) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppIcon(model.iconPackage, model.appLabel, size = 72.dp)
                        Text(model.title, style = DeepOff.type.h2, color = c.text, textAlign = TextAlign.Center)
                        Text(model.line, style = DeepOff.type.body, color = c.text2, textAlign = TextAlign.Center)
                        Caption("잠겨 있어도 긴급전화·전화·알람은 그대로 쓸 수 있어요", center = true, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
                AlwaysOpenRow(model.alwaysOpen, onAlwaysOpen)
                Spacer(Modifier.height(14.dp))
                PrimaryButton(model.action, onDismiss, Modifier.fillMaxWidth())
            }
        }
    }
}
