package com.maat.legal.util

import com.maat.legal.R
import com.maat.legal.lessons.AccessCode

/**
 * نص نوع الكود اللي بيتعرض جنب الرقم في كل الشاشات. الدكتور طلب النوع بالإنجليزي دايماً، في كل
 * اللغات، فالقيمة في values هي نفسها اللي في values-en: student وteacher وgraduate.
 * والصفر معناه نوع مش معروف، وساعتها الشاشة بتقول سطرها القديم بدل ما تخترع نوع.
 *
 * The label of a code's type as every screen shows it next to the number. The doctor asked for the
 * type in English always, in every language, so the value in values is the same one in values-en:
 * student, teacher and graduate. Zero means an unknown type, and the screen then falls back to its
 * old line instead of inventing a type.
 */
fun codeTypeLabelRes(type: String): Int = when (type) {
    AccessCode.TYPE_STUDENT -> R.string.code_type_student
    AccessCode.TYPE_GRADUATE -> R.string.code_type_graduate
    AccessCode.TYPE_TEACHER -> R.string.code_type_teacher
    else -> 0
}
