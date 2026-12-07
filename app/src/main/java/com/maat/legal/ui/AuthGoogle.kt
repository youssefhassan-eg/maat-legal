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
     * مفيش معرّف عميل ويب في الإعدادات: البلجن بيولده من `google-services.json`، ومن غيره جوجل
     * مش بيرجع توكن هوية.
     *
     * No web client id in the configuration: the plugin generates it from `google-services.json`, and
     * without it Google returns no identity token.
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
            val clientId = webClientId(activity)
            if (clientId.isEmpty()) return done(Result.failure(IllegalStateException(NO_WEB_CLIENT)))
            pending = done
            val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(clientId)
                .requestEmail()
                .build()
            activity.startActivityForResult(GoogleSignIn.getClient(activity, options).signInIntent, REQUEST_CODE)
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

    /** معرّف عميل الويب اللي بيولده بلجن جوجل من `google-services.json`. */
    /** The web client id the Google plugin generates from `google-services.json`. */
    private fun webClientId(activity: AppCompatActivity): String = try {
        val id = activity.resources.getIdentifier("default_web_client_id", "string", activity.packageName)
        if (id == 0) "" else activity.getString(id)
    } catch (e: Throwable) { "" }
}
