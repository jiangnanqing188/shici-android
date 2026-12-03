package com.shici.app.capture

import com.shici.app.core.DictionaryKeys
import com.shici.app.core.HighlighterGeometry
import com.shici.app.core.HighlighterWord
import com.shici.app.core.RawKajwebDictionary

internal const val SELECTION_HYPHENS = "‐‑－-" // ASCII hyphen last for character classes.
internal fun isSelectionHyphen(char: Char): Boolean = char in SELECTION_HYPHENS

internal object SelectionTextRoute {
    private const val WORD = "[\\p{IsLatin}\\p{M}]+(?:['’‘-][\\p{IsLatin}\\p{M}]+)*"
    private val word = Regex(WORD)
    private val fragment = Regex("-?$WORD-?")
    private val shortWordSequence = Regex("$WORD(?:(?:\\h|\\R)+$WORD){1,3}")
    private val hasLineBreak = Regex("\\R")
    private val subjects = setOf("i", "you", "he", "she", "it", "we", "they", "there")
    private val finiteVerb = setOf("am", "is", "are", "was", "were", "be", "been", "has", "have", "had",
        "do", "does", "did", "can", "could", "will", "would", "shall", "should", "may", "might", "must",
        "isn't", "aren't", "wasn't", "weren't", "don't", "doesn't", "didn't", "can't", "couldn't", "won't",
        "wouldn't", "shouldn't", "haven't", "hasn't")

    private val imperative = setOf("go", "come", "look", "stop", "wait", "take", "sit", "stand", "keep", "let")

    data class Candidate(val single: String?, val phrase: String?, val choices: List<String>, val sentence: Boolean)

    fun lookupText(text: String): String = buildString(text.length) {
        text.forEach { append(if (isSelectionHyphen(it)) '-' else it) }
    }

    /** One whole word from an explicit choice, independent of its original label or raw spelling. */
    fun explicitWordForm(raw: String): String? = RawKajwebDictionary.normalize(lookupText(raw))
        ?.takeIf { key -> key.none(Char::isWhitespace) && RecognitionFeedback.hasLatinLetter(key) }

    // These are the exact lookup's normalized and punctuation fallback keys. A deletion that
    // has already landed before the worker starts must still invalidate a miss/translation.
    fun lookupKeys(text: String): List<String> {
        val form = DictionaryKeys.normalize(text) ?: return emptyList()
        val bare = form.trim { it in " \"'“”()[]{}<>,;:!?«»" }
        return listOf(form, bare, bare.removeSuffix(".").trimEnd()).filter(String::isNotEmpty).distinct()
    }

    // A preceding period alone could belong to an abbreviation. Don't guess that it starts a
    // new sentence; question/exclamation marks are stronger boundary evidence.
    fun isClearPriorStop(char: Char?): Boolean = char == '!' || char == '?'

    fun classify(selected: List<HighlighterWord>, ocrOrder: Map<HighlighterWord, Int>?,
                 directContinuous: Boolean, directSentenceStop: Boolean, sourceSentenceStart: Boolean): Candidate {
        val units = if (ocrOrder == null) selected else joinOcr(selected, ocrOrder)
        val text = lookupText(HighlighterGeometry.selectedText(units))
        val oneLine = units.firstOrNull()?.let { first -> units.all { it.lineIndex == first.lineIndex } } == true &&
            !hasLineBreak.containsMatchIn(text)
        val trimmed = text.trim()
        val withoutStop = trimmed.trimEnd { it in ".,;:!?" }.trimEnd()
        val tokens = word.findAll(text).map { it.value }.toList()
        val single = if (oneLine && units.size == 1 && tokens.isNotEmpty() &&
            tokens.all(RecognitionFeedback::hasLatinLetter)) {
            // Retain the old single-word path (including dotted headwords), but don't let an OCR
            // element containing spaces evade the full-phrase probe. Keep a compound's miss key
            // clean so that the existing single-headword supplement editor can still accept it.
            if ('-' in withoutStop && word.matches(withoutStop)) withoutStop
            else trimmed.takeIf { value -> RawKajwebDictionary.normalize(value)?.none(Char::isWhitespace) == true }
        } else null
        val continuous = if (ocrOrder == null) directContinuous else
            selected.zipWithNext().all { (a, b) -> a.lineIndex != b.lineIndex || consecutive(a, b, ocrOrder) }
        val completeShortText = continuous && shortWordSequence.matches(withoutStop) &&
            tokens.all(RecognitionFeedback::hasLatinLetter)
        val shortPhrase = withoutStop.takeIf { oneLine && completeShortText }
        val choices = units.flatMap { unit ->
            val original = unit.text.trim()
            val normalized = lookupText(original)
            val compact = RawKajwebDictionary.normalize(normalized)
            if (compact != null && compact.none(Char::isWhitespace)) listOf(original)
            else word.findAll(normalized).map { original.substring(it.range) }.toList()
        }.filter(RecognitionFeedback::hasLatinLetter).distinct()
        return Candidate(single, shortPhrase, choices,
            isSentence(text, tokens, directSentenceStop, completeShortText && sourceSentenceStart))
    }

