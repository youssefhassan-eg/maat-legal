package com.maat.legal.data

import android.content.Context

/**
 * Small SharedPreferences wrapper. Holds only flags and settings, never content,
 * so the database can be re-seeded without touching the user's preferences.
 */
class PreferencesManager(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    /** Bumped every time the bundled assets change; drives the one-time re-seed. */
    var contentDataVersion: Int
        get() = prefs.getInt(KEY_CONTENT_VERSION, 0)
        set(value) = prefs.edit().putInt(KEY_CONTENT_VERSION, value).apply()

    /** Cached Play Billing entitlement, kept locally so paying users stay ad-free offline. */
    var isAdFreeUser: Boolean
        get() = prefs.getBoolean(KEY_AD_FREE, false)
        set(value) = prefs.edit().putBoolean(KEY_AD_FREE, value).apply()

    /** "normal" | "large" | "xlarge" */
    var fontScale: String
        get() = prefs.getString(KEY_FONT_SCALE, FONT_NORMAL) ?: FONT_NORMAL
        set(value) = prefs.edit().putString(KEY_FONT_SCALE, value).apply()

    /** Multiplier for reading text, applied to article and case bodies. */
    val fontScaleFactor: Float
        get() = when (fontScale) {
            FONT_LARGE -> 1.25f
            FONT_XLARGE -> 1.5f
            else -> 1.0f
        }

    /** The article read last, as "lawId|articleNumber", so the app can offer a way back to it. */
    var lastRead: String
        get() = prefs.getString("last_read", "") ?: ""
        set(value) = prefs.edit().putString("last_read", value).apply()

    /** رقم نسخة الدليل اللي اتعرضت آخر مرة، وصفر معناه ما اتعرضش. */
    /** The guide version shown last time; zero means it was never shown. */
    var guideSeenVersion: Int
        get() = prefs.getInt(KEY_GUIDE_VERSION, 0)
        set(value) = prefs.edit().putInt(KEY_GUIDE_VERSION, value).apply()

    /** Version of the published law-text correction already applied, 0 when none. */
    var lawUpdateVersion: Int
        get() = prefs.getInt(KEY_LAW_UPDATE_VERSION, 0)
        set(value) = prefs.edit().putInt(KEY_LAW_UPDATE_VERSION, value).apply()
    /** Set once the very first seed has completed, so a failed seed is retried. */
    var hasSeeded: Boolean
        get() = prefs.getBoolean(KEY_SEEDED, false)
        set(value) = prefs.edit().putBoolean(KEY_SEEDED, value).apply()

    /**
     * Fingerprint of the static tables as they were written by the last seed, prefixed with the
     * app version that wrote them. Comparing it with the tables on disk is one small query, so the
     * startup check no longer has to re-parse every bundled law file to know the content is intact.
     */
    var seedManifest: String
        get() = prefs.getString(KEY_SEED_MANIFEST, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SEED_MANIFEST, value).apply()

    /** الأحكام استوردت بالكامل. العدد بيتأكد من الجدول كمان قبل الاعتماد عليه. */
    /** The rulings were imported completely. The row count is checked too before trusting it. */
    var cassationImported: Boolean
        get() = prefs.getBoolean(KEY_CASSATION_IMPORTED, false)
        set(value) = prefs.edit().putBoolean(KEY_CASSATION_IMPORTED, value).apply()

    /** الجهاز ده فيه FTS4، فالبحث في النص بيمشي على الفهرس بدل مسح النص كله. */
    /** This device has FTS4, so text search runs on the index instead of scanning the whole text. */
    var cassationFts: Boolean
        get() = prefs.getBoolean(KEY_CASSATION_FTS, false)
        set(value) = prefs.edit().putBoolean(KEY_CASSATION_FTS, value).apply()

    private companion object {
        const val PREF_NAME = "maat_prefs"
        const val KEY_CONTENT_VERSION = "content_data_version"
        const val KEY_AD_FREE = "is_ad_free_user"
        const val KEY_FONT_SCALE = "font_scale"
        const val KEY_SEEDED = "has_seeded"
        const val KEY_SEED_MANIFEST = "seed_manifest"
        const val KEY_LAW_UPDATE_VERSION = "law_update_version"
        const val KEY_GUIDE_VERSION = "guide_seen_version"
        const val KEY_CASSATION_IMPORTED = "cassation_imported"
        const val KEY_CASSATION_FTS = "cassation_fts"

        const val FONT_NORMAL = "normal"
        const val FONT_LARGE = "large"
        const val FONT_XLARGE = "xlarge"
    }
}
