package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.lessons.StudentReportBuilder
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.SubmittedAnswer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The teacher's student file is computed from the student's own documents, never estimated.*/
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StudentReportTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val lessonId = "ll-09-parties"

    private fun row(uid: String = "u1", answers: List<SubmittedAnswer>, essay: String? = null, score: Int? = null, created: Long? = null) =
        SubmissionRow("${uid}_$lessonId", uid, lessonId, "$uid@example.com", essay, null, answers, score, created, null)

    @Test fun scoresComeFromTheStoredAnswersAgainstTheBundledBank() {
        val bank = LessonRepository.lesson(ctx, lessonId)!!.bank
        val q = bank.first()
        val answers = listOf(
            SubmittedAnswer(q.id, "", q.options[q.correctIndex]),
            SubmittedAnswer(q.id, "", "إجابة غلط")
        )
        val r = StudentReportBuilder.build(ctx, "u1", listOf(row(answers = answers, created =1_000L)), setOf("as1|u1", "as2|u2"), null)
        assertEquals(1, r.examsTaken)
        assertEquals(1, r.rightTotal)
        assertEquals(2, r.questionTotal)
        assertEquals(50, r.averagePercent)
        assertEquals(1, r.assignmentsDone)
        assertEquals(1_000L, r.lastActivityMillis)
        assertEquals(LessonRepository.lesson(ctx, lessonId)!!.title, r.lessons.single().title)
        assertEquals(50, r.lessons.single().percent)
    }

    @Test fun anotherStudentsDocumentsAreNotCounted() {
        val bank = LessonRepository.lesson(ctx, lessonId)!!.bank
        val q = bank.first()
        val mine = row(uid = "u1", answers = listOf(SubmittedAnswer(q.id, "", q.options[q.correctIndex])))
        val other = row(uid = "u2", answers = listOf(SubmittedAnswer(q.id, "", "غلط")))
        val r = StudentReportBuilder.build(ctx, "u1", listOf(mine, other), emptySet(), null)
        assertEquals(1, r.examsTaken)
        assertEquals(100, r.averagePercent)
    }

    @Test fun noDocumentsMeansNoNumbersRatherThanZeroes() {
        val r = StudentReportBuilder.build(ctx, "u1", emptyList(), emptySet(), null)
        assertEquals(0, r.examsTaken)
        assertNull("an average with no exam behind it must stay unknown", r.averagePercent)
        assertNull(r.lastActivityMillis)
        assertTrue(r.lessons.isEmpty())
    }

    @Test fun lastActivityUsesTheLatestOfSignInAndHandingIn() {
        val bank = LessonRepository.lesson(ctx, lessonId)!!.bank
        val q = bank.first()
        val answers = listOf(SubmittedAnswer(q.id, "", q.options[q.correctIndex]))
        val signedInLater = StudentReportBuilder.build(ctx, "u1", listOf(row(answers =answers, created = 5_000L)), emptySet(), 9_000L)
        assertEquals(9_000L, signedInLater.lastActivityMillis)
        val handedInLater = StudentReportBuilder.build(ctx, "u1", listOf(row(answers =answers, created = 9_000L)), emptySet(), 5_000L)
        assertEquals(9_000L, handedInLater.lastActivityMillis)
    }

    @Test fun anEssayOnlyDocumentCountsAsAnEssayAndNotAsAnExam() {
        val r = StudentReportBuilder.build(ctx, "u1", listOf(row(answers = emptyList(), essay = "مقال", score = 7, created = 2_000L)), emptySet(), null)
        assertEquals(0, r.examsTaken)
        assertNull(r.averagePercent)
        assertEquals(1, r.essaysSubmitted)
        assertEquals(1, r.essaysGraded)
        assertEquals(7, r.lessons.single().essayScore)
    }
}
