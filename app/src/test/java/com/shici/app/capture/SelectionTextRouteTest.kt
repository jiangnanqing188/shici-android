package com.shici.app.capture

import com.shici.app.core.FloatBox
import com.shici.app.core.HighlighterWord
import org.junit.Assert.*
import org.junit.Test
import java.util.IdentityHashMap

class SelectionTextRouteTest {
    private fun word(text: String, x: Float, line: Int = 0) = HighlighterWord(text,
        FloatBox(x, 0f, x + 30f, 16f), line, FloatBox(0f, 0f, 320f, 16f))
    private val pair = listOf(word("take", 0f), word("off", 36f))
    private fun ocr(selected: List<HighlighterWord>, order: List<HighlighterWord> = selected) =
        SelectionTextRoute.classify(selected, IdentityHashMap<HighlighterWord, Int>().apply {
            order.forEachIndexed { index, item -> put(item, index) }
        }, false, false, false)

    @Test fun singleBoxAndAdjacentBoxesProbeTheSamePhrase() {
        for (input in listOf(pair, listOf(word("take off", 0f)))) {
            val route = ocr(input)
            assertNull(route.single)
            assertEquals("take off", route.phrase)
            assertEquals(listOf("take", "off"), route.choices)
            assertFalse(route.sentence)
        }
    }

    @Test fun missingInterveningBoxesAndLineBreaksCannotInventPhrases() {
        val order = listOf(pair[0], word("it", 32f), pair[1])
        assertNull(ocr(pair, order).phrase)
        assertNull(ocr(listOf(pair[0], pair[1].copy(lineIndex = 1))).phrase)
        assertNull(ocr(pair, pair.map { it.copy() }).phrase)
        assertNull(ocr(listOf(word("take\noff", 0f))).phrase)
    }

    @Test fun directReadRequiresSourceContinuityAndKeepsSentenceFallback() {
        fun direct(words: List<HighlighterWord>, adjacent: Boolean) =
            SelectionTextRoute.classify(words, null, adjacent, false, false)
        assertNull(direct(pair, false).phrase)
        assertEquals("take off", direct(pair, true).phrase)
        val sentence = direct(listOf(word("I", 0f), word("am", 40f), word("here.", 80f)), true)
        assertTrue(sentence.sentence)
        assertEquals("I am here", sentence.phrase)
        assertNull(direct(listOf(word("one two three four five", 0f)), true).phrase)
    }

    @Test fun wrappedSingleKeepsItsWholeFormForDictionaryLookup() {
        for (raw in listOf("(apple).", "“apple”.", "U.S.")) assertEquals(raw, ocr(listOf(word(raw, 0f))).single)
        assertEquals("well-known", ocr(listOf(word("well‑known", 0f))).single)
    }
}
