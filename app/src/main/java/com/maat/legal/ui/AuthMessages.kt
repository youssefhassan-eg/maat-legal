package com.maat.legal.ui

import android.content.Context
import com.google.firebase.auth.FirebaseAuthException
import com.maat.legal.R

/**
 * رسالة فشل الدخول أو التسجيل: النص العربي اللي المستخدم بيفهمه، وبعده كود الخطأ الحقيقي
 * بين قوسين — من غير الكود ده مفيش طريقة نعرف السبب من غير logcat. والكود بيظهر دايمًا، حتى لو
 * إحنا مش عارفينه: السطر بيوصل زي ما هو، ومنه بنعرف السبب.
 */
object AuthMessages {

    // الكود الظاهر للمستخدم: كود فايربيس زي ما هو، وأي خطأ تاني ERROR_UNKNOWN. النص الإنجليزي بيتقص على DETAIL_MAX = ٦٠ حرف، والاسم الخام + نص الاستثناء بيروحوا ErrorLog بس.

    /**
     * الكود الثابت اللي بيتعرض بدل اسم كلاس جافا خام أو نص استثناء إنجليزي طويل. الاسم الخام ونص
     * الاستثناء بيتسجلوا في اللوج، فالتشخيص مش بيضيع.
     */
    const val UNKNOWN = "ERROR_UNKNOWN"

    /** أقصى طول لنص الاستثناء اللي بيبان جنب الكود: ٦٠ حرف بيتقروا ويتوصّلوا التشخيص. */
    private const val DETAIL_MAX = 60

    /** كود الخطأ اللي بيتعرض للمستخدم: كود فايربيس زي ما هو، وكود ثابت قصير لأي خطأ تاني. */
    fun code(t: Throwable): String = when (t) {
        is FirebaseAuthException -> t.errorCode.ifBlank { UNKNOWN }
        else -> UNKNOWN
    }

    /**
     * الاسم الخام للكلاس ونص الاستثناء في اللوج بس، عشان التشخيص يفضل موجود من غير ما يتقري بصوت عالي.
     * The exception's raw class name and text in the log only, so the diagnosis stays without being read
     * aloud.
     */
    private fun logRaw(activity: Context, t: Throwable) {
        com.maat.legal.util.ErrorLog.note(activity, "auth", t.javaClass.simpleName + ": " + t.message.orEmpty())
    }

    /**
     * الأكواد التلاتة دي فايربيس بترجعها لنفس الحالة: كلمة مرور غلط، أو حساب معمول بجوجل مفيش له
     * كلمة. السطر بيسمّي الحالة مرة واحدة بالكود القانوني، فالمستخدم بيشوف سطر واحد مش تلاتة.
     */
    private fun canonical(code: String): String {
        val c = code.uppercase()
        val same = c.contains("WRONG_PASSWORD") || c.contains("INVALID_CREDENTIAL") ||
            c.contains("INVALID_LOGIN_CREDENTIALS")
        return if (same) "ERROR_WRONG_PASSWORD" else code
    }

    fun describe(activity: Context, t: Throwable): String {
        // نفس السطر بيتسجل من مسار الدخول كمان، والحارس جوه بيمنع التكرار.
        // The same line is recorded from the sign-in path too; the guard inside stops a repeat.
        com.maat.legal.ai.AppCheckSetup.noteRejection(t)
        val c = code(t)
        // مش خطأ فايربيس: الاسم الخام والنص في اللوج، والقوس بياخد الكود الثابت.
        // Not a Firebase error: the raw name and text go to the log, and the bracket takes the fixed code.
        if (c == UNKNOWN) logRaw(activity, t)
        val res = line(t, c)
        val base = activity.getString(res)
        // الخطأ العام مش بيقول حاجة، فبنضيف نص الاستثناء نفسه جنب الكود.
        // The generic line says nothing, so the exception's own message is added next to the code.
        val detail = if (res == R.string.auth_failed) t.message?.take(DETAIL_MAX)?.trim().orEmpty() else ""
        val shown = canonical(c)
        return if (detail.isEmpty()) "$base ($shown)" else "$base ($shown: $detail)"
    }

