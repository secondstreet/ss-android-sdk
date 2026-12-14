package com.secondstreet.sdk

import android.app.Activity
import android.content.Intent
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.PorterDuff
import android.net.Uri
import android.os.Message
import android.os.SystemClock
import android.view.ViewParent
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.JavascriptInterface
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.FragmentActivity

object PromotionKit {

    private const val LOG_TAG = "SS-ANDROID-SDK"
    private const val MIN_INLINE_INITIAL_HEIGHT_DP = 300

    private var listener: PromotionListener? = null

    // ── Show promotion directly ───────────────────────────────────────────────
    fun show(
        activity: Activity,
        promoId: String,
        testServer: String? = null,
        heightPercent: Int = 100,
        topOffset: Float = 0f,
        listener: PromotionListener? = null
    ) {
        val config = PromotionConfig(
            promoId       = promoId,
            testServer    = testServer,
            mode          = PromotionMode.Direct,
            heightPercent = heightPercent,
            topOffset     = topOffset
        )
        show(activity, config, listener)
    }

    fun show(
        activity: Activity,
        config: PromotionConfig,
        listener: PromotionListener? = null
    ) {
        this.listener = listener
        val intent = PromotionActivity.createIntent(activity, config)
        activity.startActivity(intent)
        activity.overridePendingTransition(android.R.anim.slide_in_left, 0)
    }

    // ── Attach floating button ────────────────────────────────────────────────
    fun attach(
        activity: Activity,
        promoId: String,
        testServer: String? = null,
        mode: PromotionMode.FloatingButton = PromotionMode.FloatingButton(),
        heightPercent: Int = 100,
        topOffset: Float = 0f,
        listener: PromotionListener? = null
    ) {
        val config = PromotionConfig(
            promoId       = promoId,
            testServer    = testServer,
            mode          = mode,
            heightPercent = heightPercent,
            topOffset     = topOffset
        )
        attach(activity, config, listener)
    }

    fun attach(
        activity: Activity,
        config: PromotionConfig,
        listener: PromotionListener? = null
    ) {
        this.listener = listener

        val mode = config.mode
        if (mode !is PromotionMode.FloatingButton) {
            show(activity, config, listener)
            return
        }

        val rootView = activity.findViewById<ViewGroup>(android.R.id.content)
        val fab      = PromotionFloatingButton(activity)
        fab.configure(
            icon        = mode.icon,
            label       = mode.label,
            buttonColor = mode.buttonColor ?: config.accentColor
        )

        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity      = Gravity.BOTTOM or Gravity.END
            bottomMargin = dpToPx(activity, 32)
            marginEnd    = dpToPx(activity, 24)
        }

        rootView.addView(fab, params)

