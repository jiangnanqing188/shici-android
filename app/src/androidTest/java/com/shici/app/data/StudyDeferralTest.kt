package com.shici.app.data

import androidx.test.platform.app.InstrumentationRegistry
import com.shici.app.core.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

/** A private database per case, never the user's learning database. */
class StudyDeferralTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "defer-${UUID.randomUUID()}.db"
    private lateinit var repo: LearningRepository
    private val now = Instant.parse("2026-12-11T12:00:00Z").toEpochMilli()
    private val zone = ZoneOffset.UTC
    private val plan = StudyMembership(StudyBook.ALL, listOf("the", "apple")) { DictionaryEntry(it, "", "释义") }

    @Before fun start() { repo = LearningRepository(context, name) }
    @After fun close() { repo.close(); context.deleteDatabase(name) }

    private fun skip(view: StudyView, at: Long = now, revision: Long = repo.changes.version,
                     admission: StudyAdmission = StudyAdmission()) =
        repo.deferStudyCard(view.card!!, revision, view.credential, at, zone, admission)

    @Test fun skipReleasesOnlyTheDisplayedCardAndConsumesNoQuota() {
        repo.updateStudySettings(StudyBook.ALL, 1)
        val first = repo.studyView(plan, now, zone)
        val before = repo.backupSnapshot().data
        assertEquals("the", first.card!!.entryKey)
        assertTrue(skip(first))
        assertEquals(before.copy(session = null), repo.backupSnapshot().data)
        val next = repo.studyView(plan, now, zone, deferredKeys = setOf("the"))
        assertEquals("apple", next.card!!.entryKey)
        assertEquals(first.progress, next.progress)
        assertFalse(skip(first))
        assertEquals(next, repo.studyView(plan, now, zone, deferredKeys = setOf("the", "apple")))
        assertFalse(repo.revealStudyCard(first.card!!.token))
        assertTrue(repo.revealStudyCard(next.card!!.token))
        assertEquals(StudyCommitOutcome.COMMITTED,
            repo.commitStudyFeedback(next.card!!.token, FeedbackKind.KNOW, now, zone))
        val done = repo.studyView(plan, now, zone)
        assertNull(done.card)
        assertEquals(1, done.progress.todayAnswers)
        assertEquals(1, done.progress.introducedToday)
    }

    @Test fun dueCardOutsideNewOrderCanBeDeferredAndRetriedWithoutMovingDueTime() {
        repo.updateStudySettings(StudyBook.ALL, 1)
        val first = repo.studyView(plan, now, zone).card!!
        assertTrue(repo.revealStudyCard(first.token))
        assertEquals(StudyCommitOutcome.COMMITTED, repo.commitStudyFeedback(first.token, FeedbackKind.FORGET, now, zone))
        val later = now + 600_000L
        val other = StudyMembership(StudyBook.ALL, listOf("apple"), plan.snapshot)
        val due = repo.studyView(other, later, zone)
        assertEquals("the", due.card!!.entryKey)
        assertFalse(due.card!!.newWord)
        val before = repo.backupSnapshot().data
        assertTrue(skip(due, later))
        val empty = repo.studyView(other, later, zone, deferredKeys = setOf("the"))
        assertNull(empty.card)
        assertEquals(1, empty.progress.dueNow)
        assertEquals(0, empty.progress.newRemaining)
        assertEquals(before.copy(session = null), repo.backupSnapshot().data)
        val retried = repo.studyView(other, later, zone)
        assertEquals("the", retried.card!!.entryKey)
        assertNotEquals(due.card!!.token, retried.card!!.token)
        assertEquals(due.progress, retried.progress)
    }

    @Test fun staleRevisionDayOwnerOrRestoreCannotClearPending() {
        val first = repo.studyView(plan, now, zone)
        val version = repo.changes.version
        repo.updateStudySettings(StudyBook.ALL, 5)
        assertFalse(skip(first, revision = version))
        assertFalse(skip(first, now + StudyRules.DAY_MILLIS))
        assertFalse(skip(first, admission = StudyAdmission().apply { invalidate() }))
        val backup = repo.backupSnapshot()
        assertEquals(RestoreOutcome.RESTORED, repo.restoreBackup(backup.data, backup.revision))
        assertFalse(skip(first))
        assertEquals(backup.data, repo.backupSnapshot().data)
    }
}
