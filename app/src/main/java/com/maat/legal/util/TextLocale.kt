package com.maat.legal.util

import java.util.Locale

/**
 * لغة النص اللي بيتقرا: الوثيقة الأجنبية بتتقرا بصوت لغتها.
 *
 * التطبيق عربي، فقارئ الشاشة بيقرا أي نص إنجليزي بصوت عربي إلا لو النص نفسه معلَّم بإنه إنجليزي.
 * النص اللي فيه حرف عربي بيفضل على لغة الجهاز زي ما هو؛ والنص اللي كله لاتيني بيتعلَّم إنجليزي.
 *
 * النوع الراجع `java.util.Locale` مش `android.os.LocaleList`، لأنه هو اللي بياخده
 * `TextView.setTextLocale`، والـCompose بياخد نوعه هو (`androidx.compose.ui.text.intl.LocaleList`)
 * فبيتحوّل عند الاستخدام.
 *
 * The language a text is read in: a foreign document is read with its own voice.
 *
 * The app is Arabic, so a screen reader reads English text with an Arabic voice unless the text
 * itself is marked as English. Text with an Arabic letter keeps the device language; text that is
 * all Latin letters is marked English.
 *
 * The returned type is `java.util.Locale`, which is what `TextView.setTextLocale` takes; Compose
 * takes its own `androidx.compose.ui.text.intl.LocaleList`, so the value is converted at the call.
 */
object TextLocale {
    private val ARABIC = Regex("[\\u0621-\\u064A]")
    private val LATIN = Regex("[A-Za-z]")

    /** لغة قراءة النص، أو null لما النص يفضل على لغة الجهاز. */
    fun forText(text: String?): Locale? {
        if (text.isNullOrBlank()) return null
        if (ARABIC.containsMatchIn(text)) return null
        return if (LATIN.containsMatchIn(text)) Locale.ENGLISH else null
    }
}
