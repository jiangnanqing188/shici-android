package com.shici.app.core

/** One filtered view of an immutable repository snapshot, before display sorting or pagination. */
internal class VocabularyFilter private constructor(
    private val source: List<LearnedWord>, private val query: String, private val favorites: Boolean,
    val matches: List<LearnedWord>
) {
    companion object {
        fun apply(words: List<LearnedWord>, search: String, favorites: Boolean,
                  previous: VocabularyFilter?): VocabularyFilter {
            val query = search.trim()
            val sameBook = previous?.takeIf { it.source === words }
            if (sameBook != null && sameBook.query == query && sameBook.favorites == favorites) return sameBook
            // Appending to the query or enabling favorites can only narrow the previous results.
            val candidates = sameBook?.takeIf { (!it.favorites || favorites) && query.startsWith(it.query) }
                ?.matches ?: words
            val matches = if (query.isEmpty() && !favorites) words
                else candidates.filter { (!favorites || it.favorite) && it.matchesSearch(query) }
            return VocabularyFilter(words, query, favorites, matches)
        }
    }
}
