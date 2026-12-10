package pony.tothemoon.focusguard.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.ZoneId
import pony.tothemoon.core.friendalarm.AlarmContent
import pony.tothemoon.core.friendalarm.AlarmPreset
import pony.tothemoon.core.friendalarm.FriendAlarm
import pony.tothemoon.core.friendalarm.FriendAlarmConfig
import pony.tothemoon.core.friendalarm.FriendAlarmPolicy
import pony.tothemoon.core.friendalarm.FriendAlarmTiming
import pony.tothemoon.core.friendalarm.ProfileCharacter
import pony.tothemoon.focusguard.social.FriendLeaderboardEntry

/** The older settings screen's character picker (고급 설정). The redesign picks characters on 프로필. */
@Composable
fun CharacterPicker(
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    val selected = ProfileCharacter.fromId(selectedId)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("캐릭터 (친구에게 보여요)", color = palette.textSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ProfileCharacter.ALL.forEach { c ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .background(
                            if (c == selected) palette.accentSoft else androidx.compose.ui.graphics.Color.Transparent,
                            RoundedCornerShape(14.dp),
                        )
                        .clickable { onSelect(c.id) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    CharacterAvatar(c, size = 48.dp)
                    Text(c.koreanName, color = palette.textPrimary, fontSize = 11.sp)
                }
            }
        }
    }
}
