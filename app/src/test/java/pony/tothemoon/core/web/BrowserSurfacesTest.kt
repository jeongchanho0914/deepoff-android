package pony.tothemoon.core.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserSurfacesTest {
    private val w = 1080
    private val h = 2400

    private fun snap(pkg: String, vararg nodes: NodeSnapshot, activity: String? = null) =
        ScreenSnapshot(pkg, w, h, nodes.toList(), activity)

    private fun webView(inWeb: Boolean = false) =
        NodeSnapshot(className = "android.webkit.WebView", left = 0, top = 200, right = w, bottom = 2300, inWebContent = inWeb)

    private fun bar(pkg: String, id: String, text: String, top: Int = 100, focused: Boolean = false) =
        NodeSnapshot(viewId = "$pkg:id/$id", className = "android.widget.EditText", text = text, left = 0, top = top, right = w, bottom = top + 100, focused = focused, editable = true)

    @Test
    fun `webapk packages are treated as browsers`() {
        assertTrue(BrowserSurfaces.isWebApk("org.chromium.webapk.a1b2c3d4"))
        assertTrue(BrowserSurfaces.shouldInspectUrl(snap("org.chromium.webapk.a1b2c3d4")))
        assertFalse(BrowserSurfaces.isWebApk("org.chromium.chrome.x"))
        assertFalse(BrowserSurfaces.shouldInspectUrl(snap("com.example.notes")))
    }

    @Test
    fun `custom tabs run in the provider browser package`() {
        val pkg = "com.android.chrome"
        val s = snap(pkg, bar(pkg, "url_bar", "youtube.com"), webView())
        assertTrue(BrowserSurfaces.shouldInspectUrl(s))
        assertEquals("youtube.com", BrowserSurfaces.extractUrl(s, BrowserSurfaces.urlBarIds(pkg), imeOpen = false))
        assertTrue(BrowserSurfaces.shouldInspectUrl(snap("com.sec.android.app.sbrowser")))
        assertTrue(BrowserSurfaces.shouldInspectUrl(snap("com.example.otherbrowser"), setOf("com.example.otherbrowser")))
    }

    @Test
    fun `in-app browser needs a visible web view before urls are read`() {
        for (pkg in listOf("com.kakao.talk", "com.instagram.android", "com.facebook.katana", "com.nhn.android.search")) {
            assertTrue(pkg, BrowserSurfaces.shouldInspectUrl(snap(pkg, webView())))
        }
        assertTrue(BrowserSurfaces.shouldInspectUrl(snap("com.kakao.talk", activity = "com.kakao.talk.activity.InAppBrowserActivity")))
        assertFalse(BrowserSurfaces.shouldInspectUrl(snap("com.instagram.android", NodeSnapshot(className = "android.widget.FrameLayout", right = w, bottom = h))))
        val offscreen = webView().copy(visibleToUser = false)
        assertFalse(BrowserSurfaces.shouldInspectUrl(snap("com.facebook.katana", offscreen)))
    }

    @Test
    fun `kakaotalk chat with a link is not treated as a browser`() {
        val chat = NodeSnapshot(className = "android.widget.TextView", text = "youtube.com/shorts/abc", left = 0, top = 150, right = w, bottom = 250)
        val s = snap("com.kakao.talk", chat)
        assertFalse(BrowserSurfaces.shouldInspectUrl(s))
    }

    @Test
    fun `url is read from the known address bar id`() {
        val pkg = "com.android.chrome"
        val s = snap(pkg, bar(pkg, "url_bar", "m.youtube.com/shorts/abc"), webView())
        assertEquals("m.youtube.com/shorts/abc", BrowserSurfaces.extractUrl(s, BrowserSurfaces.urlBarIds(pkg), false))
        val sbrowser = "com.sec.android.app.sbrowser"
        val s2 = snap(sbrowser, bar(sbrowser, "location_bar_edit_text", "https://tiktok.com/@a", top = 2200), webView())
        assertEquals("https://tiktok.com/@a", BrowserSurfaces.extractUrl(s2, BrowserSurfaces.urlBarIds(sbrowser), false))
    }

    @Test
    fun `url is read from a toolbar text node when the id is unknown`() {
        val pkg = "com.kakao.talk"
        val toolbarTitle = NodeSnapshot(viewId = "$pkg:id/some_renamed_id", className = "android.widget.TextView", text = "www.youtube.com/shorts/abc", left = 0, top = 80, right = w, bottom = 180)
        val s = snap(pkg, toolbarTitle, webView())
        assertEquals("www.youtube.com/shorts/abc", BrowserSurfaces.extractUrl(s, BrowserSurfaces.urlBarIds(pkg), false))
        val bottomBar = toolbarTitle.copy(top = 2250, bottom = 2350)
        assertEquals("www.youtube.com/shorts/abc", BrowserSurfaces.extractUrl(snap(pkg, bottomBar, webView()), BrowserSurfaces.urlBarIds(pkg), false))
    }

    @Test
    fun `url text inside the web content is ignored`() {
        val pkg = "com.kakao.talk"
        val pageText = NodeSnapshot(className = "android.view.View", text = "youtube.com/shorts/abc", left = 0, top = 120, right = w, bottom = 220, inWebContent = true)
        assertNull(BrowserSurfaces.extractUrl(snap(pkg, webView(), pageText), BrowserSurfaces.urlBarIds(pkg), false))
        val middle = NodeSnapshot(className = "android.widget.TextView", text = "youtube.com/shorts/abc", left = 0, top = 1000, right = w, bottom = 1100)
        assertNull(BrowserSurfaces.extractUrl(snap(pkg, webView(), middle), BrowserSurfaces.urlBarIds(pkg), false))
    }

    @Test
    fun `address bar being edited is not read`() {
        val pkg = "com.android.chrome"
        val editing = bar(pkg, "url_bar", "youtube.com/shorts/abc", focused = true)
        assertNull(BrowserSurfaces.extractUrl(snap(pkg, editing, webView()), BrowserSurfaces.urlBarIds(pkg), imeOpen = true))
        // Same bar with the keyboard closed is still read, so closing the keyboard is not a bypass.
        assertEquals(
            "youtube.com/shorts/abc",
            BrowserSurfaces.extractUrl(snap(pkg, editing, webView()), BrowserSurfaces.urlBarIds(pkg), imeOpen = false),
        )
    }

    @Test
    fun `incognito does not suppress url inspection`() {
        val pkg = "com.android.chrome"
        val incognitoBadge = NodeSnapshot(className = "android.widget.ImageButton", contentDescription = "Incognito", left = 900, top = 100, right = 1000, bottom = 200)
        val s = snap(pkg, incognitoBadge, bar(pkg, "url_bar", "m.youtube.com/shorts/abc"), webView())
        assertTrue(BrowserSurfaces.shouldInspectUrl(s))
        assertEquals("m.youtube.com/shorts/abc", BrowserSurfaces.extractUrl(s, BrowserSurfaces.urlBarIds(pkg), false))
        val samsungSecret = snap("com.sec.android.app.sbrowser", NodeSnapshot(text = "비밀 모드", left = 0, top = 50, right = 300, bottom = 120))
        assertTrue(BrowserSurfaces.shouldInspectUrl(samsungSecret))
    }
}
