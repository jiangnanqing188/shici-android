package com.shici.app.core

import com.shici.app.capture.SelectionTextRoute
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HyphenatedSupplementTest {
    private fun loadBundled(): Map<String, DictionaryEntry> =
        sequenceOf("src/main/assets", "app/src/main/assets")
            .map { File(it, HyphenatedSupplement.ASSET) }.first { it.isFile }
            .inputStream().let(HyphenatedSupplement::load)

    private fun primary(vararg entries: DictionaryEntry) = object : DictionaryStore {
        override val entryCount = entries.size
        override val aliasCount = 1
        override fun entry(normalizedKey: String) = entries.find { it.key == normalizedKey }
        override fun lemmas(normalizedForm: String) = if (normalizedForm == "apples") listOf("apple") else emptyList()
    }

    private fun match(result: LookupResult) = (result as LookupResult.Match).entries.single()

    @Test fun bundledRowsUseTheirOwnSourceAndShowBothExampleLanguages() {
        val entries = loadBundled()
        assertEquals(195, entries.size)
        val storage = entries.getValue("self-storage")
        assertEquals("n.", storage.partOfSpeech)
        assertEquals(HyphenatedSupplement.SOURCE, storage.source)
        assertEquals(HyphenatedSupplement.VERSION, storage.version)
        assertEquals(HyphenatedSupplement.SOURCE, PersonalDictionary.label(storage))
        assertTrue(PersonalDictionary.provenance(storage).contains(HyphenatedSupplement.NOTICE))
        assertTrue(storage.meaning.contains("例：rent a self-storage unit\n租一个自助储物间"))
        assertTrue(entries.getValue("cage-free").meaning.startsWith("非笼养"))
        assertFalse(entries.getValue("allergy-friendly").meaning.contains("防过敏"))
    }

    @Test fun manualAndSelectionUseTheSameWholeEntryAndLeaveUnknownWordsMissing() {
        val dictionary = HyphenatedSupplement(primary(), loadBundled())
        val manual = match(DictionaryResolver.lookup(dictionary, "  “SELF-STORAGE.”  ") { null })
        val bounds = FloatBox(0f, 0f, 100f, 20f)
        for (spelling in listOf("self-storage", "self‐storage", "self‑storage", "self－storage")) {
            val selection = SelectionTextRoute.classify(listOf(HighlighterWord(spelling, bounds, 0, bounds)),
                null, directContinuous = true, directSentenceStop = false, sourceSentenceStart = true)
            assertEquals("self-storage", selection.single)
            assertFalse(selection.sentence)
            assertSame(manual, match(DictionaryResolver.lookupExact(dictionary, checkNotNull(selection.single)) { null }))
        }
        assertEquals(LookupResult.Missing("unlisted-storage"),
            DictionaryResolver.lookup(dictionary, "unlisted-storage") { null })
    }

    @Test fun primaryDefinitionsAndAliasesWinAndExistingPersonalRowsStaySeparate() {
        val base = DictionaryEntry("self-storage", "n.", "现有主库释义", EcdictInfo.SOURCE, EcdictInfo.VERSION)
        val apple = DictionaryEntry("apple", "n.", "苹果", EcdictInfo.SOURCE, EcdictInfo.VERSION)
        val extra = loadBundled()
        val disjoint = HyphenatedSupplement(primary(apple), extra)
        assertEquals(196, disjoint.entryCount)
        assertEquals(1, disjoint.aliasCount)
        assertSame(apple, match(DictionaryResolver.lookup(disjoint, "apples") { null }))
        assertSame(base, HyphenatedSupplement(primary(base, apple), extra).entry("self-storage"))

        val personal = UserDictionaryEntry("self-storage", "n.", "我自己的释义", 1L)
        val merged = match(DictionaryResolver.lookup(disjoint, "self-storage") { personal })
        assertTrue(merged.meaning.contains("我自己的释义"))
        assertSame(extra.getValue("self-storage"), PersonalDictionary.storedEntry(merged))
        assertSame(extra.getValue("self-storage"), DictionaryResolver.resolve(disjoint, null, "self-storage") { null })
    }

    @Test fun rejectsBadBundledRowsRatherThanSilentlyDroppingThem() {
        val good = "self-storage\tn.\t自助仓储\tself-storage unit\t自助储物间\n"
        for (input in listOf("", good + good, "self-storage\tn.\t自助仓储\n", good.replace("self-storage\t", "self‑storage\t"))) {
            assertThrows(IllegalArgumentException::class.java) { HyphenatedSupplement.load(input.byteInputStream()) }
        }
    }
}
