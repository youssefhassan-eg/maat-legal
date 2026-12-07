package com.maat.legal.ui

import android.content.Context
import com.google.firebase.auth.FirebaseAuthException
import com.maat.legal.R

/**
 * رسالة فشل الدخول أو التسجيل: النص العربي اللي المستخدم بيفهمه، وبعده كود الخطأ الحقيقي
 * بين قوسين — من غير الكود ده مفيش طريقة نعرف السبب من غير logcat.
 *
 * The sign-in/sign-up failure line: the Arabic wording the user understands, followed by the real
 * error code in brackets. Without that code there is no way to tell the cause without logcat.
 */
object AuthMessages {

    /** كود الخطأ كما رجّعه Firebase، أو اسم نوع الاستثناء لو مش خطأ Firebase. */
    /** The error code Firebase returned, or the exception type when it is not a Firebase error. */
    fun code(t: Throwable): String = when (t) {
        is FirebaseAuthException -> t.errorCode.ifBlank { t.javaClass.simpleName }
        else -> t.javaClass.simpleName
    }

    fun describe(activity: Context, t: Throwable): String {
        // نفس السطر بيتسجل من مسار الدخول كمان، والحارس جوه بيمنع التكرار.
        // The same line is recorded from the sign-in path too; the guard inside stops a repeat.
        com.maat.legal.ai.AppCheckSetup.noteRejection(t)
        val n = t.javaClass.simpleName
        val res = when {
            n.contains("Network") -> R.string.auth_need_network
            n.contains("WeakPassword") -> R.string.auth_weak_password
            n.contains("UserCollision") -> R.string.auth_email_taken
            n.contains("InvalidCredentials") || n.contains("InvalidUser") -> R.string.auth_bad_credentials
            t.message?.contains("badly formatted") == true -> R.string.auth_bad_email
            else -> R.string.auth_failed
        }
        val c = code(t)
        val base = activity.getString(res)
        // الخطأ العام مش بيقول حاجة، فبنضيف نص الاستثناء نفسه جنب الكود.
        // The generic line says nothing, so the exception's own message is added next to the code.
        val detail = if (res == R.string.auth_failed) t.message?.take(120)?.trim().orEmpty() else ""
        return if (detail.isEmpty()) "$base ($c)" else "$base ($c: $detail)"
    }

    /**
     * رسالة فشل الدخول بجوجل: السبب الحقيقي من كود جوجل أو من الاستثناء، وبعده الكود نفسه —
     * مش رسالة عامة تقول «حصل خطأ» وتسيب السبب في اللوج بس.
     *
     * Google's sign-in failure line: the real reason from Google's code or from the exception, then
     * the code itself — not a generic "something went wrong" that leaves the cause in the log alone.
     */
    fun describeGoogle(activity: Context, t: Throwable): String {
        val status = (t as? com.google.android.gms.common.api.ApiException)?.statusCode
        val msg = t.message.orEmpty()
        val res = when {
            status == 12501 -> R.string.auth_google_cancelled
            status == 10 -> R.string.auth_google_misconfigured
            status == 7 || status == 8 -> R.string.auth_need_network
            msg == com.maat.legal.lessons.SubmissionBackend.GOOGLE_NO_WEB_CLIENT -> R.string.auth_google_misconfigured
            msg == com.maat.legal.lessons.SubmissionBackend.GOOGLE_NO_TOKEN -> R.string.auth_google_failed
            t.javaClass.simpleName.contains("Network") -> R.string.auth_need_network
            else -> R.string.auth_google_failed
        }
        val c = if (status != null) "google:$status" else code(t)
        val base = activity.getString(res)
        val detail = if (res == R.string.auth_google_failed) msg.take(120).trim() else ""
        return if (detail.isEmpty()) "$base ($c)" else "$base ($c: $detail)"
    }
}
