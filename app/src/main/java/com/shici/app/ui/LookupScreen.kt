package com.shici.app.ui

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ScrollView
import android.widget.LinearLayout

/**
 * The daily-lookup page body, extracted from the Activity so the page can be assembled and reasoned
 * about on its own. It owns only presentation: the input draft, the "查询"/"清空" actions, the IME
 * search action and the hand-off button to the personal-entry page.
 *
 * Every submission goes through [onQuery]; this component never resolves a word, touches the
 * repository, records a query event or fakes a record. The Activity's existing `manualLookup`
 * pipeline (same gate, credential, revision and result-card rules) stays the single entry point.
 * [onTextChanged] mirrors ordinary edits so the Activity can keep its draft fields in sync without
 * re-rendering this page. Nothing is submitted while constructing or restoring the draft.
 *
 * @param initialText restored draft text (may be empty).
 * @param selectionStart restored selection start; negative or reversed values are clamped.
 * @param selectionEnd restored selection end; negative or reversed values are clamped.
 * @param onTextChanged called for every ordinary edit with the current text; never a query.
 * @param onQuery called by the "查询" button and by the keyboard search action.
 * @param onOpenPersonalEntry called by the "添加/补词" hand-off button.
 */
class LookupScreen(
    context: Context,
    initialText: String,
    selectionStart: Int,
    selectionEnd: Int,
    private val onTextChanged: (String) -> Unit,
    private val onQuery: (String) -> Unit,
    private val onOpenPersonalEntry: () -> Unit
) {
    /** A snapshot of the input draft. Selection is always a valid, forward range inside [text]. */
    data class Draft(val text: String, val selectionStart: Int, val selectionEnd: Int)

    /** The editable field; the Activity keeps this as its `lookupInputView` for draft capture. */
    val input: EditText

    /** The real input, clear and query area for the interactive guide. */
    val practiceArea: View

    // Inside the highlighted area, so a failed load can be retried without skipping the guide.
    val dictionaryStatusHost = context.column()

    /** Complete scrollable page body. No sidebar and no root padding; the host body supplies those. */
    val view: View

    init {
        val content = context.column()
        content.addView(context.text("查词", 28f, bold = true))
        content.space(12)

        // Order is deliberate: title, editor, primary query, then the recording rule. Everything explanatory is folded below.
        val card = context.column().apply {
            setPadding(context.dp(16), context.dp(16), context.dp(16), context.dp(16))
            background = context.shape(Paper.surface, border = true)
        }

        practiceArea = card

        input = context.inputField("输入英文单词", true)
        input.isSaveEnabled = false // The Activity owns exact draft persistence, not view state.
        // Restore the draft before the watcher is attached so restoring never looks like a user edit
        // and can never be mistaken for a query.
        input.setText(initialText)
        val (start, end) = clampSelection(initialText, selectionStart, selectionEnd)
        input.setSelection(start, end)
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH
        input.setOnEditorActionListener { _, actionId, event ->
            val imeSearch = actionId == EditorInfo.IME_ACTION_SEARCH
            val keyboardEnter = event != null &&
                event.keyCode == KeyEvent.KEYCODE_ENTER &&
                event.action == KeyEvent.ACTION_DOWN
            if (imeSearch || keyboardEnter) {
                submit()
                true
            } else {
                false
            }
        }
        val editor = context.row().apply {
            gravity = Gravity.CENTER_VERTICAL
            setAddStatesFromChildren(true)
            background = context.fieldBackground()
        }
        input.background = null
        input.typeface = android.graphics.Typeface.SERIF
        input.textSize = 19f
        input.setCompoundDrawablesRelative(context.paperIcon("LOOKUP"), null, null, null)
        input.compoundDrawablePadding = context.dp(8)
        editor.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        val clear = context.button("清空") {
            input.setText("")
            input.setSelection(0)
        }.apply {
            background = context.pressable()
            textSize = 14f
            contentDescription = "清空输入，不查询"
            visibility = if (initialText.isEmpty()) View.GONE else View.VISIBLE
        }
        editor.addView(clear, LinearLayout.LayoutParams(-2, -2))
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                clear.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                onTextChanged(s?.toString() ?: "")
            }

            override fun afterTextChanged(s: Editable?) {}
        })

        card.addView(editor, LinearLayout.LayoutParams(-1, -2))
        card.space(10)
        card.addView(context.button("查询", true) { submit() }, LinearLayout.LayoutParams(-1, -2))
        card.space(10)
        card.addView(context.text("查到的词会收入生词本。有多个候选时，选定后才收录。", 15f, Paper.secondary))
        card.addView(dictionaryStatusHost)
        content.addView(card)
        content.space(12)

        // Secondary maintenance stays a quiet entry, not another equally prominent form card.
        content.addView(context.column().apply {
            background = context.pressable(Paper.surface, 12, true)
            setPadding(context.dp(16), context.dp(10), context.dp(16), context.dp(10))
            addView(context.text("添加 / 补充词义", 16f, bold = true).apply {
                setCompoundDrawablesRelative(context.paperIcon("PERSONAL_ENTRY", 18, Paper.green), null,
                    context.paperIcon("NEXT", 18), null)
                compoundDrawablePadding = context.dp(8)
            })
            addView(context.text("只保存词义，不加入生词本。", 14f, Paper.secondary).apply {
                setPaddingRelative(context.dp(26), 0, 0, context.dp(4))
            })
            isFocusable = true
            setOnClickListener { onOpenPersonalEntry() }
        })
        content.space(12)

        // Full unknown-word / inflection / provenance / recording rules stay available but folded.
        content.addView(
            context.helpDisclosure("查词说明") {
                addView(context.text("手动查词不需要悬浮窗或屏幕捕获权限。点“查询”或按键盘搜索键才会查词。", 15f, Paper.secondary))
                addView(context.text("原词条与词形原型分别显示。未查到的词不生成释义，也不新增记录。", 15f, Paper.secondary))
                addView(context.text("可在结果卡补充或编辑词义，也可到“添加/补词”页修改。保存词义不增加查询次数，不加入生词本，也不计复习反馈。", 15f, Paper.secondary))
            }
        )

        view = ScrollView(context).apply {
            isFillViewport = true
            addView(content)
        }
    }

    /** Returns the current draft with a clamped, forward selection range. */
    fun capture(): Draft {
        val text = input.text.toString()
        val (start, end) = clampSelection(text, input.selectionStart, input.selectionEnd)
        return Draft(text, start, end)
    }

    private fun submit() {
        // Both the button and the keyboard action take the exact same path; no second gate is
        // introduced here. The Activity's original manualLookup performs validation and recording.
        onQuery(capture().text)
    }

    private fun clampSelection(text: String, start: Int, end: Int): Pair<Int, Int> {
        val length = text.length
        val first = start.coerceIn(0, length)
        val second = end.coerceIn(0, length)
        return minOf(first, second) to maxOf(first, second)
    }
}
