package com.maat.legal.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.maat.legal.ui.compose.MemoForm
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * صاحب نص المذكرة. كل خانة بتتكتب في [SavedStateHandle] مع كل تعديل، فالنص بيفضل موجود لو الشاشة
 * اتعادت (rotation أو إعادة بناء بعد تغيير الثيم أو حجم الخط) أو لو النظام قتل العملية ورجّعها.
 *
 * The owner of the memo's text. Every field is written into [SavedStateHandle] on every edit, so the
 * text survives the screen being recreated (a rotation, or a rebuild after a theme or text-size
 * change) and survives the process being killed and restored.
 *
 * ده أخطر حاجة في الشاشة: اللي بيكتب بالصوت بيملأ الخانات على مهل، وضياع النص معناه الشغل كله راح.
 *
 * This is the riskiest thing on the screen: somebody writing by voice fills the fields slowly, and
 * losing the text means losing all of it.
 */
@HiltViewModel
class MemoEditorViewModel @Inject constructor(
    private val savedState: SavedStateHandle
) : ViewModel() {

    private val _form = MutableStateFlow(read())
    val form: StateFlow<MemoForm> = _form.asStateFlow()

    /**
     * القيم الأولية بتتحط مرة واحدة بس في عمر المذكرة: لو الحالة المحفوظة فيها نص، هي اللي بتغلب،
     * والنص اللي المستخدم كتبه ما بيتمسحش بقيمة افتراضية جديدة.
     *
     * The starting values are set once in the memo's life: when the saved state already holds text it
     * wins, and what the user wrote is never overwritten by a fresh default.
     */
    fun startWith(default: MemoForm) {
        if (savedState.get<Boolean>(KEY_STARTED) == true) return
        setForm(default)
    }

    /** تعديل واحد: بيتحفظ في الحالة المحفوظة الأول، وبعدها بيوصل للشاشة. */
    /** One edit: it goes into the saved state first, then reaches the screen. */
    fun setForm(form: MemoForm) {
        savedState[KEY_STARTED] = true
        savedState[KEY_RECIPIENT] = form.recipient
        savedState[KEY_ORGANIZATION] = form.organization
        savedState[KEY_SENDER_NAME] = form.senderName
        savedState[KEY_CAPACITY] = form.capacity
        savedState[KEY_FACTS] = form.facts
        savedState[KEY_ARTICLES] = form.articles
        savedState[KEY_DATE_PREFIX] = form.datePrefix
        savedState[KEY_DATE] = form.date
        _form.value = form
    }

    private fun read(): MemoForm = MemoForm(
        recipient = savedState[KEY_RECIPIENT] ?: "",
        organization = savedState[KEY_ORGANIZATION] ?: "",
        senderName = savedState[KEY_SENDER_NAME] ?: "",
        capacity = savedState[KEY_CAPACITY] ?: "",
        facts = savedState[KEY_FACTS] ?: "",
        articles = savedState[KEY_ARTICLES] ?: "",
        datePrefix = savedState[KEY_DATE_PREFIX] ?: "",
        date = savedState[KEY_DATE] ?: ""
    )

    private companion object {
        const val KEY_STARTED = "memo_started"
        const val KEY_RECIPIENT = "memo_recipient"
        const val KEY_ORGANIZATION = "memo_organization"
        const val KEY_SENDER_NAME = "memo_sender_name"
        const val KEY_CAPACITY = "memo_capacity"
        const val KEY_FACTS = "memo_facts"
        const val KEY_ARTICLES = "memo_articles"
        const val KEY_DATE_PREFIX = "memo_date_prefix"
        const val KEY_DATE = "memo_date"
    }
}
