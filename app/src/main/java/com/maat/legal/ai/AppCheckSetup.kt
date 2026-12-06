package com.maat.legal.ai

import android.util.Log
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
 * قبل أي نداء لـGemini. التوكن بييجي من الـbuild (secret عند الناشر) ومش مكتوب في الكود.
 *
 * مدة التوكن خمسون دقيقة، مش ستون: سقف توكن الـdebug ساعة، والتوكن اللي بيقف على السقف بالظبط
 * السيرفر بيقبله كمنتهي، فبنسيب عشر دقايق أمان.
 *
 * App Check with the debug token: Firebase enforces it on Firebase AI Logic, so the app has to send a
 * token before any Gemini call. The token comes from the build (a secret on the publisher's side),
 * never from the code.
 *
 * The token lives fifty minutes, not sixty: a debug token lasts an hour at most, and one sitting
 * exactly on that ceiling is accepted as expired, so ten minutes of margin stay in hand.
 */
object AppCheckSetup {
    private const val TAG = "MaatAppCheck"

    /** خمسون دقيقة. / Fifty minutes. */
    internal const val LIFETIME_MS = 50L * 60L * 1000L

    /** حالة آخر تثبيت، عشان سطر التشخيص يقول الحقيقة. / The last install's state, so the diagnosis is truthful. */
    enum class Status { NOT_TRIED, INSTALLED, NO_TOKEN, FAILED }

    @Volatile
    var status: Status = Status.NOT_TRIED
        private set

    /** أول أربع حروف وآخر أربع من التوكن، والوسط مقنّع. التوكن الكامل مش بيتخزن هنا ولا بيتطبع. */
    /** The token's first and last four characters with the middle masked; the full token is never kept or logged. */
    @Volatile
    private var maskedToken: String = ""

    /** سبب فشل التثبيت بكلمات قليلة، أو نص فاضي لما مفيش فشل. */
    /** Why the install failed, in a few words, or empty when nothing failed. */
    @Volatile
    private var failure: String = ""

    /**
     * بينضّف القيمة اللي جاية من البناء قبل أي استخدام: بيلغي علامات التنصيص والمسافات وسطور جديدة
     * والبايت المقدّم للـUTF-8 والمسافات الصفرية، عشان اللي يوصل للسيرفر يبقى التوكن نفسه بالحرف.
     *
     * Cleans the value that comes from the build before it is used: it drops quote marks, whitespace,
     * newlines, the UTF-8 byte-order mark and zero-width spaces, so what reaches the server is the
     * token itself, character for character.
     */
    fun clean(raw: String): String {
        val out = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '"' || ch == '\'' -> Unit
                ch == '\uFEFF' || ch == '\u200B' || ch == '\u200C' || ch == '\u200D' -> Unit
                ch == '\u00A0' || ch.isWhitespace() -> Unit
                ch.code < 0x20 || ch.code == 0x7F -> Unit
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    /** التوكن اللي جاي من البناء بعد التنضيف، أو نص فاضي لما مفيش. */
    /** The token from the build after cleaning, or empty when there is none. */
    fun token(): String = clean(BuildConfig.MAAT_APP_CHECK_DEBUG_TOKEN)

    /**
     * أول أربع حروف وآخر أربع، والوسط نجوم. توكن أقصر من تسع حروف بيتقنّع كله.
     * The first four characters and the last four, with stars in between. A token shorter than nine
     * characters is masked whole.
     */
    fun masked(token: String): String {
        val t = clean(token)
        if (t.length < 9) return "****"
        return t.take(4) + "****" + t.takeLast(4)
    }

    /**
     * بيثبت الـfactory قبل أي استخدام لـFirebase. توكن فاضي معناه مفيش تثبيت ومفيش انتظار،
     * والتطبيق بيكمل عادي. بيرجع true لو اتثبت فعلًا.
     *
     * Installs the factory before any Firebase use. An empty token means no install and no waiting,
     * and the app carries on. Returns true when it was installed.
     */
    fun install(token: String = token()): Boolean {
        val value = clean(token)
        maskedToken = masked(value)
        if (value.isEmpty()) {
            status = Status.NO_TOKEN
            failure = ""
            // مفيش توكن في البناء: مفيش تثبيت، وفايربيس هتولّد توكن عشوائي بنفسها والسيرفر هيرفضه.
            // No token in the build: nothing is installed, Firebase makes up its own random token and
            // the server refuses it. The token itself never reaches the log.
            Log.w(TAG, "no App Check token in the build; Firebase falls back to its own token")
            return false
        }
        return try {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(factory(value))
            status = Status.INSTALLED
            failure = ""
            Log.i(TAG, "App Check provider installed, token " + maskedToken + ", life 50 min")
            true
        } catch (e: Throwable) {
            // تثبيت فاشل مش بيمنع فتح التطبيق؛ الشات هو اللي هيرجّع رسالة واضحة لو احتاج التوكن.
            // A failed install never stops the app opening; the chat returns a clear line if it needs the token.
            status = Status.FAILED
            failure = e.javaClass.simpleName +
                (e.message?.let { ": " + it.replace('\n', ' ').take(80) } ?: "")
            Log.w(TAG, "App Check install failed: " + failure)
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

    /**
     * السطور اللي بتتكتب في «سجل الأخطاء» مرة واحدة عند بدء التطبيق، عشان اللي بيستخدم قارئ الشاشة
     * يعرف حالة App Check من غير كمبيوتر ولا logcat. مفيش توكن كامل في أي سطر.
     *
     * The lines written into "سجل الأخطاء" once at app start, so a screen-reader user learns App Check's
     * state without a computer or logcat. No line carries the full token.
     */
    fun diagnosticLines(): List<String> = when (status) {
        Status.INSTALLED -> listOf(
            "App Check: التثبيت نجح",
            "التوكن: " + maskedToken
        )
        Status.FAILED -> listOf(
            "App Check: التثبيت فشل",
            "السبب: " + failure,
            "مفيش توكن — التطبيق هيستخدم توكن عشوائي"
        )
        // لسه مااتجرّبش أو التوكن فاضي: الحالتين معناهم إن مفيش توكن بيتكتب في السجل.
        // Not tried yet, or the token is empty: either way the log says there is no token.
        else -> listOf(
            "App Check: التثبيت فشل",
            "مفيش توكن — التطبيق هيستخدم توكن عشوائي"
        )
    }
}
