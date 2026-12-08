package com.maat.legal.util

import android.content.Context
import com.maat.legal.R

/**
 * الوقت في التطبيق كله من هنا، عشان شكله ما يختلفش بين الشاشات.
 *
 * الوقت في مكان واحد: «٠٠:٥١» بالأرقام العربية، أو «٥١ دقيقة و٠ ثانية» بالكلام. الرقم بيتحط
 * بين علامتي عزل اتجاه (U+2066 و U+2069) عشان يترتب من الشمال جوه سطر عربي، والثواني والدقايق
 * بتتحسب من نفس الرقم اللي بيتعرض.
 *
 * All the app's time text comes from here, so it looks the same on every screen: "١٥:٠٠" in
 * Arabic digits, or "دقيقة و٠ ثانية ١٥" in words. A number is wrapped in direction isolates
 * (U+2066 … U+2069) so it keeps its own order inside an Arabic line, and the minutes and seconds
 * are worked out from the same value that is shown.
 */
object TimeText {

    /** عزل من الشمال / left-to-right isolate. */
    private const val LRI = "\u2066"

    /** إنهاء العزل / pop directional isolate. */
    private const val PDI = "\u2069"

    /** رقم معزول في اتجاهه. / A number isolated in its own direction. */
    fun number(n: Int): String = LRI + n.toArabicDigits() + PDI

    /** «الدقايق والثواني بالأرقام العربية — »١٥:٠٠. / Minutes and seconds in Arabic digits. */
    fun clock(totalSeconds: Int): String {
        val s = if (totalSeconds < 0) 0 else totalSeconds
        val minutes = (s / 60).toArabicDigits()
        val seconds = (s % 60).toArabicDigits()
        return LRI + minutes + ":" + (if (s % 60 < 10) (0).toArabicDigits() else "") + seconds + PDI
    }

    /** «15" / دقيقة و٠ ثانية» بالكلام. ١٥ minutes and 0 seconds" in words. */
    fun words(ctx: Context, totalSeconds: Int): String {
        val s = if (totalSeconds < 0) 0 else totalSeconds
        // الثواني الصفر بتتشال من الكلام: «٥١ دقيقة» أوضح من «٥١ دقيقة و٠ ثانية»،
        // والصفر العربي بيبان نقطة صغيرة في السطر.
        // Zero seconds are left out of the words: "15 minutes" reads better than "15 minutes and // 0 seconds", and an Arabic zero shows as a small dot in the line.
        if (s % 60 == 0) return ctx.getString(R.string.rec_duration_minutes, number(s / 60))
        return ctx.getString(R.string.rec_duration, number(s / 60), number(s % 60))
    }
}
