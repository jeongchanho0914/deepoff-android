package pony.tothemoon.core.web

/** One accessibility node reduced to the fields the pure detectors read. */
data class NodeSnapshot(
    /** Full resource name such as `com.google.android.youtube:id/reel_recycler`, or null. */
    val viewId: String? = null,
    val className: String? = null,
    val text: String? = null,
    val contentDescription: String? = null,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
    val visibleToUser: Boolean = true,
    val selected: Boolean = false,
    val focused: Boolean = false,
    val editable: Boolean = false,
    /** True for nodes inside a WebView/GeckoView/SurfaceView subtree (page content, not app chrome). */
    val inWebContent: Boolean = false,
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top

    /** `reel_recycler` for `pkg:id/reel_recycler`; empty when there is no id. */
    val idName: String get() = viewId?.substringAfter(":id/", viewId.substringAfterLast('/'))?.lowercase().orEmpty()

    val isWebViewLike: Boolean
        get() = className.orEmpty().let {
            it.contains("WebView", ignoreCase = true) || it.contains("GeckoView", ignoreCase = true)
        }
}

/** The visible part of the foreground window, captured once so detectors stay pure. */
data class ScreenSnapshot(
    val packageName: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val nodes: List<NodeSnapshot>,
    /** Class of the foreground activity when known (window-state event), else null. */
    val activityClass: String? = null,
) {
    /** Nodes that are on screen right now. */
    val visibleNodes: List<NodeSnapshot> by lazy {
        nodes.filter { it.visibleToUser && it.width > 0 && it.height > 0 && it.bottom > 0 && it.top < screenHeight }
    }
}
