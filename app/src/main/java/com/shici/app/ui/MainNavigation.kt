package com.shici.app.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import com.shici.app.R

/** Presentation only. Route ids and every page-leave admission remain owned by the Activity. */
class MainNavigation(
    private val context: Context,
    private val wide: Boolean,
    private val items: List<Item>,
    private val settings: Item,
    selectedId: String,
    private val onSelect: (String) -> Unit
) {
    data class Item(val id: String, val label: String)

    private val buttons = LinkedHashMap<String, Button>()
    private var moreMenu: PopupMenu? = null
    private val primaryIds = listOf("LOOKUP", "VOCABULARY", "STUDY")
    private val moreId = "navigation_more"
    private val secondary get() = items.filter { it.id !in primaryIds } + settings
    val view: View = if (wide) wideView() else compactView()

    init { setSelected(selectedId) }

    /** No posted scrolling or deferred selection: a late navigation callback cannot select a tab. */
    fun setSelected(id: String) {
        retireMoreMenu()
        buttons.forEach { (buttonId, button) ->
            val selected = buttonId == id ||
                (buttonId == moreId && buttons[id] == null && secondary.any { it.id == id })
            button.background = context.pressable(if (selected) Paper.lightGreen else Paper.navigation, 10)
            button.setTextColor(if (selected) Paper.green else Paper.secondary)
            button.setTypeface(Typeface.DEFAULT, if (selected) Typeface.BOLD else Typeface.NORMAL)
            button.isSelected = selected
            button.compoundDrawables.filterNotNull().forEach { it.setTint(if (selected) Paper.green else Paper.secondary) }
            button.contentDescription = if (buttonId == moreId && selected)
                "更多，当前为${secondary.firstOrNull { it.id == id }?.label.orEmpty()}" else
                "${button.text}${if (selected) "，当前页面" else "，点按打开"}"
        }
    }

    private fun wideView(): View {
        val sidebar = context.column().apply {
            setPadding(context.dp(12), context.dp(20), context.dp(12), context.dp(12))
            setBackgroundColor(Paper.navigation)
            layoutParams = LinearLayout.LayoutParams(context.dp(184), -1)
        }
        val brand = context.row().apply { gravity = Gravity.CENTER_VERTICAL }
        brand.addView(ImageView(context).apply {
            setImageResource(R.mipmap.ic_launcher)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(context.dp(36), context.dp(36)).apply { marginEnd = context.dp(10) })
        brand.addView(context.text("拾词", 25f, Paper.ink, true))
        sidebar.addView(brand)
        sidebar.space(24)
        val main = context.column()
        primaryIds.mapNotNull { id -> items.firstOrNull { it.id == id } }.forEach {
            main.addView(navButton(it), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(6) })
        }
        items.firstOrNull { it.id == "TRANSLATION" }?.let {
            main.space(8)
            main.addView(navButton(it), LinearLayout.LayoutParams(-1, -2))
        }
        main.divider()
        main.addView(context.text("工具", 13f, Paper.secondary))
        items.filter { it.id !in primaryIds && it.id != "TRANSLATION" && it.id != "GUIDE" }.forEach {
            main.addView(navButton(it), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(4) })
        }
        sidebar.addView(ScrollView(context).apply { addView(main) }, LinearLayout.LayoutParams(-1, 0, 1f))
        sidebar.divider()
        items.firstOrNull { it.id == "GUIDE" }?.let {
            sidebar.addView(navButton(it), LinearLayout.LayoutParams(-1, -2))
        }
        // Help is secondary; settings remains a separate, always-mounted lower-left entry.
        sidebar.addView(navButton(settings), LinearLayout.LayoutParams(-1, -2))
        return sidebar
    }

    private fun compactView(): View = context.row().apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(4), context.dp(6), context.dp(4), context.dp(6))
        setBackgroundColor(Paper.navigation)
        primaryIds.mapNotNull { id -> items.firstOrNull { it.id == id } }.forEach {
            val compactItem = if (it.id == "LOOKUP") it.copy(label = "划词") else it
            addView(navButton(compactItem), LinearLayout.LayoutParams(0, -2, 1f))
        }
        // Exactly four fixed entries. Every other original route, including settings, is here.
        addView(moreButton(secondary), LinearLayout.LayoutParams(0, -2, 1f))
    }

    /** The real navigation button; used only by explicit interactive practice. */
    fun practiceTarget(id: String): View? = buttons[id]

    private fun retireMoreMenu() {
        val retired = moreMenu
        moreMenu = null // Retire the callback identity before dismiss can deliver anything.
        retired?.dismiss()
    }

    private fun moreButton(destinations: List<Item>): Button = navButton(Item(moreId, "更多")).apply {
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { retireMoreMenu() }
        })
        setOnClickListener { anchor ->
            retireMoreMenu()
            if (!anchor.isAttachedToWindow) return@setOnClickListener
            val chooser = PopupMenu(context, anchor)
            moreMenu = chooser
            destinations.forEachIndexed { index, item -> chooser.menu.add(0, index, index, item.label) }
            chooser.setOnDismissListener { dismissed ->
                if (moreMenu === dismissed) moreMenu = null
            }
            chooser.setOnMenuItemClickListener { choice ->
                if (moreMenu !== chooser || !anchor.isAttachedToWindow) {
                    false
                } else {
                    val destination = destinations.getOrNull(choice.itemId)
                    retireMoreMenu()
                    if (destination != null) onSelect(destination.id)
                    destination != null
                }
            }
            chooser.show()
        }
    }

    private fun navButton(item: Item): Button = context.button(item.label) { onSelect(item.id) }.apply {
        textSize = if (wide) 15f else 13f
        minWidth = 0; minimumWidth = 0
        minHeight = context.dp(52)
        gravity = if (wide) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
        setPadding(context.dp(if (wide) 10 else 2), context.dp(8), context.dp(if (wide) 10 else 2), context.dp(8))
        val icon = context.paperIcon(item.id, 22)
        compoundDrawablePadding = context.dp(if (wide) 10 else 4)
        if (wide) setCompoundDrawables(icon, null, null, null) else setCompoundDrawables(null, icon, null, null)
        buttons[item.id] = this
    }
}
