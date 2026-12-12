package com.shici.app.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.widget.*

object Paper {
    val background = Color.rgb(246, 245, 240)
    val surface = Color.WHITE
    val navigation = Color.rgb(250, 250, 246)
    val field = Color.rgb(249, 251, 248)
    val warningSurface = Color.rgb(252, 246, 232)
    val errorSurface = Color.rgb(253, 241, 237)
    val ink = Color.rgb(36, 47, 44)
    val secondary = Color.rgb(88, 105, 97)
    val green = Color.rgb(39, 101, 82)
    val lightGreen = Color.rgb(231, 240, 235)
    val line = Color.rgb(223, 228, 220)
    val warning = Color.rgb(138, 89, 35)
    val error = Color.rgb(173, 62, 54)
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
fun Context.text(value: String, size: Float = 16f, color: Int = Paper.ink, bold: Boolean = false): TextView =
    TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
    }
fun Context.column(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
fun Context.row(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
fun Context.shape(color: Int, radius: Int = 16, border: Boolean = false) = GradientDrawable().apply {
    setColor(color); cornerRadius = dp(radius).toFloat()
    if (border) setStroke(dp(1), Paper.line)
}

internal fun Context.pressable(color: Int = Color.TRANSPARENT, radius: Int = 10, border: Boolean = false) =
    RippleDrawable(ColorStateList.valueOf(if (color == Paper.green) 0x40FFFFFF else 0x30276552),
        shape(color, radius, border), shape(Color.WHITE, radius))

internal fun Context.fieldBackground() = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_focused), shape(Paper.surface, 10).apply {
        setStroke(dp(2), Paper.green)
    })
    addState(intArrayOf(), shape(Paper.field, 10, true))
}

internal fun Context.headword(value: String, size: Float) = text(value, size, Paper.ink).apply {
    setTypeface(Typeface.SERIF, Typeface.BOLD)
}

fun Context.button(label: String, primary: Boolean = false, action: () -> Unit): Button = Button(this).apply {
    text = label; textSize = 16f; isAllCaps = false; minHeight = dp(48)
    minWidth = dp(48); minimumWidth = dp(48)
    stateListAnimator = null; elevation = 0f; backgroundTintList = null
    setTextColor(ColorStateList(
        arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
        intArrayOf(if (primary) 0x99FFFFFF.toInt() else 0x99276552.toInt(), if (primary) Color.WHITE else Paper.green)
    ))
    background = pressable(if (primary) Paper.green else Paper.surface, border = !primary)
    setPadding(dp(12), dp(8), dp(12), dp(8))
    setOnClickListener { action() }
}
fun LinearLayout.space(height: Int = 16) { addView(View(context), LinearLayout.LayoutParams(1, context.dp(height))) }
fun LinearLayout.divider(spacing: Int = 12) { addView(View(context).apply { setBackgroundColor(Paper.line) },
    LinearLayout.LayoutParams(-1, context.dp(1)).apply { topMargin = context.dp(spacing); bottomMargin = context.dp(spacing) }) }

fun Context.badge(label: String): TextView = text(label, 16f, Paper.green).apply {
    setPadding(dp(12), dp(4), dp(12), dp(4)); background = shape(Paper.lightGreen, 8)
}
fun Context.inputField(hintText: String, singleLine: Boolean = false): EditText = EditText(this).apply {
    hint = hintText; textSize = 16f; setTextColor(Paper.ink); setHintTextColor(Paper.secondary)
    setSingleLine(singleLine); minHeight = dp(48)
    background = fieldBackground()
    setPadding(dp(12), dp(12), dp(12), dp(12))
}
fun Context.pair(first: View, second: View, horizontal: Boolean, gap: Int = 16): LinearLayout =
    (if (horizontal) row() else column()).apply {
        addView(first, if (horizontal) LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(gap) }
            else LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(gap) })
        addView(second, if (horizontal) LinearLayout.LayoutParams(0, -2, 1f) else LinearLayout.LayoutParams(-1, -2))
    }

/**
 * Explicit, small thresholds shared by the phone-adaptation screens.
 *
 * They only answer "does this dense horizontal row still fit readably?" and never change a page, a
 * callback, a selection or any stored state. Layout at or above these thresholds is unchanged.
 */
object PaperLayout {
    /** Windows narrower than this are phone-width portraits (320/360/393/412dp are typical). */
    const val COMPACT_MAX_WIDTH_DP = 600

    /** At or above this user font scale, a dense row is stacked even in a wide window. */
    const val LARGE_FONT_SCALE = 1.3f
}

/** True when [widthDp] is a phone-width window instead of the 216dp sidebar window. */
fun Context.compactWidth(widthDp: Int = resources.configuration.screenWidthDp): Boolean =
    widthDp < PaperLayout.COMPACT_MAX_WIDTH_DP

/**
 * True when a dense row (a label plus several buttons, or several actions side by side) has to
 * become a stacked or vertical layout: a phone-width window, or enlarged text that would squeeze
 * every label at any width. No font is shrunk and no content is hidden by this decision.
 */
fun Context.stackedActions(widthDp: Int = resources.configuration.screenWidthDp): Boolean =
    compactWidth(widthDp) || resources.configuration.fontScale >= PaperLayout.LARGE_FONT_SCALE

/**
 * Collapsed, purely presentational help block.
 *
 * The returned vertical container shows a >=48dp toggle followed by [buildContent]'s static views,
 * which start GONE. Tapping the toggle only flips visibility and the arrow/state description; it
 * never starts capture, opens a permission page, queries, downloads or writes anything. The host is
 * responsible for keeping inputs, primary actions, live status and required consent outside this
 * helper. No fixed height is set, so long text wraps and the block grows with the font scale.
 *
 * [buildContent] runs synchronously during construction with the hidden body as receiver, so it may
 * only add static views; it must not depend on an Activity or start asynchronous work.
 */
fun Context.helpDisclosure(title: String, buildContent: LinearLayout.() -> Unit): View {
    val container = column().apply { background = shape(Paper.surface, 12, true) }
    val body = column().apply {
        visibility = View.GONE
        setPadding(dp(16), 0, dp(16), dp(12))
    }
    body.buildContent()
    val toggle = button(title) {}.apply {
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setTextColor(Paper.ink)
        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        background = pressable(radius = 12)
        setPadding(dp(14), dp(10), dp(14), dp(10))
        compoundDrawablePadding = dp(8)
        fun showExpanded(expanded: Boolean) {
            body.visibility = if (expanded) View.VISIBLE else View.GONE
            setCompoundDrawablesRelative(paperIcon("GUIDE", 18, Paper.green), null,
                paperIcon(if (expanded) "UP" else "DOWN", 18), null)
            contentDescription = "$title，当前${if (expanded) "已展开，点按收起" else "已收起，点按展开"}"
        }
        showExpanded(false)
        setOnClickListener { showExpanded(body.visibility != View.VISIBLE) }
    }

    container.addView(toggle, LinearLayout.LayoutParams(-1, -2))
    container.addView(body, LinearLayout.LayoutParams(-1, -2))
    return container
}
