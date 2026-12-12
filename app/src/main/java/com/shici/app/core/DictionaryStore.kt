package com.shici.app.core

import java.text.Normalizer
import java.util.Locale

/** Exact lookup and one-hop, source-declared word forms. Never stores learning data. */
interface DictionaryStore {
    val entryCount: Int
    val aliasCount: Int
    fun entry(normalizedKey: String): DictionaryEntry?
    fun lemmas(normalizedForm: String): List<String> = emptyList()
}

object DictionaryKeys {
    private const val OUTER_PUNCTUATION = " \"'“”()[]{}<>,;:!?«»"

    /** Shared by lookup and deletion checks. Strip at most one sentence stop, never internal dots. */
    fun lookupKeys(raw: String): List<String> {
        val form = normalize(raw) ?: return emptyList()
        val bare = form.trim { it in OUTER_PUNCTUATION }
        if (!bare.endsWith('.')) return if (bare == form) listOf(form) else listOf(form, bare)

        val withoutStop = bare.dropLast(1)
        val word = withoutStop.trimEnd { it in OUTER_PUNCTUATION }
        // (apple). exposes a closing bracket after the stop; try (apple), never apple).
        // In (U.S.) the dot is inside the brackets, so try `u.s.` before `u.s`.
        val intermediate = if (word == withoutStop) bare else form.removeSuffix(".").trimEnd()
        return listOf(form, intermediate, word).distinct()
    }

    fun normalize(raw: String): String? {
        val value = Normalizer.normalize(raw, Normalizer.Form.NFC).lowercase(Locale.ROOT)
            .replace('’', '\'').replace('‘', '\'').replace(Regex("[\\s\\p{Z}]+"), " ").trim()
        return value.takeIf { it.isNotEmpty() && it.length <= 256 && it.any(Char::isLetter) &&
            it.none { c -> Character.getType(c) in listOf(Character.CONTROL.toInt(),
                Character.FORMAT.toInt(), Character.SURROGATE.toInt(), Character.PRIVATE_USE.toInt(),
                Character.UNASSIGNED.toInt()) } }
    }
}

object EcdictInfo {
    const val NO_CHINESE = "中文释义未提供"
    const val NO_MEANING = "原词库未提供释义"
    const val SOURCE = "ECDICT · skywind3000/ECDICT"
    const val VERSION = "bc015ed2e24a7abef49fc6dbbb7fe32c1dadaf8b"
    const val NOTICE = "完整 ECDICT 大词库；释义与词形关系未逐条核对，不代表官方考试大纲。"
}
