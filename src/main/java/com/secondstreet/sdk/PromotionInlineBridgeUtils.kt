package com.secondstreet.sdk

import android.view.ViewGroup
import android.webkit.WebView
import org.json.JSONObject

internal object PromotionInlineBridgeUtils {

    data class ParsedBridgeMessage(
        val event: String,
        val data: JSONObject?,
        val map: Map<String, Any>?
    )

    fun parseBridgeMessage(message: String?): ParsedBridgeMessage? {
        if (message == null || message == "undefined") return null

        val json = JSONObject(message)
        val event = json.getString("event")
        val data = if (json.has("data")) json.getJSONObject("data") else null
        val map = data?.keys()?.asSequence()?.associateWith { key -> data.get(key) as Any }

        return ParsedBridgeMessage(event = event, data = data, map = map)
    }

    fun parseResizeCssHeight(data: JSONObject?): Float {
        if (data?.has("height") != true) return 0f

        val heightVal = data.get("height")
        return when (heightVal) {
            is Int -> heightVal.toFloat()
            is Double -> heightVal.toFloat()
            is String -> heightVal.toFloatOrNull() ?: 0f
            else -> 0f
        }
    }

    fun parseScrollBehavior(data: JSONObject?): String {
        val raw = data?.optString("behavior", "instant") ?: "instant"
        return if (raw.equals("smooth", ignoreCase = true)) "smooth" else "instant"
    }

    fun parseScrollSelector(data: JSONObject?): String? {
        val raw = data?.optString("selector", "") ?: ""
        val selector = raw.trim()
        return if (selector.isNotEmpty()) selector else null
    }

    fun parseScrollBlock(data: JSONObject?): String {
        val raw = data?.optString("block", "start") ?: "start"
        return when (raw.lowercase()) {
            "center" -> "center"
            "end" -> "end"
            "nearest" -> "nearest"
            else -> "start"
        }
    }

    fun parseScrollTopOffset(data: JSONObject?): Float {
        return parseScrollTopOffsetOrNull(data) ?: 0f
    }

    fun parseScrollTopOffsetOrNull(data: JSONObject?): Float? {
        if (data == null) return null

        // Keep this strict to avoid colliding with unrelated payload fields named "offset".
        val keys = listOf("additionalOffset", "topOffset")
        for (key in keys) {
            if (!data.has(key)) continue
            val value = data.get(key)
            val parsed = when (value) {
                is Int -> value.toFloat()
                is Double -> value.toFloat()
                is String -> value.toFloatOrNull() ?: 0f
                else -> 0f
            }
            return parsed.coerceAtLeast(0f)
        }

        return null
    }

    fun applyScrollToTop(
        view: WebView,
        behavior: String
    ) {
        val normalizedBehavior = if (behavior.equals("smooth", ignoreCase = true)) "smooth" else "auto"
        view.evaluateJavascript(
            """javascript:(function(){var behavior='$normalizedBehavior';try{window.scrollTo({top:0,left:0,behavior:behavior});}catch(e){window.scrollTo(0,0);}if(behavior==='auto'){var root=document.scrollingElement||document.documentElement||document.body;if(root&&typeof root.scrollTop==='number'){root.scrollTop=0;}}})();"""
        ) { }
    }

    fun applyScrollToSelector(
        view: WebView,
        selector: String,
        behavior: String,
        block: String,
        topOffsetPx: Float = 0f,
        onResult: ((Boolean, String?) -> Unit)? = null
    ) {
        val normalizedBehavior = if (behavior.equals("smooth", ignoreCase = true)) "smooth" else "auto"
        val safeSelector = JSONObject.quote(selector)
        val safeTopOffset = topOffsetPx.coerceAtLeast(0f)

        view.evaluateJavascript(
            """javascript:(function(){var s=$safeSelector;var beh='$normalizedBehavior';var topOffset=$safeTopOffset;var el=document.querySelector(s);if(!el){return 'err:no-element selector='+s;}function getScrollableParent(node){if(!node||node===document.body){return window;}var style=window.getComputedStyle(node);var overflow=(style.overflow||'')+(style.overflowY||'')+(style.overflowX||'');if(/auto|scroll/.test(overflow)&&node.scrollHeight>node.clientHeight){return node;}return getScrollableParent(node.parentElement);}function getWindowY(){return window.pageYOffset||document.documentElement.scrollTop||document.body.scrollTop||0;}var scrollParent=getScrollableParent(el.parentElement);var isWindow=scrollParent===window;var parentLabel=isWindow?'window':(scrollParent.id?('#'+scrollParent.id):scrollParent.tagName);var before=isWindow?getWindowY():scrollParent.scrollTop;var target=before;var rawTarget=before;var maxScroll=0;var canScroll=false;if(isWindow){var root=document.scrollingElement||document.documentElement||document.body;var viewportH=window.innerHeight||document.documentElement.clientHeight||0;maxScroll=Math.max(0,(root&&root.scrollHeight?root.scrollHeight:0)-viewportH);rawTarget=(el.getBoundingClientRect().top+getWindowY())-topOffset;target=Math.max(0,Math.min(rawTarget,maxScroll));canScroll=maxScroll>0;try{window.scrollTo({top:target,behavior:beh});}catch(e){window.scrollTo(0,target);}}else{maxScroll=Math.max(0,scrollParent.scrollHeight-scrollParent.clientHeight);var parentRect=scrollParent.getBoundingClientRect();var elRect=el.getBoundingClientRect();rawTarget=(scrollParent.scrollTop+(elRect.top-parentRect.top))-topOffset;target=Math.max(0,Math.min(rawTarget,maxScroll));canScroll=maxScroll>0;try{scrollParent.scrollTo({top:target,behavior:beh});}catch(e){scrollParent.scrollTop=target;}}var after=isWindow?getWindowY():scrollParent.scrollTop;var moved=Math.abs(after-before);var aligned=Math.abs(target-before)<=2;var status=(moved>0||aligned)?'ok':'err:no-move';return status+' parent='+parentLabel+' beh='+beh+' offset='+topOffset+' before='+before+' after='+after+' rawTarget='+rawTarget+' target='+target+' max='+maxScroll+' canScroll='+canScroll;})();"""
        ) { raw ->
            val detail = raw
                ?.trim()
                ?.trim('"')
                ?.replace("\\\"", "\"")

            val normalized = detail?.lowercase()
            val found = normalized == "true" || normalized?.startsWith("ok") == true
            onResult?.invoke(found, detail)
        }
    }

    fun toInlineHeightPx(cssHeight: Float, density: Float, minHeightPx: Int): Int {
        return (cssHeight * density).toInt().coerceAtLeast(minHeightPx)
    }

    fun applyInlineHeight(view: WebView, px: Int, onApplied: ((Int) -> Unit)? = null) {
        view.post {
            val existing = view.layoutParams
            if (existing != null) {
                existing.height = px
                view.layoutParams = existing
            } else {
                val newParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    px
                )
                view.layoutParams = newParams
            }
            view.requestLayout()
            onApplied?.invoke(px)
        }
    }

    fun sendResizeAck(view: WebView, appliedHeightPx: Int) {
        view.evaluateJavascript(
            """javascript:window.PromotionBridge && window.PromotionBridge.postMessage(JSON.stringify({event: 'resize:ack', data: {height: $appliedHeightPx}}))"""
        ) { }
    }
}
