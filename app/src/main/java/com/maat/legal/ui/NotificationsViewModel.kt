package com.maat.legal.ui

import androidx.lifecycle.ViewModel
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.SubmissionRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * اللي صندوق إشعارات الطالب بيشتغل عليه: التسليمات اللي عليها درجة أو ملاحظة، الأحدث الأول.
 * مفيش نصوص هنا — الشاشة هي اللي بتعرف اللغة واسم الدرس وصيغة الوقت.
 *
 * What the student's notices box works on: the submissions that carry a grade or a note, newest
 * first. No strings here — the screen knows the language, the lesson's name and the time's shape.
 */
data class NotificationsState(
    /** القراءة لسه ماشية. / The read is still going. */
    val loading: Boolean = true,
    /** الإشعارات، الأحدث الأول. / The notices, newest first. */
    val rows: List<SubmissionRow> = emptyList()
)

/**
 * صاحب حالة صندوق الإشعارات: بيقرا تسليمات المستخدم، ويسيب اللي عليه درجة أو ملاحظة بس، ويرتبهم
 * بالأحدث. القراءة نفسها مش بتبدأ لوحدها: الشاشة هي اللي بتقرر تقرا ولا لأ (حساب المدرّس مالوش
 * نتائج طالب)، والقرار ده محتاج Context.
 *
 * The owner of the notices box state: it reads the user's submissions, keeps only the ones that carry
 * a grade or a note, and orders them newest first. The read does not start on its own: the screen
 * decides whether to read at all (a teacher's account has no student results), and that decision
 * needs a Context.
 */
@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val backend: SubmissionBackend
) : ViewModel() {

    private val _state = MutableStateFlow(NotificationsState())
    val state: StateFlow<NotificationsState> = _state.asStateFlow()

    /** بيقرا التسليمات ويسيب اللي عليهم درجة أو ملاحظة. / Reads the submissions and keeps the graded or noted ones. */
    fun load() {
        _state.value = NotificationsState(loading = true)
        val user = backend.currentUser()
        if (user == null) {
            _state.value = NotificationsState(loading = false)
            return
        }
        backend.listMySubmissions(user) { result ->
            _state.value = NotificationsState(
                loading = false,
                rows = result.fold(
                    { subs ->
                        subs.filter { !it.note.isNullOrBlank() || it.essayScore != null }
                            .sortedByDescending { it.gradedAtMillis ?: it.createdAtMillis ?: 0L }
                    },
                    { emptyList() }
                )
            )
        }
    }
}
