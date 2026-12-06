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
}
