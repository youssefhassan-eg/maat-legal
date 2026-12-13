package com.maat.legal.data

import android.content.Context
import com.maat.legal.util.ThemeManager

/**
 * إعدادات المستخدم: نسخة محلية بتتقرا فورًا، والنسخة اللي على Firebase هي المصدر.
 * The user's settings: a local copy read instantly, and the Firebase copy that is the source.
 *
 * التطبيق أوفلاين-فرست، فالشاشة بتقرا من هنا على طول وبتبعت لـFirebase في الخلفية. لو النت راح،
 * الإعدادات بتفضل زي ما هي على الجهاز، وأول ما يرجع بتترفع تاني.
 * The app is offline-first, so the screen reads here immediately and pushes to Firebase in the
 * background. With no network the settings stay as they are on the device, and the push happens
 * once the network is back.
 */
object SettingsStore {
    private const val PREFS = "maat_user_settings"
    private const val K_LANGUAGE = "language"
    private const val K_GOVERNORATE = "governorate"
    private const val K_UNIVERSITY = "university"
    private const val K_FACULTY = "faculty"
    private const val K_THEME = "theme"
    private const val K_APP_THEME = "app_theme"
    private const val K_FONT_STEP = "font_step"
    private const val K_FONT_SCALE = "font_scale"
    /** وقت آخر تغيير لحجم الخط، بيتنشر مع المقياس عشان الجهازين يتفقوا مين الأحدث. */
    /** When the text size last changed, published with the scale so the two devices agree who is newer. */
    private const val K_FONT_SCALE_AT = "font_scale_at"
    private const val K_FONT_FAMILY = "font_family"
    private const val K_FONT_WEIGHT = "font_weight"
    private const val K_LISTED = "listed_in_directory"
    private const val K_CALL_RINGTONE = "call_ringtone_uri"
    private const val K_CALL_RINGTONE_NAME = "call_ringtone_name"
    private const val K_CALL_VIBRATE = "call_vibrate"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** الإعدادات المحلية، والافتراضي كحلي وحجم متوسط ولغة عربي. */
    fun load(c: Context): UserSettings {
        val p = prefs(c)
        return UserSettings(
            language = p.getString(K_LANGUAGE, UserSettings.AR) ?: UserSettings.AR,
            // مكان الدراسة مابيتقراش من مخزن الجهاز خالص: مصدره مستند الحساب في فايربيز، واللي
            // على الجهاز (لو فيه) بيبقى بتاع حساب تاني ومابيدخلش الشاشة.
            // The study place is never read from the device store: its source is the account document
            // in Firebase, and what the device holds belongs to another account.
            governorate = "",
            university = "",
            faculty = "",
            themeKey = p.getString(K_THEME, ThemeManager.themeKey(c)) ?:ThemeManager.themeKey(c),
            appTheme = p.getString(K_APP_THEME, ThemeManager.mode(c)) ?: ThemeManager.mode(c),
            fontStep = p.getInt(K_FONT_STEP, ThemeManager.fontStep(c)),
            // المقياس المستمر اللي الجهاز شغال بيه فعلًا: المحفوظ هنا، وإلا اللي في مخزن الشكل، وإلا
            // درجة الخط. كده اللقطة دايمًا شايلة الحجم الحقيقي.
            // The continuous scale the device is really using: the one saved here, otherwise the one
            // in the look store, otherwise the text step. The snapshot always carries the real size.
            fontScale = p.getFloat(K_FONT_SCALE, 0f).let { if (it > 0f) it else ThemeManager.fontScaleValue(c) },
            fontFamily = p.getString(K_FONT_FAMILY, UserSettings.FONT_DEFAULT) ?:UserSettings.FONT_DEFAULT,
            fontWeight = p.getString(K_FONT_WEIGHT, UserSettings.WEIGHT_NORMAL) ?:UserSettings.WEIGHT_NORMAL
        )
    }

    /**
     * الظهور في دليل الطلبة: مقفول افتراضيًا، والطالب هو اللي بيفتحه بنفسه.
     * Showing up in the student directory: off by default, and the student turns it on themselves.
     */
    fun listedInDirectory(c: Context): Boolean = prefs(c).getBoolean(K_LISTED, false)

