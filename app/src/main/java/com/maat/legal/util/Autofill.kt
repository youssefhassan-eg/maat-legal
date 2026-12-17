package com.maat.legal.util

import android.os.Build
import android.view.View
import android.widget.EditText

/**
 * خانات الحساب بتتقبل الملء من مدير كلمات المرور: الخانة لازم تقول إنها بريد أو كلمة مرور، وإلا
 * النظام مش بيعرض اقتراح ولا بيملا. الخاصيتين دول بيتظبطوا من إصدار 26 وبعدها، وminSdk هنا 24،
 * فالأقدم بيكمل زي ما هو من غير ملء.
 */
object Autofill {

    /** خانة البريد: بتتقبل الملء كبريد وكاسم مستخدم، لأن مدير كلمات المرور بيحفظ الاتنين. */
    fun email(v: EditText) = hints(v, View.AUTOFILL_HINT_EMAIL_ADDRESS, View.AUTOFILL_HINT_USERNAME)

    fun password(v: EditText) = hints(v, View.AUTOFILL_HINT_PASSWORD)

    fun name(v: EditText) = hints(v, View.AUTOFILL_HINT_NAME)

    /**
     * التظبيط نفسه. أي استثناء بيتاكل هنا: خانة من غير ملء أحسن من شاشة بتقف عند فتحها.
     */
    private fun hints(v: EditText, vararg values: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            v.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
            v.setAutofillHints(*values)
        } catch (e: Throwable) {
            // تلميح الملء التلقائي تحسين عرض؛ فشله مش عطل بيخص المستخدم.
            // An autofill hint is a display nicety; failing is not a fault the user sees.
        }
    }
}