        fab.onTap = {
            val intent = PromotionActivity.createIntent(activity, config)
            intent.flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            activity.startActivity(intent)
        }
    }

    fun inline(
        context: Context,
        promoId: String,
        testServer: String? = null,
        heightDp: Int = 400,
        customUrl: String? = null,
        topOffset: Float = 0f,
        listener: PromotionListener? = null,
        onLoadingStateChanged: ((Boolean) -> Unit)? = null
    ): WebView {
        this.listener = listener

        val url = if (customUrl != null) {
            // Construct URL with path structure: customUrl/embed/promotionId/
            val baseUrl = customUrl.trimEnd('/')
            "$baseUrl/embed/$promoId/"
        } else {
            PromotionConfig(
                promoId = promoId,
                testServer = testServer
            ).buildUrl()
        }

        val density = context.resources.displayMetrics.density
        val requestedHeightPx = (heightDp * density).toInt().coerceAtLeast(1)
        val initialHeightPx = (MIN_INLINE_INITIAL_HEIGHT_DP * density).toInt().coerceAtLeast(1)
        val minHeightPx = kotlin.math.max(requestedHeightPx, initialHeightPx)

        val displayMetrics = context.resources.displayMetrics
        var drawInternalLoader = onLoadingStateChanged == null

        val webView = object : WebView(context) {
            val scrollNotifier by lazy { PromotionScrollNotifier(this) }

            override fun destroy() {
                scrollNotifier.destroy()
                super.destroy()
            }

            private val density = resources.displayMetrics.density
            private val strokePx = 3f * density
            private val spinnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = Color.parseColor("#666666")
                strokeCap = Paint.Cap.ROUND
            }
            private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = Color.parseColor("#d9d9d9")
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                if (!drawInternalLoader) return

                canvas.drawColor(Color.WHITE)

                val cx = width / 2f
                val cy = height / 2f
                val maxRadius = (kotlin.math.min(width, height) / 2f) - (strokePx * 2f)
                val radius = kotlin.math.min(14f * density, maxRadius)
                if (radius <= 0f) return

                val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
                canvas.drawArc(oval, 0f, 360f, false, trackPaint)

                val startAngle = ((SystemClock.uptimeMillis() / 4L) % 360L).toFloat()
                canvas.drawArc(oval, startAngle, 110f, false, spinnerPaint)
                postInvalidateOnAnimation()
            }
        }
        webView.visibility = View.VISIBLE
        webView.setBackgroundColor(Color.WHITE)
        webView.minimumHeight = minHeightPx
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            minHeightPx
        )
        webView.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            val currentHeight = view.height
            if (currentHeight >= minHeightPx) return@addOnLayoutChangeListener
            val lp = view.layoutParams ?: return@addOnLayoutChangeListener
            if (lp.height >= minHeightPx) return@addOnLayoutChangeListener
            lp.height = minHeightPx
            view.layoutParams = lp
            view.requestLayout()
            Log.d(LOG_TAG, "inline height corrected: measured=$currentHeight applied=$minHeightPx")
        }
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        val scrollNotifier = webView.scrollNotifier

        // Prefer auto-height, but keep WebView scroll as fallback for constrained parents.
        webView.isScrollContainer = true
        webView.isVerticalScrollBarEnabled = true
        webView.isHorizontalScrollBarEnabled = false
        webView.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        webView.settings.loadWithOverviewMode = true
        webView.settings.useWideViewPort = true
        webView.settings.setSupportMultipleWindows(true)
        webView.settings.javaScriptCanOpenWindowsAutomatically = true
        webView.minimumHeight = minHeightPx
        webView.settings.allowFileAccess = true
        webView.settings.allowContentAccess = true

        webView.addJavascriptInterface(object {
            @JavascriptInterface
            fun postMessage(message: String?) {
                webView.post {
                    try {
                        val parsed = PromotionInlineBridgeUtils.parseBridgeMessage(message) ?: return@post
                        val event = parsed.event
                        val data = parsed.data
                        val map = parsed.map

                        when (event) {
                            "scrollTo" -> {
                                val behavior = "instant"
                                val selector = PromotionInlineBridgeUtils.parseScrollSelector(data)
                                val block = PromotionInlineBridgeUtils.parseScrollBlock(data)
                                val topOffsetPx = PromotionInlineBridgeUtils.parseScrollTopOffsetOrNull(data) ?: topOffset

                                Log.d(
                                    LOG_TAG,
                                    "bridge event=scrollTo selector=${previewSelector(selector)} block=$block behavior=$behavior offset=$topOffsetPx"
                                )

                                if (selector != null) {
                                    PromotionInlineBridgeUtils.applyScrollToSelector(
                                        view = webView,
                                        selector = selector,
                                        behavior = behavior,
                                        block = block,
                                        topOffsetPx = topOffsetPx
                                    ) { found, detail ->
                                        Log.d(
                                            LOG_TAG,
                                            "scrollTo selector result: selector=${previewSelector(selector)}, found=$found, detail=$detail"
                                        )
                                        maybeFallbackNativeParentScroll(webView, selector, topOffsetPx, detail)
                                    }
                                } else {
                                    Log.d(LOG_TAG, "bridge event=scrollTo ignored: no selector")
                                }
                            }
                            "scrollToTop" -> {
                                val behavior = "instant"
                                PromotionInlineBridgeUtils.applyScrollToTop(webView, behavior)
                            }
                            "resize" -> {
                                val heightCssPx = PromotionInlineBridgeUtils.parseResizeCssHeight(data)
                                val requestedHeightPx = PromotionInlineBridgeUtils.toInlineHeightPx(
                                    cssHeight = heightCssPx,
                                    density = displayMetrics.density,
                                    minHeightPx = minHeightPx
                                )

                                if (requestedHeightPx > 0) {
                                    PromotionInlineBridgeUtils.applyInlineHeight(webView, requestedHeightPx) { appliedHeightPx ->
                                        PromotionInlineBridgeUtils.sendResizeAck(webView, appliedHeightPx)
                                    }
                                }
                            }
                            "secondstreet:route:enter",
                            "promotion_ready" -> listener?.onLoad(promoId)
                            "secondstreet:form:submitted",
                            "secondstreet:formpage:submitted",
                            "promotion_complete" -> listener?.onComplete(promoId, map)
                            "secondstreet:form:abandoned",
                            "promotion_close" -> listener?.onClose(promoId)
                            else -> listener?.onEvent(promoId, event, map)
                        }
                    } catch (e: Exception) {
                        listener?.onError(promoId, PromotionError.Unknown(e.message ?: ""))
                    }
                }
            }
        }, "PromotionBridge")

        webView.webViewClient = object : WebViewClient() {
            private fun applyLoadingState(isLoading: Boolean) {
                if (onLoadingStateChanged != null) {
                    if (isLoading) {
                        webView.visibility = View.INVISIBLE
                    } else {
                        webView.visibility = View.VISIBLE
                    }
                    onLoadingStateChanged.invoke(isLoading)
                    return
                }

                drawInternalLoader = isLoading
                if (isLoading) {
                    webView.invalidate()
                }
            }

            private fun isRealContentUrl(url: String?): Boolean {
                if (url.isNullOrBlank()) return false
                if (url.startsWith("about:blank", ignoreCase = true)) return false
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                scrollNotifier.onPageStarted()
                if (isRealContentUrl(url)) {
                    applyLoadingState(true)
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val uri = request.url
                return PromotionLinkHandlingUtils.openIfExternal(context, uri, url)
            }

            override fun shouldOverrideUrlLoading(view: WebView, urlString: String): Boolean {
                val uri = Uri.parse(urlString)
                return PromotionLinkHandlingUtils.openIfExternal(context, uri, url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (!isRealContentUrl(url)) return
                scrollNotifier.onPageFinished()
                listener?.onLoad(promoId)
            }

            override fun onPageCommitVisible(view: WebView, url: String) {
                if (!isRealContentUrl(url)) return
                applyLoadingState(false)
            }

            override fun onReceivedError(
                view: WebView,
                request: android.webkit.WebResourceRequest,
                error: android.webkit.WebResourceError
            ) {
                if (!request.isForMainFrame) return
                if (!isRealContentUrl(request.url.toString())) return
                applyLoadingState(false)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                val hostActivity = findHostActivity(context)
                if (hostActivity !is FragmentActivity) {
                    filePathCallback.onReceiveValue(null)
                    Toast.makeText(context, "Inline file chooser requires an Activity context", Toast.LENGTH_SHORT).show()
                    return false
                }

                val launched = PromotionInlineFileChooserManager.launch(
                    activity = hostActivity,
                    pickerIntent = fileChooserParams.createIntent(),
                    callback = filePathCallback
                )

                if (!launched) {
                    Toast.makeText(context, "Cannot open file chooser", Toast.LENGTH_SHORT).show()
                    return false
                }

                return true
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message
            ): Boolean {
                return PromotionLinkHandlingUtils.handleCreateWindow(context, view, resultMsg)
            }
        }

        if (onLoadingStateChanged != null) {
            webView.visibility = View.INVISIBLE
            onLoadingStateChanged.invoke(true)
        }
        webView.loadUrl(url)

        // Re-apply initial layout params after setup to guard against host-side replacements.
        val layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            minHeightPx
        )
        webView.layoutParams = layoutParams
        webView.post {
            val currentHeight = webView.height
            if (currentHeight < minHeightPx) {
                val lp = webView.layoutParams ?: return@post
                lp.height = minHeightPx
                webView.layoutParams = lp
                webView.requestLayout()
                Log.d(LOG_TAG, "inline post height corrected: measured=$currentHeight applied=$minHeightPx")
            }
        }

        return webView
    }

    @Deprecated(
        message = "Use inline() instead. Its built-in loading indicator does not require a fixed-height wrapper."
    )
    fun inlineView(
        context: Context,
        promoId: String,
        testServer: String? = null,
        heightDp: Int = 400,
        customUrl: String? = null,
        topOffset: Float = 0f,
        listener: PromotionListener? = null
    ): ViewGroup {
        val density = context.resources.displayMetrics.density
        val requestedHeightPx = (heightDp * density).toInt().coerceAtLeast(1)
        val initialHeightPx = (MIN_INLINE_INITIAL_HEIGHT_DP * density).toInt().coerceAtLeast(1)
        val minHeightPx = kotlin.math.max(requestedHeightPx, initialHeightPx)

        val container = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                minHeightPx
            )
            minimumHeight = minHeightPx
            setBackgroundColor(Color.WHITE)
        }

        val loadingOverlay = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.WHITE)
            visibility = View.VISIBLE
        }

        val progressBar = ProgressBar(context)
        progressBar.indeterminateDrawable?.setColorFilter(Color.parseColor("#666666"), PorterDuff.Mode.SRC_IN)
        loadingOverlay.addView(
            progressBar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER
            }
        )

        var inlineWebView: WebView? = null
        val webView = inline(
            context = context,
            promoId = promoId,
            testServer = testServer,
            heightDp = heightDp,
            customUrl = customUrl,
            topOffset = topOffset,
            listener = listener,
            onLoadingStateChanged = { isLoading ->
                loadingOverlay.visibility = if (isLoading) View.VISIBLE else View.GONE
                inlineWebView?.visibility = if (isLoading) View.INVISIBLE else View.VISIBLE
            }
        )
        inlineWebView = webView

        webView.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )

        container.addView(webView)
        container.addView(loadingOverlay)

        return container
    }

    // ── Event relay ───────────────────────────────────────────────────────────
    fun notifyLoad(promoId: String)                                             { listener?.onLoad(promoId) }
    fun notifyComplete(promoId: String, reward: Map<String, Any>?)              { listener?.onComplete(promoId, reward) }
    fun notifyClose(promoId: String)                                            { listener?.onClose(promoId) }
    fun notifyError(promoId: String, error: PromotionError)                     { listener?.onError(promoId, error) }
    fun notifyRawEvent(promoId: String, event: String, data: Map<String, Any>?) { listener?.onEvent(promoId, event, data) }

    private fun dpToPx(activity: Activity, dp: Int): Int =
        (dp * activity.resources.displayMetrics.density).toInt()

    private tailrec fun findHostActivity(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findHostActivity(context.baseContext)
        else -> null
    }

    private fun previewSelector(selector: String?): String {
        if (selector.isNullOrBlank()) return "<none>"
        val compact = selector.replace("\n", " ").trim()
        return if (compact.length > 120) compact.substring(0, 120) + "..." else compact
    }

    private fun maybeFallbackNativeParentScroll(webView: WebView, selector: String, topOffsetPx: Float, detail: String?) {
        if (detail.isNullOrBlank()) return

        val cannotScrollWindow = detail.contains("parent=window") && detail.contains("canScroll=false")
        if (!cannotScrollWindow) return

        val rawTargetCss = extractDetailNumber(detail, "rawTarget") ?: return
        if (rawTargetCss <= 0f) return

        // Convert CSS px in page space into local WebView px so parent containers can bring it on screen.
        val scale = webView.scale.takeIf { it > 0f } ?: 1f
        val targetLocalPx = (rawTargetCss * scale).toInt().coerceAtLeast(0)
        val offsetLocalPx = (topOffsetPx.coerceAtLeast(0f) * scale).toInt()

        val webViewLocation = IntArray(2)
        webView.getLocationOnScreen(webViewLocation)

        val visibleFrame = Rect()
        webView.getWindowVisibleDisplayFrame(visibleFrame)

        val desiredTopOnScreen = visibleFrame.top + offsetLocalPx
        val elementTopOnScreen = webViewLocation[1] + targetLocalPx
        val deltaY = elementTopOnScreen - desiredTopOnScreen

        var handled = false
        val scrollContainer = findAncestorScrollContainer(webView)

        if (kotlin.math.abs(deltaY) > 1) {
            when (scrollContainer) {
                is NestedScrollView -> {
                    val targetY = (scrollContainer.scrollY + deltaY).coerceAtLeast(0)
                    scrollContainer.smoothScrollTo(scrollContainer.scrollX, targetY)
                    handled = true
                }
                is ScrollView -> {
                    val targetY = (scrollContainer.scrollY + deltaY).coerceAtLeast(0)
                    scrollContainer.smoothScrollTo(scrollContainer.scrollX, targetY)
                    handled = true
                }
            }
        } else {
            handled = true
        }

        if (!handled) {
            val desiredLocalTop = (targetLocalPx - offsetLocalPx).coerceAtLeast(0)
            val rect = Rect(0, desiredLocalTop, webView.width.coerceAtLeast(1), desiredLocalTop + 1)
            handled = webView.requestRectangleOnScreen(rect, true)
        }

        Log.d(
            LOG_TAG,
            "scrollTo native fallback: selector=${previewSelector(selector)} rawTargetCss=$rawTargetCss offsetCss=$topOffsetPx scale=$scale localPx=$targetLocalPx offsetLocalPx=$offsetLocalPx desiredTop=$desiredTopOnScreen actualTop=$elementTopOnScreen deltaY=$deltaY container=${scrollContainer?.javaClass?.simpleName ?: "none"} handled=$handled"
        )
    }

    private fun findAncestorScrollContainer(view: View): View? {
        var currentParent: ViewParent? = view.getParent()
        while (currentParent is View) {
            val parentView: View = currentParent
            if (parentView is NestedScrollView || parentView is ScrollView) {
                return parentView
            }
            currentParent = parentView.getParent()
        }
        return null
    }

    private fun extractDetailNumber(detail: String, key: String): Float? {
        val regex = Regex("""$key=([-+]?[0-9]*\.?[0-9]+)""")
        val value = regex.find(detail)?.groupValues?.getOrNull(1) ?: return null
        return value.toFloatOrNull()
    }

}
