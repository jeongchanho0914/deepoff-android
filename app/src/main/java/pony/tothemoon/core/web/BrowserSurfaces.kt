package pony.tothemoon.core.web

/**
 * Which foreground windows show web addresses, and how to read the address from a snapshot.
 * Covers browsers, Chrome Custom Tabs (they run inside the provider browser), WebAPK PWAs and the
 * in-app browsers of messengers and social apps. Pure, so the decisions are JVM-testable.
 */
object BrowserSurfaces {
    val BROWSER_PACKAGES: Set<String> = setOf(
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
        "com.google.android.apps.chrome", "org.chromium.chrome",
        "com.sec.android.app.sbrowser", "com.sec.android.app.sbrowser.beta",
        "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix",
        "org.mozilla.focus", "org.mozilla.klar",
        "com.naver.whale", "com.brave.browser", "com.microsoft.emmx",
        "com.opera.browser", "com.opera.mini.native", "com.opera.gx",
        "com.kiwibrowser.browser", "com.vivaldi.browser", "com.duckduckgo.mobile.android",
        "mark.via.gp", "mark.via",
        "com.google.android.googlequicksearchbox", "com.nhn.android.search", "net.daum.android.daum",
    )

    /** WebAPK (installed PWA) packages: `org.chromium.webapk.<hash>` from Chrome and Samsung Internet. */
    val WEBAPK_PREFIXES: List<String> = listOf("org.chromium.webapk.")

    /** Apps that open links in their own web view. Their URLs are only read while a web view is shown. */
    val IN_APP_BROWSER_HOSTS: Set<String> = setOf(
        "com.kakao.talk",
        "com.instagram.android", "com.instagram.lite", "com.instagram.barcelona",
        "com.facebook.katana", "com.facebook.lite", "com.facebook.orca",
        "com.nhn.android.band", "jp.naver.line.android",
        "com.twitter.android", "com.linkedin.android", "com.pinterest",
        "com.nhn.android.navercafe", "net.daum.android.cafe",
    )

    private val IN_APP_ACTIVITY_HINTS = listOf("inappbrowser", "browseractivity", "webviewactivity", "customtab")

    fun isWebApk(packageName: String): Boolean = WEBAPK_PREFIXES.any { packageName.startsWith(it) }

    fun isBrowserPackage(packageName: String, discovered: Set<String> = emptySet()): Boolean =
        packageName in BROWSER_PACKAGES || packageName in discovered || isWebApk(packageName)

    /**
     * Whether the foreground window should have its address read and checked against the block lists.
     * Incognito and secret tabs are never a reason to skip: they run in the same packages and must be
     * inspected exactly like normal tabs.
     */
    fun shouldInspectUrl(snapshot: ScreenSnapshot, discoveredBrowsers: Set<String> = emptySet()): Boolean {
        val pkg = snapshot.packageName
        if (isBrowserPackage(pkg, discoveredBrowsers)) return true
        if (pkg !in IN_APP_BROWSER_HOSTS) return false
        val cls = snapshot.activityClass.orEmpty().lowercase()
        if (IN_APP_ACTIVITY_HINTS.any { it in cls }) return true
        return snapshot.visibleNodes.any {
            it.isWebViewLike && it.height >= snapshot.screenHeight * 0.4f && it.width >= snapshot.screenWidth * 0.8f
        }
    }

    /** Address bar view ids to try for [packageName], most specific first. */
    fun urlBarIds(packageName: String): List<String> {
        URL_BAR_IDS[packageName]?.let { return it }
        return listOf(
            "$packageName:id/url_bar",
            "$packageName:id/mozac_browser_toolbar_url_view",
            "$packageName:id/mozac_browser_toolbar_origin_view",
            "$packageName:id/action_bar_subtitle",
        )
    }

    private val URL_EXTRACT_REGEX = Regex(
        """(?:https?://)?(?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,}(?:/[^\s,;"'<>()\[\]]*)?""",
    )

    /** The part of [raw] that parses as a URL, or null. */
    fun extractUrlFromText(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        if (UrlNormalizer.normalize(trimmed) != null) return trimmed
        val match = URL_EXTRACT_REGEX.find(trimmed)?.value ?: return null
        return match.takeIf { UrlNormalizer.normalize(it) != null }
    }

