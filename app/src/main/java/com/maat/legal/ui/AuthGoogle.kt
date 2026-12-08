package com.maat.legal.ui

import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.maat.legal.lessons.SubmissionBackend

/**
 * بوابة جوجل: بتفتح شاشة اختيار الحساب وبترجع توكن الهوية اللي الباك إند بيحوله لبيانات اعتماد.
 * الشاشة مش بتعرف جوجل بنفسها، فالمسار ده هو المكان الوحيد اللي بيتكلم مع جوجل.
 *
 * The Google gateway: it opens the account chooser and returns the identity token the backend turns
 * into a credential. The screen does not know Google itself, so this path is the only place that
 * talks to Google.
 */
object AuthGoogle {

    /** كود طلب شاشة جوجل؛ النشاط بيسلم نتيجته من `onActivityResult`. */
    /** The request code of Google's screen; the activity hands its answer back from `onActivityResult`. */
    const val REQUEST_CODE = 0x6A71

    /**
     * معرّف عميل الويب بتاع التطبيق، مكتوب هنا في مكان واحد. الطلب بيتبني بيه عشان جوجل ترجع توكن
     * هوية، وفايربيز تحوّله لبيانات اعتماد. من غيره جوجل مش بترجع توكن، والدخول بيقف.
     *
     * The app's own web client id, written here in one place. The request is built with it so Google
     * returns an identity token and Firebase turns it into a credential. Without it Google returns no
     * token and sign-in stops.
     */
    const val WEB_CLIENT_ID = "384589885325-9gm4j56llsvukfhit62f1ijs5nk0ll99.apps.googleusercontent.com"

    /**
     * كود خطأ البناء اللي مالوش معرّف عميل ويب صالح. المعرّف بقى صريح فوق، فالمسار ده مابقاش
     * بيولّده؛ الكود سايبه عشان الترجمة بتاعته في رسائل الدخول تفضل زي ما هي.
     *
     * The error code for a build with no usable web client id. The id is explicit above now, so this
     * path no longer produces it; the code stays so its sign-in message keeps reading the same.
     */
    const val NO_WEB_CLIENT = "GOOGLE_NO_WEB_CLIENT"

    /**
     * المشغّل الحقيقي. الاختبارات بتحط مشغّل بيرجع توكن من غير خدمات جوجل، عشان الشاشة والمسار
     * اللي بعدها يتجربوا على جهاز الاختبار.
     *
     * The real launcher. Tests set a launcher that returns a token without Google's services, so the
     * screen and the path after it can be exercised on the test device.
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
     *
     * Google's answer. It returns true when the request was ours, so the activity knows it was
     * consumed. When the person closed the screen, Google returns an exception with the cancel code,
     * and the screen says that reason.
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
