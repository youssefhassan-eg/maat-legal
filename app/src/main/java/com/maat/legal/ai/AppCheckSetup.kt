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
     * سطر واحد في «سجل الأخطاء» لما طلب للسحابة يترفض: بيقول إن السبب الأغلب App Check، والتوكن
     * اللي محتاج يتسجل. بيتكتب مرة واحدة في الجلسة، وبس لما الرفض يكون رفض صلاحيات.
     *
     * One line in "سجل الأخطاء" when a cloud request is refused: it says the likely cause is App Check
     * and which token has to be registered. Written once per session, and only for a permission denial.
     */
    fun noteRejection(t: Throwable) {
        val ctx = appContext ?: return
        if (rejectionReported) return
        if (!isRejection(t)) return
        rejectionReported = true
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
     * المساعد مقفول في البناء ده؟ بيحصل لما App Check متوقف في نسخة الإصدار: مفيش توكن، فالسيرفر
     * هيرفض كل طلب، والشاشة بتقول الكلام ده قبل ما تبعت أي حاجة.
     */
    fun assistantBlocked(): Boolean = status == Status.RELEASE_OFF

    /**
     * سطر «سجل الأخطاء» لما الشاشة تمنع الطلب بنفسها: بيقول إن الطلب ماتبعتش أصلاً وإن السبب إن
     * App Check متوقف في الإصدار — مختلف عن سطر «الطلب اترفض» اللي بيتكتب لما السيرفر يرد.
     *
     * The "سجل الأخطاء" line for when the screen blocks the request itself: it says the request was
     * never sent and that App Check is off in the release — different from the "request refused" line
     * written when the server answers.
     */
    fun noteAssistantOff(context: android.content.Context) {
        com.maat.legal.util.ErrorLog.note(
            context, "appcheck",
            "المساعد مقفول في النسخة دي: App Check متوقف في نسخة الإصدار (مفيش توكن)، والطلب ماتبعتش. " +
                "القوانين والبحث والمذكرات شغالين."
        )
    }

    /**
     * سطر الرفض حسب الحالة: «متوقف في الإصدار» و«مفيش توكن في البناء» و«توكن مش مسجّل» تلاتة
     * مختلفين، عشان اللي بيقرا السجل يعرف المشكلة من غير تخمين.
     */
    internal fun rejectionLine(s: Status, shown: String): String = when (s) {
        Status.RELEASE_OFF ->
            "الطلب اترفض وApp Check متوقف في نسخة الإصدار: مفيش توكن في البناء، فالمساعد مش شغال " +
                "في النسخة دي. القوانين والبحث والمذكرات شغالين."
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
            Log.i(TAG, "release build: App Check provider is not installed")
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
        // نسخة إصدار: مفيش توكن ومفيش تثبيت، والسطر بيقول ده بصراحة.
        // A release: no token and no install, and the line says so plainly.
        Status.RELEASE_OFF -> listOf(
            "App Check: متوقف في نسخة الإصدار",
            "مفيش توكن ديبج في الإصدار"
        )
        // لسه مااتجرّبش أو التوكن فاضي: الحالتين معناهم إن مفيش توكن بيتكتب في السجل.
        // Not tried yet, or the token is empty: either way the log says there is no token.
        else -> listOf(
            "App Check: التثبيت فشل",
            "مفيش توكن — التطبيق هيستخدم توكن عشوائي"
        )
    }
}
