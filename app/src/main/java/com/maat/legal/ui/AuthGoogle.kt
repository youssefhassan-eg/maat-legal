package com.maat.legal.ui

import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.maat.legal.lessons.SubmissionBackend

/**
 * بوابة جوجل: بتفتح شاشة اختيار الحساب وبترجع توكن الهوية اللي الباك إند بيحوله لبيانات اعتماد.
 * الشاشة مش بتعرف جوجل بنفسها، فالمسار ده هو المكان الوحيد اللي بيتكلم مع جوجل.
 */
object AuthGoogle {

    /** كود طلب شاشة جوجل؛ النشاط بيسلم نتيجته من `onActivityResult`. */
    const val REQUEST_CODE = 0x6A71

    /**
     * معرّف عميل الويب بتاع التطبيق، مكتوب هنا في مكان واحد. الطلب بيتبني بيه عشان جوجل ترجع توكن
     * هوية، وفايربيز تحوّله لبيانات اعتماد. من غيره جوجل مش بترجع توكن، والدخول بيقف.
     */
    const val WEB_CLIENT_ID = "384589885325-9gm4j56llsvukfhit62f1ijs5nk0ll99.apps.googleusercontent.com"

    /**
     * كود خطأ البناء اللي مالوش معرّف عميل ويب صالح. المعرّف بقى صريح فوق، فالمسار ده مابقاش
     * بيولّده؛ الكود سايبه عشان الترجمة بتاعته في رسائل الدخول تفضل زي ما هي.
     */
    const val NO_WEB_CLIENT = "GOOGLE_NO_WEB_CLIENT"

    /**
     * المشغّل الحقيقي. الاختبارات بتحط مشغّل بيرجع توكن من غير خدمات جوجل، عشان الشاشة والمسار
     * اللي بعدها يتجربوا على جهاز الاختبار.
     */
    var launcher: ((AppCompatActivity, (Result<String>) -> Unit) -> Unit)? = null

    /** الرد اللي مستنيينه من شاشة جوجل. / The answer still awaited from Google's screen. */
    private var pending: ((Result<String>) -> Unit)? = null

    @Suppress("DEPRECATION")
    fun signIn(activity: AppCompatActivity, done: (Result<String>) -> Unit) {
        val custom = launcher
        if (custom != null) { custom(activity, done); return }
        try {
            pending = done
            activity.startActivityForResult(
                GoogleSignIn.getClient(activity, options()).signInIntent,
                REQUEST_CODE
            )
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /**
     * نتيجة شاشة جوجل. بترجع true لو الطلب بتاعنا، عشان النشاط يعرف إنه اتستهلك.
     * لو المستخدم قفل الشاشة، جوجل بترجع استثناء بكود الإلغاء، والشاشة بتقول السبب.
     */
    fun onActivityResult(activity: AppCompatActivity, requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQUEST_CODE) return false
        val done = pending ?: return true
        pending = null
        try {
            GoogleSignIn.getSignedInAccountFromIntent(data).addOnCompleteListener { t ->
                val account = if (t.isSuccessful) t.result else null
                val token = account?.idToken
                if (!token.isNullOrEmpty()) done(Result.success(token))
                else done(Result.failure(t.exception ?: IllegalStateException(SubmissionBackend.GOOGLE_NO_TOKEN)))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
        return true
    }

    /**
     * الطلب اللي بيتفتح بيه اختيار الحساب: توكن هوية بمعرّف عميل الويب بتاع التطبيق، والبريد كمان.
     * The request that opens the account chooser: an identity token with the app's own web client id,
     * plus the address.
     */
    internal fun options(): GoogleSignInOptions = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestIdToken(WEB_CLIENT_ID)
        .requestEmail()
        .build()
}
