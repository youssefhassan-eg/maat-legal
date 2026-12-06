package com.maat.legal.util

import android.content.Context
import com.maat.legal.lessons.Accounts

/**
 * طبقة النصوص الواحدة: أي كلمة في التطبيق بتتغير حسب النوع بتتاخد من هنا، مش من كل شاشة لوحدها.
 * المذكر هو الاحتياطي لما المستند قديم أو ناقص أو مفيش حساب مسجل.
 *
 * The one text layer: every word in the app that changes with the person's gender is picked here,
 * never in each screen on its own. The masculine is the fallback when the document is old, missing
 * the field, or nobody is signed in.
 */
object GenderText {
    const val MALE = "male"
    const val FEMALE = "female"

    /** النوع المحفوظ للحساب: male أو female. / The stored gender of the account: male or female. */
    fun of(context: Context, uid: String?): String = Accounts.gender(context, uid)

    fun isFemale(context: Context, uid: String?): Boolean = of(context, uid) == FEMALE

    /**
     * الصيغة الصح من نصين مسجلين في strings.xml.
     * The right form of two strings registered in strings.xml.
     */
    fun pick(context: Context, uid: String?, maleRes: Int, femaleRes: Int): String =
        context.getString(if (isFemale(context, uid)) femaleRes else maleRes)
}
