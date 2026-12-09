package pony.tothemoon.core.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import pony.tothemoon.core.datastore.WebsiteBlockStore
import pony.tothemoon.core.model.ShortFormPlatform

class ShortFormUrlRulesTest {
    private val all = ShortFormPlatform.entries.toSet()
    private fun hit(url: String, platforms: Set<ShortFormPlatform> = all) = ShortFormUrlRules.find(url, platforms)?.platform

    @Test
    fun `youtube shorts urls are blocked on every host spelling`() {
        listOf(
            "https://www.youtube.com/shorts/abc123",
            "m.youtube.com/shorts/abc123?feature=share",
            "YOUTUBE.COM/Shorts",
            "https://youtube.com/./shorts/x",
            "https://youtube.com/watch/../shorts/x",
            "https://youtube.com/%73horts/x",
            "https://youtube.com:443/shorts/x#t=1",
            "https://youtube.com./shorts/x",
            "https://user@youtube.com/shorts/x",
        ).forEach { assertEquals("url: $it", ShortFormPlatform.YOUTUBE, hit(it)) }
        // The persisted-rule API the service calls keeps its (rule, label) shape.
        assertEquals(
            "youtube.com/shorts" to "유튜브 쇼츠",
            WebsiteBlockStore.findBlockedShortFormUrl("https://m.youtube.com/./shorts/x", setOf(ShortFormPlatform.YOUTUBE)),
        )
    }

    @Test
    fun `normal youtube urls stay allowed`() {
        listOf(
            "https://www.youtube.com/watch?v=abc&list=shorts",
            "https://youtube.com/",
            "https://youtube.com/shortsx/abc",
            "https://youtube.com/@creator/shorts-fans",
            "https://youtube.com/results?search_query=youtube.com/shorts",
            "https://music.youtube.com/watch?v=1",
            "https://youtu.be/abc",
            "https://notyoutube.com/shorts/x",
            "https://youtube.com.evil.com/shorts/x",
        ).forEach { assertNull("url: $it", hit(it)) }
    }

    @Test
    fun `instagram reels are blocked but feed and direct messages stay allowed`() {
        assertEquals(ShortFormPlatform.INSTAGRAM, hit("https://www.instagram.com/reels/"))
        assertEquals(ShortFormPlatform.INSTAGRAM, hit("instagram.com/reel/Cabc/"))
        assertEquals(ShortFormPlatform.INSTAGRAM, hit("https://instagram.com/./reels//abc?igsh=1"))
        listOf(
            "https://www.instagram.com/",
            "https://www.instagram.com/direct/inbox/",
            "https://www.instagram.com/p/Cabc/",
            "https://www.instagram.com/someuser/reels",
            "https://www.instagram.com/reelsabc",
            "https://www.instagram.com/stories/user/1/",
        ).forEach { assertNull("url: $it", hit(it)) }
    }

    @Test
    fun `tiktok is blocked on the whole domain including subdomains and country domains`() {
        listOf("https://www.tiktok.com/@a/video/1", "vm.tiktok.com/xyz", "https://m.tiktok.com", "https://www.tiktok.com/ko-KR")
            .forEach { assertEquals("url: $it", ShortFormPlatform.TIKTOK, hit(it)) }
        assertNull(hit("https://nottiktok.com"))
        assertNull(hit("https://tiktok.com.evil.co.kr/x"))
    }

    @Test
    fun `naver clip and facebook reels are blocked by url`() {
        assertEquals(ShortFormPlatform.NAVER_CLIP, hit("https://clip.naver.com/"))
        assertEquals(ShortFormPlatform.NAVER_CLIP, hit("https://m.clip.naver.com/abc"))
        assertNull(hit("https://www.naver.com/"))
        assertNull(hit("https://cafe.naver.com/x"))
        assertEquals(ShortFormPlatform.FACEBOOK, hit("https://m.facebook.com/reel/123"))
        assertEquals(ShortFormPlatform.FACEBOOK, hit("https://www.facebook.com/reels/"))
        assertNull(hit("https://www.facebook.com/messages/t/1"))
        assertNull(hit("https://www.facebook.com/"))
    }

    @Test
    fun `platforms that are switched off never match`() {
        assertNull(hit("https://youtube.com/shorts/x", setOf(ShortFormPlatform.TIKTOK)))
        assertNull(hit("https://tiktok.com/", emptySet()))
        assertNotNull(hit("https://tiktok.com/", setOf(ShortFormPlatform.TIKTOK)))
    }
}
