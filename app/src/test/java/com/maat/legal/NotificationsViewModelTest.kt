package com.maat.legal

import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.ui.NotificationsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * صندوق الإشعارات: التسليمة اللي عليها درجة أو ملاحظة بس هي اللي بتظهر، والأحدث الأول، ومفيش حساب
 * معناه صندوق فاضي من غير قراءة.
 *
 * The notices box: only a submission that carries a grade or a note shows, newest first, and no
 * account means an empty box with no read at all.
 */
class NotificationsViewModelTest {

    private val me = SignedInUser("s1", "student@example.com", "يوسف")

    private fun row(
        id: String,
        note: String? = null,
        essayScore: Int? = null,
        createdAt: Long? = 1_000L,
        gradedAt: Long? = null
    ) = SubmissionRow(
        docId = id,
        userId = me.uid,
        lessonId = "l-$id",
        email = me.email,
        essay = null,
        note = note,
        answers = emptyList(),
        essayScore = essayScore,
        createdAtMillis = createdAt,
        gradedAtMillis = gradedAt
    )

    /** الباك إند اللي بيرجّع التسليمات المطلوبة، وبيعدّ القراءات عشان نتأكد إن مفيش قراءة حصلت. */
    /** The backend that returns the submissions asked for, and counts reads so we know none happened. */
    private class NoticesFake(user: SignedInUser?) : FakeBackend(user) {
        var rows: List<SubmissionRow> = emptyList()
        var reads = 0
        override fun listMySubmissions(user: SignedInUser, done: (Result<List<SubmissionRow>>) -> Unit) {
            reads++
            done(Result.success(rows))
        }
    }

    private fun viewModel(user: SignedInUser?, rows: List<SubmissionRow>): NotificationsViewModel {
        val fake = NoticesFake(user)
        fake.rows = rows
        val vm = NotificationsViewModel(fake)
        vm.load()
        return vm
    }

    @Test fun onlyGradedOrNotedSubmissionsShow() {
        val vm = viewModel(
            me,
            listOf(
                row("plain"),
                row("noted", note = "شغل كويس"),
                row("graded", essayScore = 80)
            )
        )

        assertEquals(listOf("noted", "graded"), vm.state.value.rows.map { it.docId })
    }

    @Test fun theNewestComesFirst() {
        val vm = viewModel(
            me,
            listOf(
                row("old", note = "قديم", gradedAt = 1_000L),
                row("new", note = "جديد", gradedAt = 9_000L),
                row("middle", essayScore = 50, gradedAt = 5_000L)
            )
        )

        assertEquals(listOf("new", "middle", "old"), vm.state.value.rows.map { it.docId })
    }

    @Test fun noAccountMeansAnEmptyBoxAndNoRead() {
        val fake = NoticesFake(null)
        fake.rows = listOf(row("noted", note = "شغل كويس"))
        val vm = NotificationsViewModel(fake)

        vm.load()

        assertTrue("الصندوق فاضي / the box is empty", vm.state.value.rows.isEmpty())
        assertFalse("القراءة خلصت / the read finished", vm.state.value.loading)
        assertEquals("مفيش قراءة أصلًا / nothing was read at all", 0, fake.reads)
    }
}