    /** بيسجل اختيار الطالب للظهور في الدليل. / Records the student's choice about the directory. */
    fun setListedInDirectory(c: Context, listed: Boolean) {
        prefs(c).edit().putBoolean(K_LISTED, listed).apply()
    }

    /**
     * رنة المكالمات اللي اختارها الطالب من التليفون. فاضي معناه رنة التطبيق نفسها.
     * The call ringtone the student picked from the phone. Empty means the app's own ring.
     */
    fun callRingtone(c: Context): String = prefs(c).getString(K_CALL_RINGTONE, "") ?: ""

    /** اسم الرنة المختارة زي ما التليفون قاله، عشان الشاشة تعرضه من غير ما تسأل تاني. */
    /** The chosen ring's name as the phone gave it, so the screen can show it without asking again. */
    fun callRingtoneName(c: Context): String = prefs(c).getString(K_CALL_RINGTONE_NAME, "") ?: ""

    /** بيسجّل الرنة المختارة واسمها. / Records the chosen ring and its name. */
    fun setCallRingtone(c: Context, uri: String, name: String) {
        prefs(c).edit().putString(K_CALL_RINGTONE, uri).putString(K_CALL_RINGTONE_NAME, name).apply()
    }

    /** الفايبرشن مع المكالمة الجاية: شغال افتراضيًا، والطالب هو اللي بيقفله. */
    /** Vibration with the incoming call: on by default, and the student turns it off. */
    fun callVibrate(c: Context): Boolean = prefs(c).getBoolean(K_CALL_VIBRATE, true)

    /** بيسجّل اختيار الطالب للفايبرشن. / Records the student's vibration choice. */
    fun setCallVibrate(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean(K_CALL_VIBRATE, on).apply()
    }

    /** المستخدم الجديد بيبدأ من الافتراضي: كحلي، عربي، حجم متوسط. */
    fun clear(c: Context) = prefs(c).edit().clear().apply()

    /**
     * الحفظ من شاشة الإعدادات: الشكل واللغة بس. مكان الدراسة مابيتكتبش على الجهاز من هنا خالص،
     * وإعدادات كل مستخدم على مستند حسابه في فايربيز.
     * Saving from the settings screen: the look and the language only. The study place is never
     * written to the device from here, and each user's settings live on their own account document
     * in Firebase.
     */
    fun saveAppearance(c: Context, s: UserSettings) {
        // المقياس المستمر هو الحقيقة اللي بتتطبق: الدرجة بتتحسب منه، فحفظ الشاشة مايرجّعش حجمًا
        // ظبطه المستخدم بالسحب لدرجة ثابتة. ولو اللقطة مش شايلة مقياس، اللي على الجهاز هو اللي بيحكم.
        // The continuous scale is the truth that applies: the step is derived from it, so saving the
        // screen never puts a size the user set by dragging back to a fixed step. When the snapshot
        // carries no scale, what the device holds decides.
        val scale = if (s.fontScale > 0f) s.fontScale else ThemeManager.fontScaleValue(c)
        prefs(c).edit()
            .putString(K_LANGUAGE, s.language)
            .putString(K_THEME, s.themeKey)
            .putString(K_APP_THEME, s.appTheme)
            .putFloat(K_FONT_SCALE, scale)
            .putInt(K_FONT_STEP, ThemeManager.nearestStep(scale))
            .putString(K_FONT_FAMILY, s.fontFamily)
            .putString(K_FONT_WEIGHT, s.fontWeight)
            .apply()
        // الشكل والخط ليهم مفاتيحهم القديمة، فبيتزامنوا معاهم برضه.
        // The look and the text size have their older keys, so they are mirrored here too.
        ThemeManager.setMode(c, s.appTheme)
        ThemeManager.setFontScaleValue(c, scale)
    }

    // ---------------------------------------------------------------- cloud

    /** إعدادات الشكل واللغة زي ما بتتبعت لمستند المستخدم. */
    fun toAppearanceMap(s: UserSettings, scale: Float = s.fontScale): Map<String, Any> {
        val m = HashMap<String, Any>()
        m[K_LANGUAGE] = s.language
        m[K_THEME] = s.themeKey
        m[K_APP_THEME] = s.appTheme
        m[K_FONT_STEP] = s.fontStep
        m[K_FONT_FAMILY] = s.fontFamily
        m[K_FONT_WEIGHT] = s.fontWeight
        // المقياس بيتنشر لو معروف، فالتاني اللي بيدخل بحسابه بياخد نفس الحجم بالظبط.
        // The scale is published when known, so the other device gets the very same size.
        if (scale > 0f) {
            m[K_FONT_SCALE] = scale
            // الوقت بيمشي مع المقياس: من غيره الجهاز التاني مش عارف مين أحدث فيرجّع حجمه القديم.
            // The time rides with the scale: without it the other device cannot tell which is newer
            // and puts its old size back.
            m[K_FONT_SCALE_AT] = System.currentTimeMillis()
        }
        return m
    }

