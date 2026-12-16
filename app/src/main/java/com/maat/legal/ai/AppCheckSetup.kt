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
    enum class Status { NOT_TRIED, INSTALLED, NO_TOKEN, FAILED, RELEASE_OFF }

    @Volatile
    var status: Status = Status.NOT_TRIED
        private set

    /**
     * أول أربع حروف وآخر أربع من التوكن، والوسط مقنّع. التوكن الكامل بيتطبع في سطر الرفض في نسخة
     * الـdebug بس، عشان يتسجل في الكونسول؛ وفي نسخة الإصدار المقنّع بس، والتوكن الكامل مابيوصلش
     * لا لتقرير الأخطاء ولا لسجل الانهيار.
     */
    @Volatile
    private var maskedToken: String = ""

    /** سبب فشل التثبيت بكلمات قليلة، أو نص فاضي لما مفيش فشل. */
    @Volatile
    private var failure: String = ""

    /**
     * بينضّف القيمة اللي جاية من البناء قبل أي استخدام: بيلغي علامات التنصيص والمسافات وسطور جديدة
     * والبايت المقدّم للـUTF-8 والمسافات الصفرية، عشان اللي يوصل للسيرفر يبقى التوكن نفسه بالحرف.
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

    /** سياق التطبيق للتسجيل في «سجل الأخطاء»؛ بيتظبط مرة واحدة في MaatApp.onCreate. */
    /** The application context used to write into "سجل الأخطاء"; set once in MaatApp.onCreate. */
    @Volatile
    private var appContext: android.content.Context? = null

    /** حارس: سطر الرفض بيتكتب مرة واحدة في الجلسة، ومش بيتصفّر لما التوكن يتجدّد. */
    @Volatile
    private var rejectionReported = false

    fun bind(context: android.content.Context) {
        appContext = context.applicationContext
    }

    /**
     * سطر واحد في «سجل الأخطاء» لما طلب للسحابة يترفض، بيتكتب مرة واحدة في الجلسة وبس لما الرفض يكون
     * رفض صلاحيات. في الـdebug بيقول إن السبب الأغلب App Check والتوكن اللي محتاج يتسجل؛ وفي نسخة
     * الإصدار سطر قصير من غير كلام عن App Check، والأثر الحقيقي في اللوج للمطورين.
     *
     * One line in "سجل الأخطاء" when a cloud request is refused, written once per session and only for
     * a permission denial. In debug it names App Check as the likely cause and the token to register;
     * in a release it is one short line with no App Check wording, and the real trace is in the log
     * for the developers.
     */
    fun noteRejection(t: Throwable) {
        val ctx = appContext ?: return
        if (rejectionReported) return
        if (!isRejection(t)) return
        rejectionReported = true
        // نسخة إصدار: App Check مش بينفّذ، فالتوكن مش السبب. الأثر ده للمطورين في اللوج بس.
        // A release: App Check is not enforced, so the token is not the cause. This trace is for the
        // developers in the log only.
        if (status == Status.RELEASE_OFF) {
            Log.i(TAG, "a request was refused in a release build; App Check is not enforced there, so the debug token is not the cause")
        }
        // التوكن كامل في الـdebug عشان يتسجل، ومقنّع في الإصدار.
        // The token is whole in a debug build so it can be registered, and masked in a release.
        val value = token()
        val shown = if (BuildConfig.DEBUG && value.isNotEmpty()) value else masked(value)
        com.maat.legal.util.ErrorLog.note(ctx, "appcheck", rejectionLine(status, shown))
    }

    /**
     * هل الخطأ رفض من الخدمة (صلاحيات أو App Check) مش مشكلة شبكة؟ بيدوّر في سلسلة الأسباب كلها،
     * لأن الـSDK بيلف الخطأ الأصلي جوه واحد تاني، والرسالة الخام عمرها ما بتوصل للمستخدم.
     */
    fun isRejection(t: Throwable): Boolean {
        var c: Throwable? = t
        var depth = 0
        while (c != null && depth < 8) {
            val m = c.message.orEmpty()
            if (m.contains("PERMISSION_DENIED") ||
                m.contains("Missing or insufficient permissions") ||
                m.contains("UNAUTHENTICATED") ||
                m.contains("App Check", true) ||
                m.contains("AppCheck", true)
            ) return true
            c = c.cause
            depth++
        }
        return false
    }

    /**
     * سطر الرفض حسب الحالة: في نسخة الإصدار سطر قصير من غير أي كلام عن App Check (لأنه مش بينفّذ
     * فيها، فالتوكن مش السبب)، وفي الـdebug «مفيش توكن في البناء» و«توكن مش مسجّل» مختلفين عشان
     * اللي بيقرا السجل يعرف المشكلة من غير تخمين.
     *
     * The refusal line by state: in a release it is one short line with no App Check wording at all
     * (App Check is not enforced there, so the token is not the cause); in debug, "no token in the
     * build" and "token not registered" are different so the reader of the log can tell them apart.
     */
    internal fun rejectionLine(s: Status, shown: String): String = when (s) {
        // نسخة إصدار: App Check مش بينفّذ فيها، فالتوكن مش هو السبب، ومفيش طلبات هتترفض بسببه.
        // الطالب مابيشوفش كلام عن App Check خالص؛ الأثر الحقيقي بيتكتب في اللوج للمطورين.
        // A release: App Check is not enforced there, so the token is not the cause and nothing is
        // refused because of it. The student sees no App Check wording at all; the real trace goes
        // to the log for the developers.
        Status.RELEASE_OFF ->
            "الطلب اترفض. لو اتكرر معاك، ابعت سجل الأخطاء من الإعدادات."
        Status.NO_TOKEN ->
            "مفيش توكن App Check في البناء، فكل طلب للسحابة هيترفض. " +
                "ابعت البناء بـ-PMAAT_APP_CHECK_DEBUG_TOKEN=<token>."
        else ->
            "الطلب اترفض (PERMISSION_DENIED) والسبب على الأغلب App Check: التوكن $shown مش مسجّل. " +
                "سجّله في Firebase console ← App Check ← Apps ← Manage debug tokens، وبعدها اقفل التطبيق وافتحه."
    }

    /**
     * بيثبت الـfactory قبل أي استخدام لـFirebase. توكن فاضي معناه مفيش تثبيت ومفيش انتظار،
     * والتطبيق بيكمل عادي. بيرجع true لو اتثبت فعلًا.
     */
    fun install(token: String = token()): Boolean {
        // نسخة الإصدار مالهاش توكن ديبج ومش بتثبت مزوّد App Check خالص. تثبيت توكن ديبج في
        // الإصدار معناه إن التوكن بيتوزع مع التطبيق لكل اللي ينزّله.
        // A release has no debug token and never installs an App Check provider at all. Installing a
        // debug token in a release would ship that token to everyone who downloads the app.
        if (!BuildConfig.DEBUG) {
            status = Status.RELEASE_OFF
            failure = ""
            Log.i(TAG, "release build: App Check is not enforced, so no provider is installed")
            return false
        }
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
    internal fun tokenTask(token: String): Task<AppCheckToken> =
        System.currentTimeMillis().let { now ->
            Tasks.forResult<AppCheckToken>(object : AppCheckToken() {
                override fun getToken(): String = token
                override fun getExpireTimeMillis(): Long = now + LIFETIME_MS
            })
        }

    /**
     * السطور اللي بتتكتب في «سجل الأخطاء» مرة واحدة عند بدء التطبيق، عشان اللي بيستخدم قارئ الشاشة
     * يعرف حالة App Check من غير كمبيوتر ولا logcat. مفيش توكن كامل في أي سطر. وفي نسخة الإصدار
     * مفيش سطور خالص: الطالب مابيشوفش كلام عن App Check، والأثر بيتكتب في اللوج للمطورين بس.
     *
     * The lines written into "سجل الأخطاء" once at app start, so a screen-reader user learns App Check's
     * state without a computer or logcat. No line carries the full token. A release writes no line at
     * all: the student sees no App Check wording, and the trace goes to the log for the developers.
     */
    fun diagnosticLines(): List<String> = linesFor(status)

    /** نفس السطور لحالة معيّنة، عشان الاختبار يفحص حالة الإصدار من غير بناء إصدار. */
    /** The same lines for a given state, so a test can check the release state without a release build. */
    internal fun linesFor(s: Status): List<String> = when (s) {
        Status.INSTALLED -> listOf(
            "App Check: التثبيت نجح",
            "التوكن: " + maskedToken
        )
        Status.FAILED -> listOf(
            "App Check: التثبيت فشل",
            "السبب: " + failure,
            "مفيش توكن — التطبيق هيستخدم توكن عشوائي"
        )
        // نسخة إصدار: مفيش حاجة تتعرض للطالب. الحالة والأثر بيتكتبوا في اللوج للمطورين بس،
        // والطالب مش محتاج يعرف حاجة عن App Check ومفيش حاجة هتترفض.
        // A release: nothing is shown to the student. The state and the trace go to the log for the
        // developers only; the student needs to know nothing about App Check and nothing is refused.
        Status.RELEASE_OFF -> emptyList()
        // لسه مااتجرّبش أو التوكن فاضي: الحالتين معناهم إن مفيش توكن بيتكتب في السجل.
        // Not tried yet, or the token is empty: either way the log says there is no token.
        else -> listOf(
            "App Check: التثبيت فشل",
            "مفيش توكن — التطبيق هيستخدم توكن عشوائي"
        )
    }
}
