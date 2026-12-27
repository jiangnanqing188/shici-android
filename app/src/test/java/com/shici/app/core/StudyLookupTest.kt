package com.shici.app.core

import org.junit.Assert.*
import org.junit.Test

class StudyLookupTest {
    private fun noun(key: String, meaning: String) = DictionaryEntry(key, "n.", meaning)
    private val apple = noun("apple", "n. 苹果")
    private val others = listOf(noun("book", "书籍"), noun("lake", "湖泊"), noun("cup", "杯子"))
    private val notices = listOf("中文释义未提供；原英文释义：\nexample", "原词库未提供释义；可在本机补充。")
    private val dictionary = object : DictionaryStore {
        val rows = listOf(apple, noun("u.s.", "美国"), noun("u.s", "其他"), noun("study", "研究")).associateBy { it.key }
        override val entryCount = rows.size
        override val aliasCount = 1
        override fun entry(normalizedKey: String) = rows[normalizedKey]
        override fun lemmas(normalizedForm: String) = if (normalizedForm == "studies") listOf("study") else emptyList()
    }

    @Test fun typedGoalAcceptsEveryAllowedNumberWithoutClampingInvalidInput() {
        for (goal in 1..200) assertEquals(goal, StudyRules.parseGoal(" $goal "))
        for (value in listOf("", " ", "0", "-2", "+5", "201", "2000", "1.5", "1 2", "10词", "999999999999")) {
            assertNull(value, StudyRules.parseGoal(value))
        }
    }

    @Test fun noticesAndNonChineseLabelsCannotBecomeAnswersOrDistractors() {
        for (meaning in notices + listOf("n. unavailable", "---")) {
            val invalid = noun("empty", meaning)
            assertEquals(ReviewQuestion.Unavailable(ReviewUnavailableReason.NO_TARGET_MEANING),
                ReviewChoices.build(invalid, others, "card"))
            assertEquals(ReviewQuestion.Unavailable(ReviewUnavailableReason.NOT_ENOUGH_CANDIDATES),
                ReviewChoices.build(apple, others.take(2) + invalid, "card"))
        }
    }

    @Test fun localMeaningCanRepairAPersistedPlaceholder() {
        val original = noun("air", notices.first())
        val merged = PersonalDictionary.merge(original, UserDictionaryEntry("air", "n.", "空气", 1))!!
        val question = ReviewChoices.build(merged, others, "card") as ReviewQuestion.Ready
        assertEquals("空气", question.options.single { it.correct }.label)
        assertEquals(4, question.options.map { it.label }.distinct().size)
        assertEquals(question, ReviewChoices.build(merged, others, "card"))
        assertEquals(original, PersonalDictionary.storedEntry(merged))
    }

    @Test fun insufficientCompatiblePosIsNotPadded() {
        val article = DictionaryEntry("the", "art.", "art. 那")
        assertEquals(ReviewQuestion.Unavailable(ReviewUnavailableReason.NOT_ENOUGH_CANDIDATES),
            ReviewChoices.build(article, others + apple, "card"))
    }

    @Test fun bookWindowKeepsThePreviousHashOrderAndItsPrefix() {
        val input = "alpha omega what beta a able or not the or you one all apple book word she 字".split(' ')
        val ordered = "all not book one alpha what word able or or beta the she omega apple you 字 a".split(' ')
        for (count in listOf(0, 1, 9, 16, 40)) {
            assertEquals(ordered.take(count), ReviewChoices.sampleWindow(input, "exam", count))
            assertEquals(ordered.take(count), ReviewChoices.sampleWindow(input.reversed(), "exam", count))
        }
    }

    @Test fun sparseBookKeysStillNeedMembershipAndLiveCompatibleMeanings() {
        val target = DictionaryEntry("and", "conj.", "和")
        val conjunctions = mapOf("nonetheless" to "尽管如此", "whilst" to "当时", "whereas" to "然而")
            .mapValues { (key, meaning) -> DictionaryEntry(key, "conj.", meaning) }.toMutableMap()
        val keys = List(300) { "word$it" } + conjunctions.keys
        assertTrue(ReviewChoices.sampleWindow(keys, "card#kaoyan", 40).none { it in conjunctions })
        val pool = ReviewChoices.BookPool(keys, emptyList())
        fun ask(from: ReviewChoices.BookPool = pool) = from.question(target, "card", emptyList()) {
            conjunctions[it] ?: noun(it, "名词释义")
        }
        val ready = ask() as ReviewQuestion.Ready
        assertEquals(conjunctions.keys, ready.options.filterNot { it.correct }.map { it.entryKey }.toSet())
        assertEquals(ready, ask())
        val insufficient = ReviewQuestion.Unavailable(ReviewUnavailableReason.NOT_ENOUGH_CANDIDATES)
        assertEquals(insufficient, ask(ReviewChoices.BookPool(keys - "whilst", emptyList())))
        val original = conjunctions.getValue("whilst")
        for ((pos, meaning) in listOf("n." to "书", "conj." to "和", "conj." to "然而", "conj." to "unavailable")) {
            conjunctions["whilst"] = PersonalDictionary.merge(original,
                UserDictionaryEntry("whilst", pos, meaning, 1))!!
            assertEquals(insufficient, ask())
        }
        conjunctions["whilst"] = original
        assertEquals(ready, ask())
    }

    @Test fun wideningVisitsEachKeyOnceEvenForMissesAndNeverExceedsTheBudget() {
        val pool = ReviewChoices.BookPool(List(90) { "left$it" }, List(90) { "right$it" })
        val personal = listOf("the", "left1", "left1") + List(20) { "personal$it" }
        val target = DictionaryEntry("the", "art.", "那")
        val calls = mutableListOf<String>()
        val result = pool.question(target, "card", personal) { calls += it; null }
        assertEquals(ReviewQuestion.Unavailable(ReviewUnavailableReason.NOT_ENOUGH_CANDIDATES), result)
        assertEquals(72, calls.size)
        assertEquals(calls.distinct(), calls)
        assertFalse("the" in calls)
        assertEquals(personal.drop(1).take(12).distinct(), calls.filter { it in personal })
    }

