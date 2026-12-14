package com.secondstreet.sample

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity

internal const val EXTRA_MODE = "mode"
internal const val EXTRA_HEIGHT_PERCENT = "heightPercent"
internal const val EXTRA_HEIGHT_DP = "heightDp"
internal const val EXTRA_TOP_OFFSET = "topOffset"
internal const val EXTRA_ACCENT = "accent"
internal const val EXTRA_BUTTON_COLOR = "buttonColor"
internal const val EXTRA_ICON = "icon"
internal const val EXTRA_LABEL = "label"
internal const val EXTRA_CUSTOM_URL = "customUrl"

internal const val MODE_FLOATING = "floating"
internal const val MODE_INLINE = "inline"
internal const val MODE_INLINE_FIXED = "inlineFixed"

class OptionsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = requireNotNull(intent.getStringExtra(EXTRA_PROMO_ID))
        val server = intent.getStringExtra(EXTRA_TEST_SERVER).orEmpty()
        val content = column()
        content.text("Promotion options", 26f)
        content.text("Promotion: $id\nServer: ${server.ifEmpty { "production" }}")
        content.text("Floating button", 20f)
        val heightPercent = content.field("Screen height (1–100%)", R.id.height_percent, "100", inputType = InputType.TYPE_CLASS_NUMBER)
        val accent = content.field("Accent color", R.id.accent, "#6200EE", hint = "#RRGGBB or #AARRGGBB")
        val icon = content.field("Floating button icon", R.id.icon, "🎁")
        val label = content.field("Floating button label", R.id.label, hint = "Optional")
        val buttonColor = content.field("Floating button color", R.id.button_color, hint = "Optional; defaults to accent")
        content.text("Inline", 20f)
        val heightDp = content.field("Inline height (dp; minimum 300 for fixed-height test)", R.id.height_dp, "400", inputType = InputType.TYPE_CLASS_NUMBER)
        content.text("Shared", 20f)
        val customUrl = content.field("Custom base URL", R.id.custom_url, hint = "Optional; overrides server for all modes")
        val topOffset = content.field(
            "Scroll top offset (px)", R.id.top_offset, "0",
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        )
        content.text("Choose a display mode", 20f)

        fun open(mode: String) {
            val percent = heightPercent.text.toString().toIntOrNull()
            if (percent == null || percent !in 1..100) {
                heightPercent.error = "Enter a number from 1 to 100"
                return
            }
            val height = heightDp.text.toString().toIntOrNull()
            if (height == null || height < 1) {
                heightDp.error = "Enter a positive height"
                return
            }
            if (mode == MODE_INLINE_FIXED && height < 300) {
                heightDp.error = "Use at least 300 dp for the fixed-height test"
                return
            }
            val offset = topOffset.text.toString().toFloatOrNull()
            if (offset == null || !offset.isFinite() || offset < 0f) {
                topOffset.error = "Enter a non-negative number"
                return
            }
            val accentColor = parseColor(accent, required = true) ?: return
            val buttonColorText = buttonColor.text.toString().trim()
            val floatingColor = if (buttonColorText.isEmpty()) null else parseColor(buttonColor, required = false) ?: return
            val url = customUrl.text.toString().trim()
            if (url.isNotEmpty()) {
                val uri = Uri.parse(url)
                if (uri.scheme !in listOf("https", "http") || uri.host.isNullOrBlank()) {
                    customUrl.error = "Enter a valid http or https base URL"
                    return
                }
            }
            startActivity(Intent(this, PreviewActivity::class.java).apply {
                putExtra(EXTRA_PROMO_ID, id)
                putExtra(EXTRA_TEST_SERVER, server)
                putExtra(EXTRA_MODE, mode)
                putExtra(EXTRA_HEIGHT_PERCENT, percent)
                putExtra(EXTRA_HEIGHT_DP, height)
                putExtra(EXTRA_TOP_OFFSET, offset)
                putExtra(EXTRA_ACCENT, accentColor)
                if (floatingColor != null) putExtra(EXTRA_BUTTON_COLOR, floatingColor)
                putExtra(EXTRA_ICON, icon.text.toString())
                putExtra(EXTRA_LABEL, label.text.toString().trim())
                putExtra(EXTRA_CUSTOM_URL, url)
            })
        }

        content.button("Floating button") { open(MODE_FLOATING) }
        content.button("Inline view") { open(MODE_INLINE) }
        content.text("Inline layout experiments", 20f)
        content.button("Fixed-height WebView with internal scrolling") { open(MODE_INLINE_FIXED) }
        setContentView(scrollContent(content))
    }

    private fun parseColor(field: EditText, required: Boolean): Int? {
        val value = field.text.toString().trim()
        if (!value.matches(Regex("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})"))) {
            field.error = if (required && value.isEmpty()) "Enter a color" else "Use #RRGGBB or #AARRGGBB"
            return null
        }
        return Color.parseColor(value)
    }
}
