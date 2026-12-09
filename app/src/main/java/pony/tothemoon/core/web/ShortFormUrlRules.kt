package pony.tothemoon.core.web

import pony.tothemoon.core.model.ShortFormPlatform

/** A short-form URL rule: [rule] is a host or `host/path` understood by [UrlNormalizer]. */
data class ShortFormUrlRule(
    val platform: ShortFormPlatform,
    val rule: String,
    val label: String,
)

/** Which URLs are short-form content, per platform. Pure so it is JVM-testable. */
object ShortFormUrlRules {
    val ALL: List<ShortFormUrlRule> = listOf(
        ShortFormUrlRule(ShortFormPlatform.YOUTUBE, "youtube.com/shorts", "유튜브 쇼츠"),
        ShortFormUrlRule(ShortFormPlatform.INSTAGRAM, "instagram.com/reels", "인스타 릴스"),
        ShortFormUrlRule(ShortFormPlatform.INSTAGRAM, "instagram.com/reel", "인스타 릴스"),
        ShortFormUrlRule(ShortFormPlatform.TIKTOK, "tiktok.com", "틱톡"),
        ShortFormUrlRule(ShortFormPlatform.NAVER_CLIP, "clip.naver.com", "네이버 클립"),
        ShortFormUrlRule(ShortFormPlatform.FACEBOOK, "facebook.com/reel", "페이스북 릴스"),
        ShortFormUrlRule(ShortFormPlatform.FACEBOOK, "facebook.com/reels", "페이스북 릴스"),
        ShortFormUrlRule(ShortFormPlatform.FACEBOOK, "fb.watch", "페이스북 릴스"),
    )

    private val PARSED: List<Pair<ShortFormUrlRule, NormalizedUrl>> =
        ALL.map { it to checkNotNull(UrlNormalizer.parseRule(it.rule)) { "bad rule ${it.rule}" } }

    fun rulesFor(platforms: Set<ShortFormPlatform>): List<ShortFormUrlRule> =
        ALL.filter { it.platform in platforms }

    /** First enabled short-form rule that [rawUrl] falls under, or null. */
    fun find(rawUrl: String, platforms: Set<ShortFormPlatform>): ShortFormUrlRule? {
        if (platforms.isEmpty()) return null
        val url = UrlNormalizer.normalize(rawUrl) ?: return null
        return PARSED.firstOrNull { (r, parsed) -> r.platform in platforms && UrlNormalizer.matches(url, parsed) }?.first
    }
}