    private fun nodeUrl(n: NodeSnapshot): String? =
        extractUrlFromText(n.text) ?: extractUrlFromText(n.contentDescription)

    /** True while the user is typing in the address bar (an inline suggestion must not be blocked). */
    fun isAddressBarBeingEdited(snapshot: ScreenSnapshot, urlBarIds: List<String>, imeOpen: Boolean): Boolean {
        if (!imeOpen) return false
        val focused = snapshot.nodes.firstOrNull { it.focused && it.editable } ?: return false
        val id = focused.viewId.orEmpty()
        if (id in urlBarIds) return true
        val lower = id.lowercase()
        if (listOf("url", "location_bar", "omnibar", "search_box", "search_bar", "address").any { it in lower }) return true
        if (focused.inWebContent) return false
        val cls = focused.className.orEmpty()
        if (!cls.contains("EditText", true) && !cls.contains("AutoComplete", true)) return false
        return focused.top in 0..(snapshot.screenHeight * 0.25f).toInt() ||
            focused.bottom >= (snapshot.screenHeight * 0.5f).toInt()
    }

    /**
     * Reads the current address: first from the known address bar ids, then from any app-chrome node
     * in the top or bottom bar whose text parses as a URL. Page content is never used.
     */
    fun extractUrl(snapshot: ScreenSnapshot, urlBarIds: List<String>, imeOpen: Boolean): String? {
        if (isAddressBarBeingEdited(snapshot, urlBarIds, imeOpen)) return null
        for (id in urlBarIds) {
            if (id.contains("edit_url", ignoreCase = true)) continue
            for (n in snapshot.nodes) {
                if (n.viewId != id || n.inWebContent) continue
                if (imeOpen && n.focused) continue
                nodeUrl(n)?.let { return it }
            }
        }
        val h = snapshot.screenHeight
        for (n in snapshot.nodes) {
            if (n.inWebContent || n.isWebViewLike || !n.visibleToUser) continue
            if (imeOpen && n.focused) continue
            val url = nodeUrl(n) ?: continue
            val inTopBar = n.top in 0..(h * 0.25f).toInt() && n.height < h / 2
            val inBottomBar = n.bottom in (h * 0.75f).toInt()..(h + 100) && n.top >= (h * 0.65f).toInt() && n.height < h / 2
            if (inTopBar || inBottomBar) return url
        }
        return null
    }

    private val URL_BAR_IDS: Map<String, List<String>> = buildMap {
        for (p in listOf("org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix", "org.mozilla.focus", "org.mozilla.klar")) {
            put(p, listOf("$p:id/mozac_browser_toolbar_url_view", "$p:id/mozac_browser_toolbar_origin_view", "$p:id/mozac_browser_toolbar_edit_url_view", "$p:id/url_bar"))
        }
        for (p in listOf(
            "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
            "com.google.android.apps.chrome", "org.chromium.chrome",
            "com.naver.whale", "com.brave.browser", "com.microsoft.emmx", "com.kiwibrowser.browser", "com.vivaldi.browser",
        )) {
            // Custom Tabs show only the host in url_bar, so path rules cannot match there; host rules do.
            put(p, listOf("$p:id/url_bar"))
        }
        for (p in listOf("com.sec.android.app.sbrowser", "com.sec.android.app.sbrowser.beta")) {
            put(p, listOf("$p:id/location_bar_edit_text", "$p:id/url_bar", "$p:id/custom_tab_url_text"))
        }
        put("com.nhn.android.search", listOf("com.nhn.android.search:id/search_bar_text", "com.nhn.android.search:id/url_bar", "com.nhn.android.search:id/inapp_url", "com.nhn.android.search:id/title"))
        put("net.daum.android.daum", listOf("net.daum.android.daum:id/url_bar", "net.daum.android.daum:id/search_bar_text"))
        put("com.duckduckgo.mobile.android", listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"))
        put("com.opera.browser", listOf("com.opera.browser:id/url_field", "com.opera.browser:id/url_bar"))
        put("com.opera.mini.native", listOf("com.opera.mini.native:id/url_field"))
        put("com.opera.gx", listOf("com.opera.gx:id/url_field"))
        put("com.google.android.googlequicksearchbox", listOf("com.google.android.googlequicksearchbox:id/googleapp_browser_url_bar", "com.google.android.googlequicksearchbox:id/url_bar"))
    }
}
