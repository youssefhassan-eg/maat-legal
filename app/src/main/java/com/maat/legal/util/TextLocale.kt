package com.maat.legal.util

import android.os.LocaleList
import java.util.Locale

/**
 * لغة النص اللي بيتقرا: الوثيقة الأجنبية بتتقرا بصوت لغتها.
 *
 * التطبيق عربي، فقارئ الشاشة بيقرا أي نص إنجليزي بصوت عربي إلا لو النص نفسه معلَّم بإنه إنجليزي.
 * النص اللي فيه حرف عربي بيفضل على لغة الجهاز زي ما هو؛ والنص اللي كله لاتيني بيتعلَّم إنجليزي.
 *
 * The language a text is read in: a foreign document is read with its own voice.
 *
 * The app is Arabic, so a screen reader reads English text with an Arabic voice unless the text
 * itself is marked as English. Text with an Arabic letter keeps the device language; text that is
 * all Latin letters is marked English.
 */
object TextLocale {
    private val ARABIC = Regex("[\\u0621-\\u064A]")
    private val LATIN = Regex("[A-Za-z]")

    /** لغة القراءة للنص، أو null لما النص يفضل على لغة الجهاز. */
    fun forText(text: String?): LocaleList? {
        if (text.isNullOrBlank()) return null
        if (ARABIC.containsMatchIn(text)) return null
        return if (LATIN.containsMatchIn(text)) LocaleList(Locale.ENGLISH) else null
    }
}
