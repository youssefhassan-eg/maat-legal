package com.maat.legal.util

/** Arabic-Indic digits for display, e.g. 144 -> ١٤٤. Storage and search keep ASCII digits. *//**
 * هل أرقام الواجهة تتكتب لاتينية؟ بيتحدد من لغة التطبيق وقت فتح أي شاشة.
 * Whether the interface writes Western digits. It follows the app's language, set as each screen opens.
 */
object DigitStyle {
    @Volatile var western: Boolean = false
}

fun Int.toArabicDigits(): String = this.toString().toArabicDigits()

fun String.toArabicDigits(): String =
    if (DigitStyle.western) this else map { if (it in '0'..'9') ('\u0660' + (it - '0')) else it }.joinToString("")

fun toArabicDigitsOf(n: Int): String = n.toArabicDigits()
