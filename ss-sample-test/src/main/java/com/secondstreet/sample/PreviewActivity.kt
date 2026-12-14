package com.secondstreet.sample

import android.os.Bundle
import android.text.method.ScrollingMovementMethod
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.secondstreet.sdk.PromotionConfig
import com.secondstreet.sdk.PromotionError
import com.secondstreet.sdk.PromotionKit
import com.secondstreet.sdk.PromotionListener
import com.secondstreet.sdk.PromotionMode

class PreviewActivity : AppCompatActivity() {
    private lateinit var events: TextView
    private var inlineView: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val promoId = requireNotNull(intent.getStringExtra(EXTRA_PROMO_ID))
        val testServer = intent.getStringExtra(EXTRA_TEST_SERVER)?.takeIf { it.isNotBlank() }
        val mode = requireNotNull(intent.getStringExtra(EXTRA_MODE))
        val heightPercent = intent.getIntExtra(EXTRA_HEIGHT_PERCENT, 100)
        val heightDp = intent.getIntExtra(EXTRA_HEIGHT_DP, 400)
        val topOffset = intent.getFloatExtra(EXTRA_TOP_OFFSET, 0f)
        val customUrl = intent.getStringExtra(EXTRA_CUSTOM_URL)?.takeIf { it.isNotBlank() }
        val buttonColor = if (intent.hasExtra(EXTRA_BUTTON_COLOR)) intent.getIntExtra(EXTRA_BUTTON_COLOR, 0) else null
        val config = PromotionConfig(
            promoId = promoId,
            testServer = testServer,
            mode = if (mode == MODE_FLOATING) PromotionMode.FloatingButton(
                icon = intent.getStringExtra(EXTRA_ICON).orEmpty(),
                label = intent.getStringExtra(EXTRA_LABEL)?.takeIf { it.isNotBlank() },
                buttonColor = buttonColor
            ) else PromotionMode.Direct,
            heightPercent = heightPercent,
            topOffset = topOffset,
            accentColor = intent.getIntExtra(EXTRA_ACCENT, 0),
            customUrl = customUrl
        )

        val content = column().apply {
            setPadding(0, paddingTop, 0, paddingBottom)
        }
        content.text("Promotion preview", 26f)
        content.text("ID: $promoId\nMode: ${modeLabel(mode)}")
        val status = content.text("", 14f)
        content.text("Events", 20f)
        events = content.text(savedInstanceState?.getString("events") ?: "Waiting for events...", 14f)
        events.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(160)
        )
        events.movementMethod = ScrollingMovementMethod()
        events.isVerticalScrollBarEnabled = true
        val isInline = mode == MODE_INLINE || mode == MODE_INLINE_FIXED
        if (isInline) {
            val nativeContent = column().apply {
                minimumHeight = dp(800)
            }
            nativeContent.text("Sample app content", 24f)
            nativeContent.text(
                "This content is rendered by the Android app, before the embedded promotion. " +
                    "Scroll down to reach the promotion and test how it behaves within the page."
            )
            nativeContent.text("Discover", 20f)
            nativeContent.text(
                "Explore stories, updates, and offers in this example page. " +
                    "The promotion below is embedded alongside this native content."
            )
            nativeContent.text("Featured", 20f)
            nativeContent.text(
                "Keep scrolling to test the transition between the app's content and the promotion, " +
                    "including scrolling within the promotion itself."
            )
            content.addView(nativeContent)
            content.text("Embedded promotion", 20f)
        }
        val promotionContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        content.addView(promotionContainer)
        if (isInline) {
            content.text("More app content", 20f)
            content.text("This native content appears after the embedded promotion.")
        }
        setContentView(scrollContent(content))

        val listener = object : PromotionListener {
            override fun onLoad(promoId: String) = logEvent("onLoad: $promoId")
            override fun onComplete(promoId: String, reward: Map<String, Any>?) =
                logEvent("onComplete: $promoId\nreward: $reward")
            override fun onClose(promoId: String) = logEvent("onClose: $promoId")
            override fun onError(promoId: String, error: PromotionError) =
                logEvent("onError: $promoId\n${error.javaClass.simpleName}: ${error.message}")
            override fun onEvent(promoId: String, eventName: String, data: Map<String, Any>?) =
                logEvent("onEvent: $eventName\n$data")
        }

        when (mode) {
            MODE_FLOATING -> {
                status.text = "Tap the floating button at the bottom right."
                PromotionKit.attach(this, config, listener)
            }
            MODE_INLINE -> {
                status.text = "Inline promotion with SDK loading indicator."
                inlineView = PromotionKit.inline(this, promoId, testServer, heightDp, customUrl, topOffset, listener)
                promotionContainer.addView(inlineView)
            }
            MODE_INLINE_FIXED -> {
                status.text = "Experimental fixed-height viewport. Swipe inside the promotion to scroll it; swipe outside to scroll the page."
                inlineView = createFixedHeightViewport(this, promoId, testServer, heightDp, customUrl, topOffset, listener)
                promotionContainer.addView(inlineView)
            }
            else -> error("Unknown preview mode: $mode")
        }
    }

    private fun modeLabel(mode: String): String = when (mode) {
        MODE_FLOATING -> "Floating button"
        MODE_INLINE -> "Inline view"
        MODE_INLINE_FIXED -> "Fixed-height WebView (experiment)"
        else -> mode
    }

    private fun logEvent(message: String) {
        val previous = events.text.toString()
        events.text = if (previous == "Waiting for events...") message else "$message\n\n$previous"
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("events", events.text.toString())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        inlineView?.let { destroyWebViews(it) }
        super.onDestroy()
    }

    private fun destroyWebViews(view: View) {
        if (view is WebView) {
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        } else if (view is ViewGroup) {
            for (index in view.childCount - 1 downTo 0) {
                destroyWebViews(view.getChildAt(index))
            }
        }
    }
}