    @Test fun usablePersonalOptionsNeedNoWideningAndReadFailuresPropagate() {
        val pool = ReviewChoices.BookPool(emptyList(), emptyList())
        val personal = others.associateBy { it.key }
        val keys = personal.keys.toList()
        assertEquals(ReviewChoices.build(apple, others, "card"), pool.question(apple, "card", keys, personal::get))
        val failed = runCatching { pool.question(apple, "card", keys) { error("read failed") } }
        assertEquals("read failed", failed.exceptionOrNull()?.message)
    }

    @Test fun outerPunctuationAndOneSentenceStopUseTheGuardedKeys() {
        for (raw in listOf("(Apple).", "“APPLE”.", "[apple.]", "«(apple).»", " ( apple ) . ")) {
            val probes = mutableListOf<String>()
            val result = DictionaryResolver.lookup(dictionary, raw) { probes += it; null } as LookupResult.Match
            assertEquals(raw, "apple", result.form)
            assertEquals(listOf(apple), result.entries)
            assertEquals(DictionaryKeys.lookupKeys(raw), probes)
        }
        assertEquals(LookupResult.Missing("apple.."), DictionaryResolver.lookup(dictionary, "apple..") { null })
        assertEquals(LookupResult.Invalid, DictionaryResolver.lookup(dictionary, "()") { error("invalid probe") })
    }

    @Test fun punctuationDoesNotIntroduceHalfUnwrappedKeys() {
        assertEquals(listOf("(apple).", "(apple)", "apple"), DictionaryKeys.lookupKeys("(Apple)."))
        assertEquals(listOf("(u.s.)", "u.s.", "u.s"), DictionaryKeys.lookupKeys("(U.S.)"))
        val partial = UserDictionaryEntry("apple).", "n.", "其他词条", 1)
        val result = DictionaryResolver.lookup(dictionary, "(Apple).") { if (it == partial.entryKey) partial else null }
        assertEquals(listOf(apple), (result as LookupResult.Match).entries)
    }

    @Test fun chineseWrappersAndSentenceStopsKeepTheOriginalLookupAndGuardOrder() {
        for (raw in listOf("Apple，", "【Apple】！", "（Apple）。", "「Apple」．", "《Apple》、")) {
            val probes = mutableListOf<String>()
            val result = DictionaryResolver.lookup(dictionary, raw) { probes += it; null }
            assertEquals(DictionaryKeys.lookupKeys(raw), probes)
            assertEquals(apple, (result as LookupResult.Match).entries.single())
        }
        assertEquals("u.s.", (DictionaryResolver.lookup(dictionary, "（U.S.）。") { null } as LookupResult.Match).form)
        for (raw in listOf("ap，ple", "ap。ple", "apple。。", "apple.。")) {
            assertEquals(LookupResult.Missing(raw), DictionaryResolver.lookup(dictionary, raw) { null })
        }
        val inflected = DictionaryResolver.lookup(dictionary, "【studies】。") { null } as LookupResult.Match
        assertEquals("studies", inflected.form)
        assertEquals("study", inflected.entries.single().key)
        assertEquals(LookupResult.Missing("【studies】。"), DictionaryResolver.lookupExact(dictionary, "【studies】。") { null })
    }

    @Test fun typographicHyphensAreFallbacksNotStoredKeyRewrites() {
        val ascii = UserDictionaryEntry("take-off", "n.", "起飞", 1)
        val exact = UserDictionaryEntry("take‑off", "n.", "精确词头", 2)
        val both = listOf(ascii, exact).associateBy { it.entryKey }
        assertEquals(exact.entryKey, DictionaryKeys.normalize("TAKE‑OFF"))
        val result = DictionaryResolver.lookupExact(dictionary, "【TAKE‑OFF】。", both::get) as LookupResult.Match
        assertEquals(exact.entryKey, result.entries.single().key)
        for (raw in listOf("take‐off", "take‑off", "take－off")) {
            val probes = mutableListOf<String>()
            val hit = DictionaryResolver.lookup(dictionary, raw) { key -> probes += key; ascii.takeIf { it.entryKey == key } }
            assertEquals(listOf(raw, "take-off"), probes)
            assertEquals(probes, DictionaryKeys.lookupKeys(raw))
            assertEquals(ascii.entryKey, (hit as LookupResult.Match).form)
        }
        assertEquals(LookupResult.Missing("take—off"), DictionaryResolver.lookup(dictionary, "take—off", both::get))
    }

    @Test fun exactAndDottedKeysHavePriorityAndFormsStayOptional() {
        for (raw in listOf("U.S.", "(U.S.).", "“U.S.”")) {
            val result = DictionaryResolver.lookup(dictionary, raw) { null } as LookupResult.Match
            assertEquals("u.s.", result.form)
        }
        val local = UserDictionaryEntry("(apple).", "n.", "自定义", 1)
        val result = DictionaryResolver.lookup(dictionary, "(Apple).") { if (it == local.entryKey) local else null }
        assertEquals(local.entryKey, (result as LookupResult.Match).form)
        val inflected = DictionaryResolver.lookup(dictionary, "(studies).") { null } as LookupResult.Match
        assertEquals("study", inflected.entries.single().key)
        assertEquals(LookupResult.Missing("(studies)."), DictionaryResolver.lookupExact(dictionary, "(studies).") { null })
    }
}
