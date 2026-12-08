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
    private const val K_FONT_FAMILY = "font_family"
    private const val K_FONT_WEIGHT = "font_weight"
    private const val K_LISTED = "listed_in_directory"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** الإعدادات المحلية، والافتراضي كحلي وحجم متوسط ولغة عربي. */
    fun load(c: Context): UserSettings {
        val p = prefs(c)
        return UserSettings(
            language = p.getString(K_LANGUAGE, UserSettings.AR) ?: UserSettings.AR,
            governorate = p.getString(K_GOVERNORATE, "") ?: "",
            university = p.getString(K_UNIVERSITY, "") ?: "",
            faculty = p.getString(K_FACULTY, "") ?: "",
            themeKey = p.getString(K_THEME, ThemeManager.themeKey(c)) ?:ThemeManager.themeKey(c),
            appTheme = p.getString(K_APP_THEME, ThemeManager.mode(c)) ?: ThemeManager.mode(c),
            fontStep = p.getInt(K_FONT_STEP, ThemeManager.fontStep(c)),
            fontFamily = p.getString(K_FONT_FAMILY, UserSettings.FONT_DEFAULT) ?:UserSettings.FONT_DEFAULT,
            fontWeight = p.getString(K_FONT_WEIGHT, UserSettings.WEIGHT_NORMAL) ?:UserSettings.WEIGHT_NORMAL
        )
    }

    /**
     * بيحفظ محليًا وبيمشي على طول. اللي بيقرا الشاشة بيلاقي الجديد في نفس اللحظة.
     * Saves locally and returns at once; whatever reads the screen finds the new values immediately.
     */
    fun saveLocal(c: Context, s: UserSettings) {
        prefs(c).edit()
            .putString(K_LANGUAGE, s.language)
            .putString(K_GOVERNORATE, s.governorate)
            .putString(K_UNIVERSITY, s.university)
            .putString(K_FACULTY, s.faculty)
            .putString(K_THEME, s.themeKey)
            .putString(K_APP_THEME, s.appTheme)
            .putInt(K_FONT_STEP, s.fontStep)
            .putString(K_FONT_FAMILY, s.fontFamily)
            .putString(K_FONT_WEIGHT, s.fontWeight)
            .apply()
        // الشكل والخط ليهم مفاتيحهم القديمة، فبيتزامنوا معاهم بدل ما يبقوا نسختين مختلفتين.
        // The look and the text size have their older keys, so they are mirrored rather than duplicated.
        ThemeManager.setThemeKey(c, s.themeKey)
        ThemeManager.setMode(c, s.appTheme)
        ThemeManager.setFontStep(c, s.fontStep)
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
        prefs(c).edit()
            .putString(K_LANGUAGE, s.language)
            .putString(K_THEME, s.themeKey)
            .putString(K_APP_THEME, s.appTheme)
            .putInt(K_FONT_STEP, s.fontStep)
            .putString(K_FONT_FAMILY, s.fontFamily)
            .putString(K_FONT_WEIGHT, s.fontWeight)
            .apply()
        // الشكل والخط ليهم مفاتيحهم القديمة، فبيتزامنوا معاهم برضه.
        // The look and the text size have their older keys, so they are mirrored here too.
        ThemeManager.setThemeKey(c, s.themeKey)
        ThemeManager.setMode(c, s.appTheme)
        ThemeManager.setFontStep(c, s.fontStep)
    }

    // ---------------------------------------------------------------- cloud

    /** إعدادات الشكل واللغة زي ما بتتبعت لمستند المستخدم. */
    /** The look and the language as they go to the user's document. */
    fun toAppearanceMap(s: UserSettings): Map<String, Any> = mapOf(
        K_LANGUAGE to s.language,
        K_THEME to s.themeKey,
        K_APP_THEME to s.appTheme,
        K_FONT_STEP to s.fontStep,
        K_FONT_FAMILY to s.fontFamily,
        K_FONT_WEIGHT to s.fontWeight
    )

    /**
     * بيقرا مستند المستخدم. الحقل الناقص في السحابة بيفضل ناقص: مكان الدراسة بيرجع فاضي مهما كان
     * اللي على الجهاز، والشكل واللغة بيرجعوا لنسخة الجهاز لأنها هي اللي بتتطبق قبل أي شبكة.
     * Reads the user's document. A field missing in the cloud stays missing: the study place comes
     * back empty whatever the device holds, while the look and the language fall back to the device
     * copy, which is what applies before any network call.
     */
    fun fromCloud(m: Map<String, Any?>, fallback: UserSettings): UserSettings = fromMap(
        m,
        fallback.copy(governorate = "", university = "", faculty = "")
    )

    /** بيقرا خريطة المستند ويحوّلها لإعدادات؛ الحقل الناقص بياخد اللي في الأساس. */
    /** Reads a document map into settings; a missing field takes what the base holds. */
    private fun fromMap(m: Map<String, Any?>, base: UserSettings): UserSettings = UserSettings(
        language = (m[K_LANGUAGE] as? String) ?: base.language,
        governorate = (m[K_GOVERNORATE] as? String) ?: base.governorate,
        university = (m[K_UNIVERSITY] as? String) ?: base.university,
        faculty = (m[K_FACULTY] as? String) ?: base.faculty,
        themeKey = (m[K_THEME] as? String) ?: base.themeKey,
        appTheme = (m[K_APP_THEME] as? String) ?: base.appTheme,
        fontStep = (m[K_FONT_STEP] as? Number)?.toInt() ?: base.fontStep,
        fontFamily = (m[K_FONT_FAMILY] as? String) ?: base.fontFamily,
        fontWeight = (m[K_FONT_WEIGHT] as? String) ?: base.fontWeight
    )
}
