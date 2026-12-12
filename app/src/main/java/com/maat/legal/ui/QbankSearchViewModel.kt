package com.maat.legal.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * صاحب نص البحث في بنك الأسئلة. النص بيتكتب في [SavedStateHandle] مع كل تعديل، فبيفضل موجود لو الشاشة
 * اتعادت (rotation، أو إعادة بناء بعد تغيير الثيم أو حجم الخط) أو لو النظام قتل العملية ورجّعها.
 *
 * The owner of the question-bank search text. The text is written into [SavedStateHandle] on every
 * edit, so it survives the screen being rebuilt (a rotation, or a rebuild after a theme or text-size
 * change) and survives the process being killed and restored.
 *
 * اللي بيدوّر على سؤال بيكتب استعلام طويل، وضياعه معناه يدوّر تاني من الأول.
 *
 * Somebody looking for a question types a long query, and losing it means searching all over again.
 */
@HiltViewModel
class QbankSearchViewModel @Inject constructor(
    private val savedState: SavedStateHandle
) : ViewModel() {

    /** نص البحث المحفوظ، أو نص فاضي لو مفيش. / The saved search text, or empty text when there is none. */
    val query: String
        get() = savedState[KEY_QUERY] ?: ""

    /** تعديل واحد على نص البحث: بيتحفظ الأول، والشاشة بتبحث بيه. / One edit: saved first, then the screen searches with it. */
    fun setQuery(text: String) {
        savedState[KEY_QUERY] = text
    }

    private companion object {
        const val KEY_QUERY = "qbank_query"
    }
}
