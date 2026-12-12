package com.maat.legal.ui

import androidx.lifecycle.ViewModel
import com.maat.legal.lessons.Assignment
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.UserRow
import com.maat.legal.lessons.failureCode
import com.maat.legal.util.WhenAll
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** الجزء اللي فشلت قراءته، عشان الشاشة تقول اسمه بلغتها. / The part whose read failed, so the screen names it in its language. */
enum class AssignPart { ASSIGNMENTS, DONE, USERS, SUBMISSIONS }

/**
 * اللي شاشة التكليفات بتشتغل عليه: التكليفات، والعلامات اللي اتعلّمت، والمستخدمين، والتسليمات.
 * مفيش نصوص هنا — أسماء المواد وحالة كل تكليف والأزرار كلها في الشاشة.
 *
 * What the assignments screen works on: the assignments, the done marks, the users and the
 * submissions. No strings here — the articles' names, each assignment's state and the buttons all
 * live in the screen.
 */
data class AssignmentsState(
    /** القراءة لسه ماشية. / The read is still going. */
    val loading: Boolean = false,
    /** الأجزاء اللي فشلت، بالترتيب اللي الشاشة بتعرض بيه. / The parts that failed, in the order the screen shows them. */
    val failedParts: List<AssignPart> = emptyList(),
    /** كود فشل أول جزء وقع. / The failure code of the first part that failed. */
    val failureCode: String? = null,
    val items: List<Assignment> = emptyList(),
    val done: Set<String> = emptySet(),
    val users: List<UserRow> = emptyList(),
    val subs: List<SubmissionRow> = emptyList()
)

/**
 * صاحب قراءة التكليفات: المدرّس بيقرا أربع حاجات مع بعض، والطالب بيقرا اتنين. القراءة بتتمشي مرة
 * واحدة لكل نداء، والنتيجة (أو أجزاء الفشل) بتوصل في [AssignmentsState].
 *
 * The owner of the assignments read: a teacher reads four things side by side, and a student reads
 * two. One read runs per call, and the result (or the failed parts) lands in [AssignmentsState].
 */
@HiltViewModel
class AssignmentsViewModel @Inject constructor(
    private val backend: SubmissionBackend
) : ViewModel() {

    private val _state = MutableStateFlow(AssignmentsState())
    val state: StateFlow<AssignmentsState> = _state.asStateFlow()

    /** قراءة المدرّس: التكليفات، والعلامات، والمستخدمين، والتسليمات — مع بعض. */
    /** The teacher's read: the assignments, the marks, the users and the submissions — side by side. */
    fun loadTeacher() {
        _state.value = AssignmentsState(loading = true)
        val ra = WhenAll.start { backend.listAssignments(it) }
        val rd = WhenAll.start { backend.listAllDone(it) }
        val ru = WhenAll.start { backend.adminListUsers(it) }
        val rs = WhenAll.start { backend.listSubmissions(it) }
        WhenAll.allOf(ra, rd, ru, rs).thenAccept {
            val a = WhenAll.resultOf(ra)
            val d = WhenAll.resultOf(rd)
            val u = WhenAll.resultOf(ru)
            val sub = WhenAll.resultOf(rs)
            val failed = ArrayList<AssignPart>()
            if (a.isFailure) failed += AssignPart.ASSIGNMENTS
            if (d.isFailure) failed += AssignPart.DONE
            if (u.isFailure) failed += AssignPart.USERS
            if (sub.isFailure) failed += AssignPart.SUBMISSIONS
            if (failed.isNotEmpty()) {
                val err = a.exceptionOrNull() ?: d.exceptionOrNull() ?: u.exceptionOrNull() ?: sub.exceptionOrNull()
                _state.value = AssignmentsState(failedParts = failed, failureCode = failureCode(err ?: IllegalStateException("UNKNOWN")))
                return@thenAccept
            }
            _state.value = AssignmentsState(
                items = a.getOrThrow(),
                done = d.getOrThrow(),
                users = u.getOrThrow(),
                subs = sub.getOrThrow()
            )
        }
    }

    /** قراءة الطالب: تكليفاته هو، وعلامات اللي خلّصه — مع بعض. */
    /** The student's read: his own assignments and the marks of what he finished — side by side. */
    fun loadStudent(user: SignedInUser) {
        _state.value = AssignmentsState(loading = true)
        val ra = WhenAll.start { backend.listMyAssignments(user, it) }
        val rd = WhenAll.start { backend.listMyDone(user, it) }
        WhenAll.allOf(ra, rd).thenAccept {
            val a = WhenAll.resultOf(ra)
            val d = WhenAll.resultOf(rd)
            val failed = ArrayList<AssignPart>()
            if (a.isFailure) failed += AssignPart.ASSIGNMENTS
            if (d.isFailure) failed += AssignPart.DONE
            if (failed.isNotEmpty()) {
                val err = a.exceptionOrNull() ?: d.exceptionOrNull()
                _state.value = AssignmentsState(failedParts = failed, failureCode = failureCode(err ?: IllegalStateException("UNKNOWN")))
                return@thenAccept
            }
            _state.value = AssignmentsState(items = a.getOrThrow(), done = d.getOrThrow())
        }
    }
}
