package com.maat.legal.util

import android.content.Context
import com.maat.legal.R

/**
 * Display-time handling of {{TOKEN}} slots. The stored template JSON keeps the
 * raw tokens. Anything shown or read aloud gets a spoken Arabic label such as
 * [اسم الجهة] instead, so TalkBack never reads "قوسين معقوفين ORGANIZATION".
 */
object MemoText {

    private val TOKEN = Regex("\\{\\{\\s*([A-Z_]+)\\s*\\}\\}")

    private fun labelRes(key: String): Int? = when (key) {
        "RECIPIENT" -> R.string.ph_recipient
        "SENDER_NAME" -> R.string.ph_sender_name
        "SENDER_CAPACITY" -> R.string.ph_sender_capacity
        "ORGANIZATION" -> R.string.ph_organization
        "FACTS" -> R.string.ph_facts
        "LEGAL_ARTICLES" -> R.string.ph_articles
        "DATE_PREFIX" -> R.string.ph_date_prefix
        "DATE_FULL" -> R.string.ph_date
        else -> null
    }

    /** Replaces every token with its spoken label in brackets, e.g. [الوقائع]. */
    fun spoken(context: Context, template: String): String = fill(context, template, emptyMap())

    /** Fills tokens from [values]; blank or missing values become the spoken label. */
    fun fill(context: Context, template: String, values: Map<String, String>): String =
        TOKEN.replace(template) { m ->
            val key = m.groupValues[1]
            val v = values[key]?.trim().orEmpty()
            if (v.isNotEmpty()) v else {
                val res = labelRes(key)
                if (res != null) "[" + context.getString(res) + "]" else "[...]"
            }
        }
}
