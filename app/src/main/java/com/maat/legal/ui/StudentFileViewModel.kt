package com.maat.legal.ui

import androidx.lifecycle.ViewModel
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.UserRow
import com.maat.legal.lessons.failureCode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * اللي ملف الطالب بيتقرا منه: تسليماته، والتكليفات اللي خلّصها، وسطر حسابه من قايمة المستخدمين.
 * مفيش نصوص هنا — اسم الدرس وصيغة التاريخ والجُمَل كلها في الشاشة.
 *
 * What the student's file is read from: his submissions, the assignments he finished, and his account
 * row from the users list. No strings here — the lesson's name, the date's shape and the sentences
 * all live in the screen.
 */
data class StudentFileState(
    /** القراءة لسه ماشية. / The read is still going. */
    val loading: Boolean = true,
    /** كود فشل أول قراءة وقعت، أو null. / The code of the first read that failed, or null. */
    val failure: String? = null,
    val submissions: List<SubmissionRow> = emptyList(),
    val done: Set<String> = emptySet(),
    val row: UserRow? = null
)

/**
 * صاحب قراءة ملف الطالب: بيعمل الثلاث قراءات بالترتيب اللي الشاشة كانت بتعمله، وبيحفظ النتيجة، فإعادة
 * رسم الشاشة أو لفّها مش بتعمل قراءة تانية للسحابة.
 *
 * The owner of the student file read: it makes the same three reads in the same order the screen used
 * to make, and keeps the result, so a redraw or a rotation does not read the cloud again.
 */
@HiltViewModel
class StudentFileViewModel @Inject constructor(
    private val backend: SubmissionBackend
) : ViewModel() {

    private val _state = MutableStateFlow(StudentFileState())
    val state: StateFlow<StudentFileState> = _state.asStateFlow()

    /** الطالب اللي اتقرا آخر مرة، عشان ما نقراش نفس الملف تاني من غير داعي. */
    /** The student read last time, so the same file is not read again for nothing. */
    private var loadedUid = ""

    /** بيقرا ملف الطالب. بيتنادى مرة عند الفتح، وبيرجع فورًا لو نفس الطالب اتقرا خلاص. */
    /** Reads the student's file. Called once on open, and returns at once if the same student was read. */
    fun load(uid: String) {
        if (uid.isBlank()) {
            _state.value = StudentFileState(loading = false)
            return
        }
        if (uid == loadedUid && _state.value.failure == null && !_state.value.loading) return
        loadedUid = uid
        _state.value = StudentFileState(loading = true)
        backend.listSubmissions { sb ->
            // زي الشاشة القديمة بالحرف: فشل التسليمات هو اللي بيوقف الملف، وفشل التكليفات أو
            // المستخدمين بيعدّي بنتيجة فاضية.
            // Exactly as the old screen had it: a failed submissions read stops the file, and a failed
            // done or users read passes through with an empty result.
            val err = sb.exceptionOrNull()
            if (err != null) {
                fail(err)
                return@listSubmissions
            }
            backend.listAllDone { dn ->
                backend.adminListUsers { us ->
                    _state.value = StudentFileState(
                        loading = false,
                        submissions = sb.getOrDefault(emptyList()),
                        done = dn.getOrDefault(emptySet()),
                        row = us.getOrNull()?.firstOrNull { it.uid == uid }
                    )
                }
            }
        }
    }

    private fun fail(error: Throwable?) {
        _state.value = StudentFileState(loading = false, failure = failureCode(error ?: IllegalStateException("failed")))
    }
}
