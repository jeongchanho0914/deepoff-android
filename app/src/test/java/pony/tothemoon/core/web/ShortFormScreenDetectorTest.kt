package pony.tothemoon.core.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.core.model.ShortFormPlatform

class ShortFormScreenDetectorTest {
    private val w = 1080
    private val h = 2400
    private val yt = "com.google.android.youtube"
    private val ig = "com.instagram.android"
    private val naver = "com.nhn.android.search"
    private val fb = "com.facebook.katana"

    private fun snap(pkg: String, vararg nodes: NodeSnapshot) = ScreenSnapshot(pkg, w, h, nodes.toList())

    private fun full(pkg: String, id: String) =
        NodeSnapshot(viewId = "$pkg:id/$id", className = "androidx.viewpager2.widget.ViewPager2", left = 0, top = 0, right = w, bottom = h)

    private fun small(pkg: String, id: String, top: Int = 600) =
        NodeSnapshot(viewId = "$pkg:id/$id", className = "android.view.ViewGroup", left = 0, top = top, right = 400, bottom = top + 300)

    private fun tab(label: String, selected: Boolean) =
        NodeSnapshot(className = "android.widget.TextView", contentDescription = label, selected = selected, left = 0, top = 2250, right = 200, bottom = 2400)

    private fun detect(p: ShortFormPlatform, s: ScreenSnapshot) = ShortFormScreenDetector.isShortFormScreen(p, s)

    @Test
    fun `youtube shorts player is detected by its strong view id`() {
        assertTrue(detect(ShortFormPlatform.YOUTUBE, snap(yt, full(yt, "reel_recycler"))))
        assertTrue(detect(ShortFormPlatform.YOUTUBE, snap(yt, small(yt, "reel_watch_fragment_root"))))
    }

    @Test
    fun `youtube shorts player is detected after the strong id is renamed`() {
        // A future build renames the pager but still ships reel_* views and a selected Shorts tab.
        val renamed = snap(yt, full(yt, "reel_player_pager_v2"), small(yt, "reel_channel_bar"), tab("Shorts", selected = true))
        assertTrue(detect(ShortFormPlatform.YOUTUBE, renamed))
        val korean = snap(yt, full(yt, "shorts_player_container"), tab("쇼츠", selected = true))
        assertTrue(detect(ShortFormPlatform.YOUTUBE, korean))
    }

    @Test
    fun `youtube home feed with a shorts shelf is allowed`() {
        val home = snap(
            yt,
            small(yt, "reel_shelf_header", 400), small(yt, "reel_item_thumbnail", 700), small(yt, "reel_item_title", 1000),
            tab("Home", selected = true), tab("Shorts", selected = false),
        )
        assertFalse(detect(ShortFormPlatform.YOUTUBE, home))
    }

    @Test
    fun `youtube watch page is allowed`() {
        val watch = snap(yt, full(yt, "watch_while_layout"), small(yt, "player_view"), small(yt, "like_button"), tab("Home", selected = true))
        assertFalse(detect(ShortFormPlatform.YOUTUBE, watch))
    }

    @Test
    fun `instagram reels viewer is detected`() {
        assertTrue(detect(ShortFormPlatform.INSTAGRAM, snap(ig, full(ig, "clips_viewer_view_pager"))))
    }

    @Test
    fun `instagram feed and direct messages are allowed`() {
        val feed = snap(
            ig, small(ig, "feed_recycler", 300), small(ig, "clips_tab", 2250), small(ig, "clips_media_component", 800),
            tab("Home", selected = true), tab("Reels", selected = false),
        )
        assertFalse(detect(ShortFormPlatform.INSTAGRAM, feed))
        val dm = snap(ig, full(ig, "direct_thread_recycler"), small(ig, "row_thread_composer_edittext", 2200))
        assertFalse(detect(ShortFormPlatform.INSTAGRAM, dm))
    }

    @Test
    fun `instagram reels tab is detected after the viewer id is renamed`() {
        val renamed = snap(ig, full(ig, "clips_viewer_pager_v3"), tab("Reels", selected = true))
        assertTrue(detect(ShortFormPlatform.INSTAGRAM, renamed))
        assertTrue(detect(ShortFormPlatform.INSTAGRAM, snap(ig, full(ig, "clips_pager"), tab("릴스", selected = true))))
    }

    @Test
    fun `tiktok is blocked on every screen`() {
        for (p in ShortFormPlatform.TIKTOK.packages) {
            assertTrue(p, detect(ShortFormPlatform.TIKTOK, snap(p)))
        }
        assertFalse(detect(ShortFormPlatform.TIKTOK, snap(yt)))
    }

    @Test
    fun `naver clip tab inside the naver app is detected but search is allowed`() {
        val clip = snap(naver, full(naver, "clip_player_pager"), tab("클립", selected = true))
        assertTrue(detect(ShortFormPlatform.NAVER_CLIP, clip))
        val search = snap(naver, full(naver, "search_result_list"), small(naver, "search_bar_text", 100), tab("홈", selected = true), tab("클립", selected = false))
        assertFalse(detect(ShortFormPlatform.NAVER_CLIP, search))
    }

    @Test
    fun `facebook reels are detected but the news feed is allowed`() {
        val reels = snap(fb, full(fb, "reels_viewer_pager"), tab("Reels", selected = true))
        assertTrue(detect(ShortFormPlatform.FACEBOOK, reels))
        val feed = snap(fb, small(fb, "news_feed_list", 300), tab("Home", selected = true), tab("Reels", selected = false))
        assertFalse(detect(ShortFormPlatform.FACEBOOK, feed))
    }

    @Test
    fun `offscreen nodes do not count`() {
        val hidden = full(yt, "reel_recycler").copy(visibleToUser = false)
        assertFalse(detect(ShortFormPlatform.YOUTUBE, snap(yt, hidden)))
        val belowScreen = full(yt, "reel_recycler").copy(top = h + 10, bottom = h + 2000)
        assertFalse(detect(ShortFormPlatform.YOUTUBE, snap(yt, belowScreen)))
    }

    @Test
    fun `a package of another platform never matches`() {
        assertFalse(detect(ShortFormPlatform.YOUTUBE, snap(ig, full(ig, "reel_recycler"))))
        assertEquals(0, ShortFormScreenDetector.score(ShortFormPlatform.INSTAGRAM, snap(yt, full(yt, "clips_viewer_view_pager"))))
        assertEquals(ShortFormPlatform.INSTAGRAM, ShortFormScreenDetector.platformForPackage(ig, ShortFormPlatform.entries.toSet()))
        assertEquals(null, ShortFormScreenDetector.platformForPackage(ig, setOf(ShortFormPlatform.YOUTUBE)))
    }
}
