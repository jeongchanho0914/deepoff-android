package pony.tothemoon.core.web

import pony.tothemoon.core.model.ShortFormPlatform

/**
 * Decides from a [ScreenSnapshot] whether the foreground screen is a full-screen short-form player.
 *
 * No single view id decides: a screen is blocked when the weighted signals reach [THRESHOLD]
 * (a known player id alone, or a full-screen keyword container plus a second signal), so a renamed
 * id or an extra widget in a new app version does not flip the result.
 */
object ShortFormScreenDetector {
    const val THRESHOLD = 3
    private const val STRONG_ID_WEIGHT = 3
    private const val FULLSCREEN_CONTAINER_WEIGHT = 2
    private const val MANY_KEYWORD_IDS_WEIGHT = 1
    private const val SELECTED_TAB_WEIGHT = 1
    private const val MANY_KEYWORD_IDS = 3
    private const val FULLSCREEN_HEIGHT_RATIO = 0.6f
    private const val FULLSCREEN_WIDTH_RATIO = 0.8f

    class Signature(
        /** View id names (without package) that only exist in the short-form player. */
        val strongIds: Set<String>,
        /** Lowercase substrings of view id names used by the short-form UI. */
        val idKeywords: Set<String>,
        /** Lowercase labels of the bottom/top tab that opens the short-form feed. */
        val tabLabels: Set<String>,
    )

    private val SIGNATURES: Map<ShortFormPlatform, Signature> = mapOf(
        ShortFormPlatform.YOUTUBE to Signature(
            strongIds = setOf("reel_recycler", "reel_watch_fragment_root"),
            idKeywords = setOf("reel", "shorts"),
            tabLabels = setOf("shorts", "쇼츠"),
        ),
        ShortFormPlatform.INSTAGRAM to Signature(
            strongIds = setOf("clips_viewer_view_pager"),
            idKeywords = setOf("clips", "reel"),
            tabLabels = setOf("reels", "릴스"),
        ),
        ShortFormPlatform.NAVER_CLIP to Signature(
            strongIds = emptySet(),
            idKeywords = setOf("clip", "shortform", "shorts"),
            tabLabels = setOf("클립", "숏폼"),
        ),
        ShortFormPlatform.FACEBOOK to Signature(
            strongIds = emptySet(),
            idKeywords = setOf("reel"),
            tabLabels = setOf("reels", "릴스"),
        ),
    )

    fun platformForPackage(packageName: String, enabled: Set<ShortFormPlatform>): ShortFormPlatform? =
        enabled.firstOrNull { packageName in it.packages }

    /** Weighted evidence that [snapshot] shows [platform]'s short-form player. */
    fun score(platform: ShortFormPlatform, snapshot: ScreenSnapshot): Int {
        val sig = SIGNATURES[platform] ?: return 0
        if (snapshot.packageName !in platform.packages) return 0
        val visible = snapshot.visibleNodes
        var score = 0

        if (visible.any { it.idName in sig.strongIds }) score += STRONG_ID_WEIGHT

        val keywordNodes = visible.filter { n -> n.idName.isNotEmpty() && sig.idKeywords.any { it in n.idName } }
        val fullscreen = keywordNodes.any {
            it.height >= snapshot.screenHeight * FULLSCREEN_HEIGHT_RATIO &&
                it.width >= snapshot.screenWidth * FULLSCREEN_WIDTH_RATIO
        }
        if (fullscreen) score += FULLSCREEN_CONTAINER_WEIGHT
        if (keywordNodes.map { it.idName }.toSet().size >= MANY_KEYWORD_IDS) score += MANY_KEYWORD_IDS_WEIGHT

        val tabSelected = visible.any { n ->
            n.selected && isTabPosition(n, snapshot) && labelOf(n).let { label ->
                label.isNotEmpty() && sig.tabLabels.any { label == it || label.startsWith("$it,") || label.startsWith("$it ") || label.startsWith("$it·") }
            }
        }
        if (tabSelected) score += SELECTED_TAB_WEIGHT
        return score
    }

    fun isShortFormScreen(platform: ShortFormPlatform, snapshot: ScreenSnapshot): Boolean {
        if (snapshot.packageName !in platform.packages) return false
        if (platform == ShortFormPlatform.TIKTOK) return true // the whole app is blocked
        return score(platform, snapshot) >= THRESHOLD
    }

    private fun labelOf(n: NodeSnapshot): String =
        (n.text?.takeIf { it.isNotBlank() } ?: n.contentDescription.orEmpty()).trim().lowercase()

    private fun isTabPosition(n: NodeSnapshot, s: ScreenSnapshot): Boolean =
        n.top >= s.screenHeight * 0.7f || n.bottom <= s.screenHeight * 0.2f
}
