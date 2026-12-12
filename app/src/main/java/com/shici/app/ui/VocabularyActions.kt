package com.shici.app.ui

import android.content.Context
import android.widget.Button
import android.widget.TextView

/**
 * Pure-UI remove entry shared by the vocabulary list and the word detail. It only renders a clearly
 * labelled "remove learning records" button plus the short scope explanation; it never shows a
 * dialog, never reads/writes the database, never takes a deletion credential and never installs an
 * `OnDismissListener`/owner. The caller's [onClick] is invoked as-is, and the caller keeps full
 * ownership of the existing [DeleteScopeDialog]/`openDeleteScope` flow (including its per-detail
 * busy/stale/admission checks and the second dangerous confirmation).
 *
 * The detail keeps [DetailSection.removeButton] visible and its full [DetailSection.scopeHint]
 * in the disclosure. The row menu goes through the same exact-key scope chooser.
 *
 * The remove entry deliberately does not offer "clear all vocabulary" or batch deletion.
 */
object VocabularyActions {

    /** Compact row label; the list-level hint carries the short scope summary. */
    const val LIST_LABEL = "移除…"

    /** Primary detail entry. The scope chooser explains the two scopes after the tap. */
    const val DETAIL_LABEL = "从生词本移除…"

    /**
     * Full scope text used by the detail entry: which scopes exist and what full-history deletion
     * really removes, without presenting full deletion as "only the newly added record".
     */
    const val SCOPE_HINT =
        "先选择范围：只撤销最近一次查询，或删除该词的全部学习记录（整词删除需再次确认）。" +
            "整词删除会移除全部查询（含已撤销）、笔记、掌握状态、复习记录与收藏；" +
            "个人补词、原始词库、其他生词与已导出的 PDF 不受影响。"

    /**
     * One short list-level sentence. The chooser after the tap still explains both scopes, so the
     * list does not repeat the full SCOPE_HINT in every row.
     */
    const val LIST_SCOPE_HINT =
        "移除前先选范围：只撤销最近一次查询，或整词删除（需再次确认）。"

    /**
     * Compact list-row button. The caller adds it to the row and supplies the exact existing flow in
     * [onClick]; the returned button can be enabled/disabled by the caller.
     */
    fun listRemoveButton(context: Context, headword: String, onClick: () -> Unit): Button =
        Button(context).apply {
            text = LIST_LABEL
            textSize = 14f
            isAllCaps = false
            minWidth = context.dp(56)
            minHeight = context.dp(48)
            setTextColor(Paper.error)
            background = context.shape(Paper.lightGreen, 8)
            setPadding(context.dp(8), context.dp(4), context.dp(8), context.dp(4))
            contentDescription = "从生词本移除 $headword 的学习记录，点按选择范围"
            setOnClickListener { onClick() }
        }

    /** One short scope sentence for the list header; the full text stays in the detail entry. */
    fun listScopeHint(context: Context): TextView =
        context.text(LIST_SCOPE_HINT, 14f, Paper.secondary)

    /** The host places the active control and its reference text separately. */
    class DetailSection internal constructor(
        val removeButton: Button,
        val scopeHint: TextView
    )

    fun detailSection(context: Context, headword: String, onClick: () -> Unit): DetailSection {
        val removeButton = context.button(DETAIL_LABEL) { onClick() }.apply {
            setTextColor(Paper.error)
            contentDescription = "从生词本移除 $headword 的学习记录。$SCOPE_HINT"
        }
        val scopeHint = context.text(SCOPE_HINT, 13f, Paper.secondary)
        return DetailSection(removeButton, scopeHint)
    }
}
