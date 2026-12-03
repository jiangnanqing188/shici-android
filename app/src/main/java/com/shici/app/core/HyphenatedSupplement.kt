package com.shici.app.core

import java.io.InputStream
import java.io.InputStreamReader

/** Built-in reading vocabulary, separate from both ECDICT and personal entries. */
internal class HyphenatedSupplement(
    private val primary: DictionaryStore,
    private val entries: Map<String, DictionaryEntry>
) : DictionaryStore by primary {
    // The bundled keys are chosen from gaps in the pinned primary asset.
    override val entryCount: Int get() = primary.entryCount + entries.size

    override fun entry(normalizedKey: String): DictionaryEntry? =
        primary.entry(normalizedKey) ?: entries[normalizedKey]

    companion object {
        const val ASSET = "dictionary/common-hyphenated.tsv"
        const val SOURCE = "拾词内置补充词库"
        const val VERSION = "2026.12.03"
        const val NOTICE = "常用连字符词补充；例句与译文用于阅读参考，不代表考试大纲。"
        private val headword = Regex("[a-z]+(?:-[a-z]+)+")

        fun load(input: InputStream): Map<String, DictionaryEntry> =
            InputStreamReader(input, Charsets.UTF_8.newDecoder()).buffered().useLines { lines ->
                buildMap {
                    lines.forEachIndexed { index, line ->
                        val fields = line.split('\t')
                        require(fields.size == 5 && fields.none(String::isBlank) && headword.matches(fields[0])) {
                            "内置补充词库第 ${index + 1} 行格式无效"
                        }
                        val (key, pos, definition, example, translation) = fields
                        val entry = DictionaryEntry(key, pos, "$definition\n\n例：$example\n$translation", SOURCE, VERSION)
                        require(put(key, entry) == null) { "内置补充词库存在重复词头：$key" }
                    }
                    require(isNotEmpty()) { "内置补充词库为空" }
                }
            }
    }
}
