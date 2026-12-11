package com.secondstreet.sample

import android.content.Context
import android.graphics.Color
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

internal fun Context.column(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(20), dp(20), dp(20), dp(20))
    layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )
}

internal fun Context.scrollContent(column: LinearLayout): ScrollView = ScrollView(this).apply {
    isFillViewport = true
    addView(column)
}

internal fun LinearLayout.text(text: String, size: Float = 16f): TextView =
    TextView(context).also {
        it.text = text
        it.textSize = size
        it.setTextColor(Color.DKGRAY)
        it.setPadding(0, context.dp(8), 0, context.dp(8))
        addView(it)
    }

internal fun LinearLayout.field(
    label: String,
    id: Int,
    default: String = "",
    hint: String = "",
    inputType: Int = InputType.TYPE_CLASS_TEXT
): EditText {
    text(label, 14f)
    return EditText(context).also {
        it.id = id
        it.setSingleLine(true)
        it.inputType = inputType
        it.hint = hint
        it.setText(default)
        addView(it, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
    }
}

internal fun LinearLayout.button(label: String, onClick: () -> Unit): Button =
    Button(context).also {
        it.text = label
        it.setOnClickListener { onClick() }
        addView(it)
    }
