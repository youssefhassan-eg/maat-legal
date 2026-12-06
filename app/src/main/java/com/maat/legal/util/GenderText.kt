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

    /**
     * سياق بيقرا النصوص بصيغة المؤنث لو صاحب الجهاز أنثى، وبنفس النص المذكر لو مفيش صيغة مؤنث مسجلة.
     * كل `getString` في الشاشات بيمشي من هنا، فمش محتاجين نغيّر كل سطر في كل شاشة.
     *
     * A context that reads strings in the feminine when the person on this device is female, and the
     * same masculine text when no feminine form is registered. Every `getString` on a screen goes
     * through it, so no screen has to change line by line.
     */
    @Suppress("DEPRECATION")
    fun gendered(base: Context): Context {
        if (Accounts.genderLast(base) != FEMALE) return base
        // getString وgetText على Context نهائية ومينفعش تتغطى، فالتغطية بتحصل على Resources
        // اللي Context.getString بيقرا منها أصلًا.
        // Context.getString and getText are final and cannot be overridden, so the mapping happens
        // on the Resources object that Context.getString reads from.
        val baseRes = base.resources
        val mapped = object : android.content.res.Resources(
            baseRes.assets, baseRes.displayMetrics, baseRes.configuration
        ) {
            private fun real(id: Int): Int = GenderedStrings.pairs[id] ?: id
            override fun getString(id: Int): String = super.getString(real(id))
            override fun getText(id: Int): CharSequence = super.getText(real(id))
        }
        return object : android.content.ContextWrapper(base) {
            override fun getResources(): android.content.res.Resources = mapped
        }
    }
}
