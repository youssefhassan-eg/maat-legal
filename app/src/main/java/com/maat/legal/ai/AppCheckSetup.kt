package com.maat.legal.ai

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProvider
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.AppCheckToken
import com.google.firebase.appcheck.FirebaseAppCheck
import com.maat.legal.BuildConfig

/**
 * App Check بتوكن الـdebug: فايربيس فعّلت الإنفاذ على Firebase AI Logic، فلازم التطبيق يبعت توكن
 * قبل أي نداء لـGemini. التوكن بييجي من الـbuild (secret عند الناشر) ومش مكتوب في الكود،
 * ووقت انتهائه ساعة من الآن.
 *
 * App Check with the debug token: Firebase enforces it on Firebase AI Logic, so the app has to send a
 * token before any Gemini call. The token comes from the build (a secret on the publisher's side),
 * never from the code, and it expires an hour from now.
 */
object AppCheckSetup {
    private const val LIFETIME_MS = 60L * 60L * 1000L

    /** التوكن اللي جاي من البناء، أو نص فاضي لما مفيش. / The token from the build, or empty when there is none. */
    fun token(): String = BuildConfig.MAAT_APP_CHECK_DEBUG_TOKEN.trim()

    /**
     * بيثبت الـfactory قبل أي استخدام لـFirebase. توكن فاضي معناه مفيش تثبيت ومفيش انتظار،
     * والتطبيق بيكمل عادي. بيرجع true لو اتثبت فعلًا.
     *
     * Installs the factory before any Firebase use. An empty token means no install and no waiting,
     * and the app carries on. Returns true when it was installed.
     */
    fun install(token: String = token()): Boolean {
        if (token.isEmpty()) return false
        return try {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(factory(token))
            true
        } catch (e: Throwable) {
            // تثبيت فاشل مش بيمنع فتح التطبيق؛ الشات هو اللي هيرجّع رسالة واضحة لو احتاج التوكن.
            // A failed install never stops the app opening; the chat returns a clear line if it needs the token.
            false
        }
    }

    internal fun factory(token: String): AppCheckProviderFactory = object : AppCheckProviderFactory {
        override fun create(app: FirebaseApp): AppCheckProvider = object : AppCheckProvider {
            override fun getToken(): Task<AppCheckToken> = tokenTask(token)
        }
    }

    /** التوكن بوقت انتهائه، مفصولة عن الـfactory عشان الاختبار يقدر يفحصها من غير FirebaseApp. */
    /** The token with its expiry, kept apart from the factory so a test can check it without FirebaseApp. */
    internal fun tokenTask(token: String): Task<AppCheckToken> =
        System.currentTimeMillis().let { now ->
            Tasks.forResult<AppCheckToken>(object : AppCheckToken() {
                override fun getToken(): String = token
                override fun getExpireTimeMillis(): Long = now + LIFETIME_MS
            })
        }
}