    private fun isSentence(text: String, tokens: List<String>, directSentenceStop: Boolean,
                           completeShortTextAtSourceStart: Boolean): Boolean {
        if (tokens.size < 2 || text.count { it.isLetter() } > 2 * text.count { it in 'A'..'Z' || it in 'a'..'z' }) return false
        // The old multi-element rule treated names and fragments as sentences. Keep the normal
        // long English sentence path and require a positive clue for a short unlisted selection.
        if (tokens.size >= 5) return true
        val lower = tokens.map { it.lowercase().replace('’', '\'').replace('‘', '\'') }
        val sentenceStop = directSentenceStop || text.trimEnd().lastOrNull() in listOf('.', '!', '?')
        // A terminal stop alone is useful only if the original source also proves the start.
        // A selected tail can still be looked up exactly, but isn't automatically translated here.
        if (sentenceStop && completeShortTextAtSourceStart) return true
        val first = lower.first()
        return first.substringBefore('\'') in subjects ||
            lower.drop(1).any { it in finiteVerb } ||
            (first in finiteVerb && lower[1] in subjects) ||
            (sentenceStop && (first in imperative || lower.drop(1).any { it.length >= 5 && it.endsWith("ed") })) ||
            (first == "please" && (lower.size >= 3 || sentenceStop))
    }

    private fun consecutive(a: HighlighterWord, b: HighlighterWord,
                            order: Map<HighlighterWord, Int>): Boolean =
        a.lineIndex == b.lineIndex && order[a]?.let { order[b] == it + 1 } == true

    /** Only selected, consecutive OCR boxes can contribute; the untouched units supply the raw UI text. */
    private fun joinOcr(selected: List<HighlighterWord>, order: Map<HighlighterWord, Int>): List<HighlighterWord> {
        if (selected.size < 2) return selected
        return buildList {
            var index = 0
            while (index < selected.size) {
                val first = selected[index]
                var spelling = first.text.trim()
                while (index + 1 < selected.size) {
                    val left = selected[index]
                    val next = selected[index + 1]
                    val connector = next.takeIf { it.text.trim().singleOrNull()?.let(::isSelectionHyphen) == true }
                    val right = if (connector == null) next else selected.getOrNull(index + 2) ?: break
                    val a = lookupText(spelling)
                    val b = lookupText(right.text.trim()).trimEnd { it in ".,;:!?" }
                    if (!fragment.matches(a) || !fragment.matches(b) || a.startsWith('-') || b == "-") break
                    val ends = a.endsWith('-')
                    val starts = b.startsWith('-')
                    if ((if (ends) 1 else 0) + (if (starts) 1 else 0) + (if (connector != null) 1 else 0) != 1) break
                    if (!consecutive(left, next, order) || (connector != null && !consecutive(connector, right, order)) ||
                        !nearLetters(left, right, connector)) break
                    spelling += (connector?.text?.trim() ?: "") + right.text.trim()
                    index += if (connector == null) 1 else 2
                }
                add(first.copy(text = spelling))
                index++
            }
        }
    }

    private fun nearLetters(left: HighlighterWord, right: HighlighterWord, connector: HighlighterWord?): Boolean {
        val a = left.bounds
        val b = right.bounds
        val height = minOf(a.bottom - a.top, b.bottom - b.top)
        val top = maxOf(a.top, b.top)
        val bottom = minOf(a.bottom, b.bottom)
        if (!(height > 0 && bottom - top >= height * 0.55f && b.left > a.left)) return false
        val gap = height * 0.18f
        if (connector == null) return b.left - a.right in -gap..gap
        val dash = connector.bounds
        return (dash.top + dash.bottom) / 2 in top..bottom && dash.right - dash.left in 0f..(height * 0.8f) &&
            dash.left > a.left && b.left > dash.left && dash.left - a.right in -gap..gap &&
            b.left - dash.right in -gap..gap
    }
}
