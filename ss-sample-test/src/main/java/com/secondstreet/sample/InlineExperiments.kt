package com.secondstreet.sample

import android.content.Context
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import com.secondstreet.sdk.PromotionKit
import com.secondstreet.sdk.PromotionListener

internal class FixedHeightViewport(context: Context, private val heightPx: Int) : FrameLayout(context) {
    init {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val child = getChildAt(0)
        if (child != null && child.layoutParams.height != heightPx) {
            child.layoutParams.height = heightPx
        }
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(heightPx, MeasureSpec.EXACTLY))
    }
}

internal fun createFixedHeightViewport(
    context: Context,
    promoId: String,
    testServer: String?,
    heightDp: Int,
    customUrl: String?,
    topOffset: Float,
    listener: PromotionListener
): ViewGroup {
    val heightPx = context.dp(heightDp)
    val viewport = FixedHeightViewport(context, heightPx)
    val webView = PromotionKit.inline(context, promoId, testServer, heightDp, customUrl, topOffset, listener)
    webView.setOnTouchListener { view, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                view.parent.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                view.parent.requestDisallowInterceptTouchEvent(false)
        }
        false
    }
    viewport.addView(webView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx))
    return viewport
}
