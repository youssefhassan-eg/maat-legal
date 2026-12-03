package com.maat.legal.util

/** Arabic-Indic digits for display, e.g. 144 -> ١٤٤. Storage and search keep ASCII digits. */
fun Int.toArabicDigits(): String = this.toString().toArabicDigits()

fun String.toArabicDigits(): String = map { if (it in '0'..'9') ('\u0660' + (it - '0')) else it }.joinToString("")

fun toArabicDigitsOf(n: Int): String = n.toArabicDigits()
