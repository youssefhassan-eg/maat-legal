package com.maat.legal.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * صاحب سؤال المساعد اللي لسه ما اتبعتش. السؤال بيتكتب في [SavedStateHandle] مع كل حرف، فبيفضل موجود
 * لو الشاشة اتعادت (rotation، أو إعادة بناء بعد تغيير الثيم أو حجم الخط) أو لو النظام قتل العملية.
 *
 * The owner of the assistant question that has not been sent yet. The question is written into
 * [SavedStateHandle] on every keystroke, so it survives the screen being rebuilt (a rotation, or a
 * rebuild after a theme or text-size change) and survives the process being killed.
 *
 * السؤال هنا مش تفصيلة صغيرة: اللي بيكتب سؤاله بالصوت بياخد وقت، وضياعه معناه يعيده من الأول.
 *
 * The question here is not a small detail: somebody dictating a question takes a while, and losing it
 * means starting over.
 */
@HiltViewModel
class AssistantDraftViewModel @Inject constructor(
    private val savedState: SavedStateHandle
) : ViewModel() {

    /** السؤال المحفوظ، أو نص فاضي لو مفيش. / The saved question, or empty text when there is none. */
    val question: String
        get() = savedState[KEY_QUESTION] ?: ""

    /** تعديل واحد على السؤال: بيتحفظ الأول، والشاشة بتقراه منه. / One edit: saved first, then the screen reads it. */
    fun setQuestion(text: String) {
        savedState[KEY_QUESTION] = text
    }

    /** السؤال بيتمسح بعد ما يتبعت، فمش بيرجع تاني مع إعادة الشاشة. / The question is cleared once sent, so it does not come back. */
    fun clear() {
        savedState[KEY_QUESTION] = ""
    }

    private companion object {
        const val KEY_QUESTION = "assistant_question"
    }
}