    /**
     * السطر حسب كود فايربيس الحقيقي، مش حسب اسم كلاس الاستثناء. الكلاس واحد (`FirebaseAuthException`)
     * في معظم الحالات، وكل الأسباب بتوصل بنفس النوع وبكود مختلف، فمن غير قراءة الكود الشاشة مش بتفرّق
     * بين باسورد غلط وحساب مش موجود ومزوّد مقفول وحساب متوقف ومحاولات كتير ورفض App Check.
     */
    internal fun line(t: Throwable, code: String): Int {
        val c = code.uppercase()
        when {
            c.contains("NETWORK") || c.contains("UNAVAILABLE") -> return R.string.auth_need_network
            // «الحساب معمول بجوجل» بيوصل بنفس الكود: فايربيس بتقول «The password is invalid or the
            // user does not have a password»، وكود تعداد الحسابات المخفي بيغطي الحالتين في رد واحد.
            // "The account was made with Google" arrives on the same code: Firebase says "The password
            // is invalid or the user does not have a password", and the hidden-enumeration code covers
            // both cases in one answer.
            c.contains("WRONG_PASSWORD") || c.contains("INVALID_CREDENTIAL") ||
                c.contains("INVALID_LOGIN_CREDENTIALS") -> return R.string.auth_password_or_google
            c.contains("USER_NOT_FOUND") -> return R.string.auth_no_account
            c.contains("OPERATION_NOT_ALLOWED") || c.contains("INVALID_PROVIDER_ID") ->
                return R.string.auth_provider_off
            c.contains("USER_DISABLED") -> return R.string.auth_account_disabled
            c.contains("QUOTA") || c.contains("TOO_MANY") -> return R.string.auth_too_many
            c.contains("APP_NOT_AUTHORIZED") || c.contains("INVALID_API_KEY") || c.contains("APP_CHECK") ->
                return R.string.auth_app_check
            c.contains("WEAK_PASSWORD") -> return R.string.auth_weak_password
            c.contains("EMAIL_ALREADY_IN_USE") || c.contains("CREDENTIAL_ALREADY_IN_USE") ->
                return R.string.auth_email_taken
            c.contains("INVALID_EMAIL") || c.contains("BADLY_FORMATTED") -> return R.string.auth_bad_email
        }
        // مش خطأ فايربيس بكود معروف: بنرجع لاسم الكلاس، وبعدها للسطر العام ومعاه الكود والنص.
        // Not a Firebase error with a known code: fall back to the class name, then to the generic
        // line with the code and the message next to it.
        val n = t.javaClass.simpleName
        return when {
            n.contains("Network") -> R.string.auth_need_network
            t.message?.contains("badly formatted") == true -> R.string.auth_bad_email
            else -> R.string.auth_failed
        }
    }

    /**
     * فشل تحويل كود الطالب لإيميل: «مفيش كود بالرقم ده» وكوده، أو أي فشل تاني بسطوره. الكود نفسه مش
     * خطأ فايربيس، فبيتعرف من نص الاستثناء.
     */
    internal fun describeCodeLookup(activity: Context, t: Throwable): String {
        val missing = t.message == com.maat.legal.lessons.AccessCode.NOT_FOUND
        val shape = t.message == com.maat.legal.lessons.AccessCode.BAD_CODE
        return if (missing) {
            activity.getString(R.string.auth_code_not_found) + " (" + com.maat.legal.lessons.AccessCode.NOT_FOUND + ")"
        } else if (shape) {
            activity.getString(R.string.auth_code_shape) + " (" + com.maat.legal.lessons.AccessCode.BAD_CODE + ")"
        } else describe(activity, t)
    }

    /**
     * رسالة فشل الدخول بجوجل: السبب الحقيقي من كود جوجل أو من الاستثناء، وبعده الكود نفسه —
     * مش رسالة عامة تقول «حصل خطأ» وتسيب السبب في اللوج بس.
     */
    fun describeGoogle(activity: Context, t: Throwable): String {
        val status = (t as? com.google.android.gms.common.api.ApiException)?.statusCode
        val msg = t.message.orEmpty()
        val res = when {
            status == 12501 -> R.string.auth_google_cancelled
            status == 10 -> R.string.auth_google_misconfigured
            status == 7 || status == 8 -> R.string.auth_need_network
            msg == AuthGoogle.NO_WEB_CLIENT -> R.string.auth_google_misconfigured
            msg == com.maat.legal.lessons.SubmissionBackend.GOOGLE_NO_TOKEN -> R.string.auth_google_failed
            t.javaClass.simpleName.contains("Network") -> R.string.auth_need_network
            else -> R.string.auth_google_failed
        }
        // الكود اللي بين قوسين: كود جوجل لو جوجل رجّعت حالة، أو الكود الثابت اللي الاستثناء نفسه
        // شايله (زي GOOGLE_NO_WEB_CLIENT)، وأي حالة تانية بتاخد الكود الثابت العام.
        // The bracketed code: Google's status when Google returned one, or the fixed code the exception
        // itself carries (such as GOOGLE_NO_WEB_CLIENT); anything else takes the general fixed code.
        val c = when {
            status != null -> "google:$status"
            msg == AuthGoogle.NO_WEB_CLIENT -> AuthGoogle.NO_WEB_CLIENT
            msg == com.maat.legal.lessons.SubmissionBackend.GOOGLE_NO_TOKEN ->
                com.maat.legal.lessons.SubmissionBackend.GOOGLE_NO_TOKEN
            else -> code(t)
        }
        if (status == null && c == UNKNOWN) logRaw(activity, t)
        val base = activity.getString(res)
        val detail = if (res == R.string.auth_google_failed) msg.take(DETAIL_MAX).trim() else ""
        return if (detail.isEmpty()) "$base ($c)" else "$base ($c: $detail)"
    }
}
