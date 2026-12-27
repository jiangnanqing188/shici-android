package com.shici.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class QueryEvent(
    val id: String,
    val entryKey: String,
    val rawText: String,
    val finalForm: String,
    val time: Long,
    val revoked: Boolean = false
)

data class LearnedWord(
    val entry: DictionaryEntry,
    val source: String,
    val version: String,
    val lastForm: String,
    val queryCount: Int,
    val firstAt: Long,
    val lastAt: Long,
    val mastered: Boolean,
    val note: String,
    /**
     * Personal "生词收藏" marker (星标). It is deliberately independent from [mastered], the query
     * count and the study schedule: starring a word never changes learning statistics, never feeds
     * the review scheduler and never implies the word was mastered. Only words with at least one
     * active (non-revoked) query are shown in the vocabulary list, so a marker left on a word whose
     * queries were all revoked is retained in `words` but is not an active favourite.
     */
    val favorite: Boolean = false
) {
    /** UI filtering and export reads search the same four displayed fields. The caller trims once. */
    fun matchesSearch(query: String): Boolean = query.isEmpty() || entry.headword.contains(query, true) ||
        entry.meaning.contains(query, true) || lastForm.contains(query, true) || note.contains(query, true)
}

data class LearningStats(
    val totalQueries: Int,
    val todayQueries: Int,
    val todayNew: Int,
    val learning: Int,
    val mastered: Int
)

object LearningRules {
    /** A manual vocabulary flag, not a prediction about the review schedule. */
    fun masteryLabel(mastered: Boolean): String = if (mastered) "已掌握" else "未标记掌握"

    /** The event ID is the retry key; a different payload must never reuse it. */
    fun isDuplicate(existing: QueryEvent?, incoming: QueryEvent): Boolean {
        if (existing == null) return false
        require(existing.copy(revoked = false) == incoming.copy(revoked = false)) {
            "查询标识已用于不同内容"
        }
        return true
    }

    fun summarize(words: List<LearnedWord>, events: List<QueryEvent>, date: LocalDate, zone: ZoneId): LearningStats =
        summarize(words, date, zone) { start, end ->
            var total = 0
            var today = 0
            for (event in events) {
                if (event.revoked) continue
                total++
                if (event.time >= start && event.time < end) today++
            }
            total to today
        }

    internal fun summarize(words: List<LearnedWord>, date: LocalDate, zone: ZoneId,
                           queryCounts: (Long, Long) -> Pair<Int, Int>): LearningStats {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val (totalQueries, todayQueries) = queryCounts(start, end)
        var todayNew = 0
        var mastered = 0
        for (word in words) {
            if (word.firstAt >= start && word.firstAt < end) todayNew++
            if (word.mastered) mastered++
        }
        return LearningStats(totalQueries, todayQueries, todayNew, words.size - mastered, mastered)
    }

    fun localDate(time: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
}
