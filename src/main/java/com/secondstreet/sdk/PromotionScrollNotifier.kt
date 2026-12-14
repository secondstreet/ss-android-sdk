package com.secondstreet.sdk

import android.graphics.Rect
import android.view.View
import android.view.ViewTreeObserver
import android.webkit.WebView
import org.json.JSONObject

internal class PromotionScrollNotifier(private val webView: WebView) :
    View.OnAttachStateChangeListener,
    ViewTreeObserver.OnPreDrawListener {

    private var observer: ViewTreeObserver? = null
    private var pageReady = false
    private var destroyed = false
    private var lastGeometry: Geometry? = null
    private var pendingGeometry: Geometry? = null
    private var scheduled = false
    private val dispatch = Runnable {
        scheduled = false
        val geometry = pendingGeometry
        pendingGeometry = null
        if (pageReady && !destroyed && webView.isAttachedToWindow && geometry != null) {
            webView.evaluateJavascript(script(geometry), null)
        }
    }

    init {
        webView.addOnAttachStateChangeListener(this)
        if (webView.isAttachedToWindow) observe()
    }

    fun onPageStarted() {
        pageReady = false
        reset()
    }

    fun onPageFinished() {
        if (destroyed) return
        pageReady = true
        lastGeometry = null
        webView.invalidate()
    }

    override fun onViewAttachedToWindow(view: View) {
        if (!destroyed) observe()
    }

    override fun onViewDetachedFromWindow(view: View) {
        stopObserving()
    }

    override fun onPreDraw(): Boolean {
        if (!pageReady || destroyed || !webView.isShown || webView.width <= 0) return true

        val viewport = Rect()
        webView.getWindowVisibleDisplayFrame(viewport)
        if (viewport.isEmpty) return true
        val location = IntArray(2)
        webView.getLocationOnScreen(location)
        val visible = Rect()
        val isVisible = webView.getGlobalVisibleRect(visible)
        // getGlobalVisibleRect uses root-view coordinates, not screen coordinates.
        val rootLocation = IntArray(2)
        webView.rootView.getLocationOnScreen(rootLocation)
        visible.offset(rootLocation[0] - webView.rootView.scrollX, rootLocation[1] - webView.rootView.scrollY)

        var hostScrollX = 0
        var hostScrollY = 0
        var parent = webView.parent
        while (parent is View) {
            val parentView: View = parent
            hostScrollX += parentView.scrollX
            hostScrollY += parentView.scrollY
            parent = parentView.parent
        }

        val geometry = Geometry(
            left = location[0] - viewport.left,
            top = location[1] - viewport.top,
            width = webView.width,
            viewportWidth = viewport.width(),
            viewportHeight = viewport.height(),
            hostScrollX = hostScrollX,
            hostScrollY = hostScrollY,
            innerScrollX = webView.scrollX,
            innerScrollY = webView.scrollY,
            scale = webView.scale,
            visibleTop = if (isVisible) (visible.top - viewport.top).coerceAtLeast(0) else null
        )
        if (geometry != lastGeometry) {
            lastGeometry = geometry
            pendingGeometry = geometry
            if (!scheduled) {
                scheduled = true
                webView.postOnAnimation(dispatch)
            }
        }
        return true
    }

    fun destroy() {
        destroyed = true
        stopObserving()
        webView.removeOnAttachStateChangeListener(this)
    }

    private fun observe() {
        stopObserving()
        observer = webView.viewTreeObserver.also { it.addOnPreDrawListener(this) }
        webView.invalidate()
    }

    private fun stopObserving() {
        observer?.takeIf { it.isAlive }?.removeOnPreDrawListener(this)
        observer = null
        reset()
    }

    private fun reset() {
        webView.removeCallbacks(dispatch)
        scheduled = false
        pendingGeometry = null
        lastGeometry = null
    }

    internal data class Geometry(
        val left: Int,
        val top: Int,
        val width: Int,
        val viewportWidth: Int,
        val viewportHeight: Int,
        val hostScrollX: Int,
        val hostScrollY: Int,
        val innerScrollX: Int,
        val innerScrollY: Int,
        val scale: Float,
        val visibleTop: Int?
    )

    internal companion object {
        fun script(geometry: Geometry): String {
            val data = JSONObject().apply {
                put("left", geometry.left)
                put("top", geometry.top)
                put("width", geometry.width)
                put("viewportWidth", geometry.viewportWidth)
                put("viewportHeight", geometry.viewportHeight)
                put("hostScrollX", geometry.hostScrollX)
                put("hostScrollY", geometry.hostScrollY)
                put("innerScrollX", geometry.innerScrollX)
                put("innerScrollY", geometry.innerScrollY)
                put("visibleTop", geometry.visibleTop ?: JSONObject.NULL)
            }
            // Convert native pixels using the document's current CSS viewport width.
            return """
                (function() {
                    var g = $data;
                    var ratio = window.innerWidth / g.width;
                    if (!Number.isFinite(ratio) || ratio <= 0) return;
                    var offset = g.visibleTop === null ? 0 : Math.ceil(g.visibleTop * ratio);
                    window.postMessage({
                        event: 'scroll',
                        data: {
                            scrollX: (g.hostScrollX - g.left + g.innerScrollX) * ratio,
                            scrollY: (g.hostScrollY - g.top + g.innerScrollY) * ratio,
                            innerScrollY: (g.innerScrollY - g.top) * ratio,
                            innerWidth: g.viewportWidth * ratio,
                            innerHeight: g.viewportHeight * ratio,
                            iframeOffset: offset < 500 ? offset : 0,
                            isNative: false
                        }
                    }, window.location.origin);
                })();
            """.trimIndent()
        }
    }
}
