package pony.tothemoon.focusguard.ui.screens.model

import java.time.ZoneId

/** What the app-lock block screen shows: the app's own name and icon, never its package name. */
data class AppBlockScreenModel(
    /** Package whose launcher icon is drawn; the screen never prints it. */
    val iconPackage: String,
    val appLabel: String,
    val chip: String,
    val title: String,
    val line: String,
    val action: String,
    val alwaysOpen: List<AlwaysOpen>,
)

object AppBlockScreen {
    private const val UNKNOWN_APP = "이 앱"

    /** [label] is what the launcher calls the app; blank or the package itself counts as unknown. */
    fun model(packageName: String, label: String?, endLine: String?): AppBlockScreenModel {
        val name = label?.trim()?.takeIf { it.isNotEmpty() && it != packageName } ?: UNKNOWN_APP
        return AppBlockScreenModel(
            iconPackage = packageName,
            appLabel = name,
            chip = "앱 잠금 중",
            title = "$name${KoreanText.topicParticle(name)} 지금 잠겨 있어요",
            line = endLine ?: "집중 잠금이 끝나면 다시 열 수 있어요",
            action = "확인",
            alwaysOpen = AlwaysOpen.entries.toList(),
        )
    }

    /**
     * Only a fresh launch from app lock shows the block screen: an activity recreated from saved state
     * (rotation, theme, process death) or reopened from recents still carries the old extra.
     */
    fun showFromLaunch(restored: Boolean, launchedFromHistory: Boolean): Boolean = !restored && !launchedFromHistory

    /** "오후 4:41에 잠금이 끝나요" ("내일" past midnight), or null when the lock has already ended. */
    fun endLine(nowMs: Long, endMs: Long, zone: ZoneId): String? =
        if (endMs <= nowMs) null else "${KoreanText.endAtMs(nowMs, endMs, zone)}에 잠금이 끝나요"
}
