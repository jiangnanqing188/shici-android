package com.shici.app.core

import org.junit.Assert.*
import org.junit.Test

class VocabularyFilterTest {
    private fun word(key: String, favorite: Boolean = false, note: String = "") =
        LearnedWord(DictionaryEntry(key, "n.", "释义"), "s", "v", key, 1, 0, 0, false, note, favorite)
    private val words = listOf(word("apple", true), word("apply"), word("pear", true, "APP"))

    @Test fun extendingSearchReusesMatchesButWideningOrReplacingRestoresRows() {
        var filter: VocabularyFilter? = null
        fun check(query: String, favorites: Boolean, vararg keys: String) {
            filter = VocabularyFilter.apply(words, query, favorites, filter)
            assertEquals(keys.toList(), filter!!.matches.map { it.entry.key })
        }
        check("ap", false, "apple", "apply", "pear")
        check("appL", false, "apple", "apply")
        val same = filter
        check(" appL ", false, "apple", "apply")
        assertSame(same, filter)
        check("appL", true, "apple")
        check("appL", false, "apple", "apply")
        check("apple!", false)
        check("app", false, "apple", "apply", "pear")
        check("pear", false, "pear")
        check("", false, "apple", "apply", "pear")
    }

    @Test fun narrowingSkipsSourceRescanButNewSnapshotNeverReusesOldMatches() {
        var visits = 0
        val source = object : AbstractList<LearnedWord>() {
            override val size get() = words.size
            override fun get(index: Int) = words[index].also { visits++ }
        }
        val first = VocabularyFilter.apply(source, "appl", false, null)
        assertEquals(words.size, visits)
        val narrowed = VocabularyFilter.apply(source, "apple", true, first)
        assertEquals(listOf(words.first()), narrowed.matches)
        assertEquals(words.size, visits)
        val replaced = VocabularyFilter.apply(listOf(word("pineapple", true)), "apple", true, narrowed)
        assertEquals("pineapple", replaced.matches.single().entry.key)
    }
}
