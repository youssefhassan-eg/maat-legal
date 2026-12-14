package com.maat.legal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.TeacherMessage
import com.maat.legal.lessons.failureCode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * اللي استماع الرسايل بيرجّعه: كل رسالة وصلت، وكود فشل الاستماع لو فشل. مفيش نصوص هنا — الشاشة هي
 * اللي بتعرف اللغة والاتجاه، والحالة دي بتعرف البيانات بس.
 *
 * What the messages watch brings back: every message that arrived, and the watch's failure code when
 * it failed. No strings here — the screen knows the language and the direction, and this state knows
 * the data alone.
 */
data class MessagesWatchState(
    /** كل رسالة وصلت، بالترتيب. / Every message received, in order. */
    val messages: List<TeacherMessage> = emptyList(),
    /** كود فشل الاستماع، أو null لو الاستماع شغال. / The watch's failure code, or null while it works. */
    val failure: String? = null
)

/**
 * صاحب استماع الرسايل: بيجمع الـFlow اللي الباك إند بيرجّعه ويحفظه في StateFlow، والشاشة بتستقبل
 * الحالة وترسمها ومابتسمعش السحابة بنفسها.
 *
 * The owner of the messages watch: it collects the Flow the backend returns and keeps it in a
 * StateFlow, and the screen receives the state and draws it, never listening to the cloud itself.
 */
@HiltViewModel
class MessagesViewModel @Inject constructor(
    private val backend: SubmissionBackend
) : ViewModel() {

    private val _state = MutableStateFlow(MessagesWatchState())
    val state: StateFlow<MessagesWatchState> = _state.asStateFlow()

    /** الاستماع الشغال دلوقتي، عشان إعادة الفتح تقفله وتبدأ واحد جديد بدل ما يبقى اتنين. */
    /** The watch running now, so opening again closes it and starts one new one instead of two. */
    private var watching: Job? = null

    /**
     * بيبدأ الاستماع لكل رسايل [user]. [teacherInbox] بيضيف صندوق المعلمين لحساب معلم.
     * Starts watching every message of [user]. [teacherInbox] adds the teachers' inbox for a teacher.
     */
    fun watch(user: SignedInUser, teacherInbox: Boolean) {
        watching?.cancel()
        watching = viewModelScope.launch {
            backend.watchMyMessages(user, teacherInbox).collect { result ->
                result.fold(
                    { messages -> _state.value = MessagesWatchState(messages = messages) },
                    { error -> _state.value = _state.value.copy(failure = failureCode(error)) }
                )
            }
        }
    }
}