    /**
     * بيقرا مستند المستخدم. الحقل الناقص في السحابة بيفضل ناقص: مكان الدراسة بيرجع فاضي مهما كان
     * اللي على الجهاز، والشكل واللغة بيرجعوا لنسخة الجهاز لأنها هي اللي بتتطبق قبل أي شبكة.
     * Reads the user's document. A field missing in the cloud stays missing: the study place comes
     * back empty whatever the device holds, while the look and the language fall back to the device
     * copy, which is what applies before any network call.
     */
    fun fromCloud(m: Map<String, Any?>, fallback: UserSettings, deviceChangedAt: Long = 0L): UserSettings =
        fromMap(
            m,
            fallback.copy(governorate = "", university = "", faculty = ""),
            deviceChangedAt
        )

    /** بيقرا خريطة المستند ويحوّلها لإعدادات؛ الحقل الناقص بياخد اللي في الأساس. */
    private fun fromMap(m: Map<String, Any?>, base: UserSettings, deviceChangedAt: Long = 0L): UserSettings {
        // المقياس المستمر: اللي في السحابة الأول، وبعده اللي على الجهاز، وبعده درجة السحابة القديمة.
        // مستند قديم مالوش مقياس مايمسحش حجمًا ظبطه المستخدم على الجهاز — ده كان بيرجّع الخط
        // للافتراضي كل ما الشاشة تتفتح.
        // The continuous scale: the cloud's first, then the device's, then the old cloud step. An old
        // document with no scale never wipes a size the user set on the device — that is what used to
        // put the text back to the default every time the screen opened.
        val cloudScale = (m[K_FONT_SCALE] as? Number)?.toFloat() ?: 0f
        val cloudChangedAt = (m[K_FONT_SCALE_AT] as? Number)?.toLong() ?: 0L
        val indexScale = (m[K_FONT_STEP] as? Number)?.toInt()
            ?.coerceIn(0, ThemeManager.fontSteps.size - 1)
            ?.let { ThemeManager.fontSteps[it] } ?: 0f
        // الأحدث هو اللي بيحكم: تغيير المستخدم على الجهاز ده بعد آخر تغيير على التاني بيفضل،
        // ومستند قديم مالوش وقت مايمسحش حجمًا ظبطه المستخدم هنا (سميرة، الجولة التالتة، البند ٧).
        // The newer change wins: what the user set on this device after the other device's last change
        // stays, and an older document with no time never wipes a size set here (Samira, round three,
        // item 7).
        val deviceWins = base.fontScale > 0f && deviceChangedAt > cloudChangedAt
        val scale = when {
            deviceWins -> base.fontScale
            cloudScale > 0f -> cloudScale
            base.fontScale > 0f -> base.fontScale
            else -> indexScale
        }.coerceIn(ThemeManager.MIN_SCALE, ThemeManager.MAX_SCALE)
        return UserSettings(
            language = (m[K_LANGUAGE] as? String) ?: base.language,
            governorate = (m[K_GOVERNORATE] as? String) ?: base.governorate,
            university = (m[K_UNIVERSITY] as? String) ?: base.university,
            faculty = (m[K_FACULTY] as? String) ?: base.faculty,
            themeKey = (m[K_THEME] as? String) ?: base.themeKey,
            appTheme = (m[K_APP_THEME] as? String) ?: base.appTheme,
            fontStep = if (scale > 0f) {
                ThemeManager.nearestStep(scale)
            } else {
                (m[K_FONT_STEP] as? Number)?.toInt() ?: base.fontStep
            },
            fontScale = scale,
            fontFamily = (m[K_FONT_FAMILY] as? String) ?: base.fontFamily,
            fontWeight = (m[K_FONT_WEIGHT] as? String) ?: base.fontWeight
        )
    }
}
