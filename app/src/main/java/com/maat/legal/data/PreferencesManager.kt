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

    /** Set once the very first seed has completed, so a failed seed is retried. */
    var hasSeeded: Boolean
        get() = prefs.getBoolean(KEY_SEEDED, false)
        set(value) = prefs.edit().putBoolean(KEY_SEEDED, value).apply()

    private companion object {
        const val PREF_NAME = "maat_prefs"
        const val KEY_CONTENT_VERSION = "content_data_version"
        const val KEY_AD_FREE = "is_ad_free_user"
        const val KEY_FONT_SCALE = "font_scale"
        const val KEY_SEEDED = "has_seeded"

        const val FONT_NORMAL = "normal"
        const val FONT_LARGE = "large"
        const val FONT_XLARGE = "xlarge"
    }
}
