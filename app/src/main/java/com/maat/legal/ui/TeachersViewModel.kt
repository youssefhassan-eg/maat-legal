package com.maat.legal.ui

import androidx.lifecycle.ViewModel
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.TeacherCard
import com.maat.legal.lessons.failureCode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * اللي قايمة المعلمين بتعرضه، قبل ما يتحوّل لنصوص. مفيش نصوص هنا: الشاشة هي اللي بتعرف اللغة
 * والاتجاه، والحالة دي بتعرف البيانات بس.
 *
 * What the teachers list shows, before it turns into text. No strings here: the screen knows the
 * language and the direction, and this state knows the data alone.
 */
data class TeachersState(
    /** مفيش حساب داخل، فمفيش قايمة تتقرا. / Nobody is signed in, so there is no list to read. */
    val signedOut: Boolean = false,
    /** القراءة لسه ماشية. / The read is still going. */
    val loading: Boolean = true,
    /** المعلمين، بالاسم، من غير حساب صاحب الشاشة. / The teachers, by name, without the viewer's own account. */
    val cards: List<TeacherCard> = emptyList(),
    /** كود فشل القراءة، أو null لو نجحت. / The failure code of the read, or null when it worked. */
    val failure: String? = null
)

/**
 * صاحب حالة قايمة المعلمين: بيقرا الدليل، وبيفلتر حساب صاحب الشاشة، وبيحفظ النتيجة في StateFlow.
 * الشاشة بتستقبل الحالة وترسمها، ومابتقراش من السحابة بنفسها.
 *
 * The owner of the teachers list state: it reads the directory, filters out the viewer's own
 * account, and keeps the result in a StateFlow. The screen receives the state and draws it, and
 * never reads the cloud itself.
 */
@HiltViewModel
class TeachersViewModel @Inject constructor(
    private val backend: SubmissionBackend
) : ViewModel() {

    private val _state = MutableStateFlow(TeachersState())
    val state: StateFlow<TeachersState> = _state.asStateFlow()

    init {
        load()
    }

    /** بيقرا الدليل من الأول. بيتنادى عند الفتح، وبيتنادى تاني لو المستخدم طلب. */
    /** Reads the directory from the top. Called when the screen opens, and again if the user asks. */
    fun load() {
        _state.value = TeachersState(loading = true)
        val user = backend.currentUser()
        if (user == null) {
            _state.value = TeachersState(signedOut = true, loading = false)
            return
        }
        backend.listTeachers { result ->
            // نفس الحساب مش بيترن عليه من نفسه، واللي مالوش معرّف مايتعرضش.
            // The account never lists itself, and a card with no id is not shown.
            _state.value = result.fold(
                { cards ->
                    TeachersState(
                        loading = false,
                        cards = cards
                            .filter { it.uid.isNotBlank() && it.uid != user.uid }
                            .sortedBy { it.name }
                    )
                },
                { error -> TeachersState(loading = false, failure = failureCode(error)) }
            )
        }
    }
}
