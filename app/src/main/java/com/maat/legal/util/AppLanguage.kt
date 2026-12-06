package com.maat.legal.util

import android.content.Context
import android.content.res.Configuration
import com.maat.legal.data.SettingsStore
import com.maat.legal.data.UserSettings
import java.util.Locale

/**
 * لغة التطبيق: عربي أو إنجليزي. الاختيار بيتحفظ في الإعدادات، وكل شاشة بتتفتح باللغة المختارة.
 *
 * The app's language: Arabic or English. The choice is stored in the settings, and every screen
 * opens in the chosen language.
 *
 * العربي هو الأصل، فأي قيمة قديمة أو غير معروفة بترجع لعربي. الأرقام في الواجهة الإنجليزية
 * لاتينية، وفي العربية عربية-هندية.
 * Arabic is the original, so any old or unknown value falls back to Arabic. Digits are Western in
 * the English interface and Arabic-Indic in the Arabic one.
 */
object AppLanguage {
    const val AR = UserSettings.AR
    const val EN = UserSettings.EN

    /** اللغة المختارة على الجهاز. / The language chosen on this device. */
    fun current(c: Context): String = normalise(SettingsStore.load(c).language)

    /** أي قيمة غير "en" بترجع عربي. / Anything that is not "en" reads as Arabic. */
    fun normalise(language: String?): String = if (language == EN) EN else AR

    /** بيلفّ السياق بلغة التطبيق، فكل نص بيتقري من الملف الصح. / Wraps a context in the app's language. */
    fun wrap(base: Context): Context {
        val tag = current(base)
        DigitStyle.western = tag == EN
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(Locale(tag))
        cfg.setLayoutDirection(Locale(tag))
        return base.createConfigurationContext(cfg)
    }
}
