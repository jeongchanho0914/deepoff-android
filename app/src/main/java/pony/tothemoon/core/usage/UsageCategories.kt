package pony.tothemoon.core.usage

import android.content.pm.ApplicationInfo

enum class UsageCategory { VIDEO, SNS, MESSENGER, OTHER }

/**
 * App kind for the usage cards. Android's own category wins unless a package is in [OVERRIDES]:
 * Android files messengers under "social", and several Korean apps are not categorised at all.
 */
object UsageCategories {
    private val OVERRIDES: Map<String, UsageCategory> = mapOf(
        // messengers
        "com.kakao.talk" to UsageCategory.MESSENGER,
        "jp.naver.line.android" to UsageCategory.MESSENGER,
        "org.telegram.messenger" to UsageCategory.MESSENGER,
        "com.whatsapp" to UsageCategory.MESSENGER,
        "com.facebook.orca" to UsageCategory.MESSENGER,
        "com.discord" to UsageCategory.MESSENGER,
        "com.samsung.android.messaging" to UsageCategory.MESSENGER,
        "com.google.android.apps.messaging" to UsageCategory.MESSENGER,
        "com.nhn.android.navertalk" to UsageCategory.MESSENGER,
        // video
        "com.google.android.youtube" to UsageCategory.VIDEO,
        "com.zhiliaoapp.musically" to UsageCategory.VIDEO,
        "com.ss.android.ugc.trill" to UsageCategory.VIDEO,
        "com.netflix.mediaclient" to UsageCategory.VIDEO,
        "net.cj.cjhv.gs.tving" to UsageCategory.VIDEO,
        "kr.co.captv.pooq" to UsageCategory.VIDEO,
        "tv.twitch.android.app" to UsageCategory.VIDEO,
        "com.nhn.android.naverplayer" to UsageCategory.VIDEO,
        "com.naver.vod" to UsageCategory.VIDEO,
        // social networks and communities
        "com.instagram.android" to UsageCategory.SNS,
        "com.facebook.katana" to UsageCategory.SNS,
        "com.twitter.android" to UsageCategory.SNS,
        "com.kakao.story" to UsageCategory.SNS,
        "com.nhn.android.band" to UsageCategory.SNS,
        "com.nhn.android.navercafe" to UsageCategory.SNS,
        "com.reddit.frontpage" to UsageCategory.SNS,
        "com.threads.android" to UsageCategory.SNS,
        "com.instagram.barcelona" to UsageCategory.SNS,
    )

    fun classify(packageName: String, systemCategory: Int?): UsageCategory {
        OVERRIDES[packageName]?.let { return it }
        return when (systemCategory) {
            ApplicationInfo.CATEGORY_VIDEO -> UsageCategory.VIDEO
            ApplicationInfo.CATEGORY_SOCIAL -> UsageCategory.SNS
            else -> UsageCategory.OTHER
        }
    }

    fun sumByCategory(
        perAppMs: Map<String, Long>,
        categoryOf: (String) -> UsageCategory,
    ): Map<UsageCategory, Long> {
        val result = UsageCategory.entries.associateWith { 0L }.toMutableMap()
        for ((pkg, ms) in perAppMs) {
            val category = categoryOf(pkg)
            result[category] = (result[category] ?: 0L) + ms
        }
        return result
    }
}
