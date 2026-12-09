package pony.tothemoon.core.usage

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageCategoriesTest {
    @Test
    fun koreanAppOverrideBeatsTheSystemCategory() {
        assertEquals(
            UsageCategory.MESSENGER,
            UsageCategories.classify("com.kakao.talk", ApplicationInfo.CATEGORY_SOCIAL),
        )
        assertEquals(UsageCategory.MESSENGER, UsageCategories.classify("com.kakao.talk", null))
    }

    @Test
    fun systemCategoriesMapToVideoAndSocial() {
        assertEquals(UsageCategory.VIDEO, UsageCategories.classify("x.video", ApplicationInfo.CATEGORY_VIDEO))
        assertEquals(UsageCategory.SNS, UsageCategories.classify("x.social", ApplicationInfo.CATEGORY_SOCIAL))
    }

    @Test
    fun unknownAppIsOther() {
        assertEquals(UsageCategory.OTHER, UsageCategories.classify("x.unknown", null))
        assertEquals(UsageCategory.OTHER, UsageCategories.classify("x.game", ApplicationInfo.CATEGORY_GAME))
    }

    @Test
    fun categoryMinutesAreSummedPerCategory() {
        val perApp = mapOf("a" to 10L, "b" to 20L, "c" to 5L, "d" to 7L)
        val cats = mapOf("a" to UsageCategory.VIDEO, "b" to UsageCategory.VIDEO, "c" to UsageCategory.MESSENGER)
        val sums = UsageCategories.sumByCategory(perApp) { cats[it] ?: UsageCategory.OTHER }
        assertEquals(30L, sums[UsageCategory.VIDEO])
        assertEquals(5L, sums[UsageCategory.MESSENGER])
        assertEquals(7L, sums[UsageCategory.OTHER])
        assertEquals(0L, sums[UsageCategory.SNS])
    }
}
