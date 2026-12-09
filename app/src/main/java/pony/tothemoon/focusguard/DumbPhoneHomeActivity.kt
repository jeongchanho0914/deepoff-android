package pony.tothemoon.focusguard

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * 바보폰(Dumb Phone) 기본 홈 런처 전용 독립 Activity.
 * 평소에는 컴포넌트가 비활성(enabled=false) 상태여서 삼성 One UI 최근 사용한 앱(Recents) 목록에
 * DeepOff가 정상적으로 표시되며, 사용자가 '기본 홈 런처' 설정을 누를 때만 활성화된다.
 */
class DumbPhoneHomeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launch = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(launch)
        finish()
    }

    companion object {
        fun setHomeLauncherComponentEnabled(context: Context, enabled: Boolean) {
            val comp = ComponentName(context, DumbPhoneHomeActivity::class.java)
            val newState = if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            runCatching {
                context.packageManager.setComponentEnabledSetting(
                    comp,
                    newState,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
