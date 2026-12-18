package com.maat.legal.lawyer.deadlines

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * تواريخ بالأيام من غير ساعات ومن غير مناطق زمنية: اليوم بيتحسب UTC، فمفيش يوم بيضيع أو بيتكرر
 * بسبب التوقيت الصيفي. الحساب كله على أرقام صحيحة (عدد أيام من ١٩٧٠-٠١-٠١).
 *
 * Dates as whole days, with no times and no zones: a day is counted in UTC, so daylight saving never
 * loses or repeats one. All the arithmetic is on integers (days since 1970-01-01).
 */
object CivilDates {

    private const val MILLIS_PER_DAY = 86_400_000L

    private val utc: TimeZone get() = TimeZone.getTimeZone("UTC")

    fun epochDay(year: Int, month: Int, day: Int): Long {
        val c = GregorianCalendar(utc, Locale.ROOT)
        c.clear()
        c.set(year, month - 1, day, 0, 0, 0)
        return Math.floorDiv(c.timeInMillis, MILLIS_PER_DAY)
    }

    /** السنة والشهر واليوم لرقم اليوم. / The year, month and day of a day number. */
    fun yearMonthDay(epochDay: Long): Triple<Int, Int, Int> {
        val c = GregorianCalendar(utc, Locale.ROOT)
        c.timeInMillis = epochDay * MILLIS_PER_DAY
        return Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    /** يوم الأسبوع، بأرقام [Calendar] نفسها: الجمعة ٦، السبت ٧. / The weekday, in [Calendar] numbers: Friday 6, Saturday 7. */
    fun dayOfWeek(epochDay: Long): Int {
        val c = GregorianCalendar(utc, Locale.ROOT)
        c.timeInMillis = epochDay * MILLIS_PER_DAY
        return c.get(Calendar.DAY_OF_WEEK)
    }

    fun isFriday(epochDay: Long): Boolean = dayOfWeek(epochDay) == Calendar.FRIDAY

    /**
     * يوم جمعة أو سبت. الحاسبة مابتعاملهمش كعطلة رسمية، لأن القانون مابيسميهمش؛ بتنبّه عليهم بس.
     *
     * A Friday or a Saturday. The calculator does not treat them as official holidays, because the
     * law does not name them; it only warns about them.
     */
    fun isWeekend(epochDay: Long): Boolean =
        dayOfWeek(epochDay) == Calendar.FRIDAY || dayOfWeek(epochDay) == Calendar.SATURDAY

    /** «٢٠٢٦-٠٢-١٠» لتخزين العطلات ومقارنتها. / "2026-02-10", for storing and comparing holidays. */
    fun iso(epochDay: Long): String {
        val (y, m, d) = yearMonthDay(epochDay)
        return "%04d-%02d-%02d".format(Locale.ROOT, y, m, d)
    }

    /**
     * تاريخ مكتوب «٢٠٢٦-٠٢-١٠» لرقم اليوم، أو null لو الشكل مش مفهوم. الأرقام العربية الهندية
     * بتتقري زي اللاتينية، لأن المحامي بيكتب على كيبورد عربي.
     *
     * A "2026-02-10" date to a day number, or null. Arabic-Indic digits are read like Western ones,
     * because the lawyer types on an Arabic keyboard.
     */
    fun parseIso(text: String): Long? {
        val parts = asciiDigits(text).trim().split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31 || y !in 1900..2200) return null
        val day = epochDay(y, m, d)
        // يوم مش موجود في الشهر (٣١ فبراير) بيرجع تاريخ تاني، فبنرفضه بدل ما نقبله غلط.
        // A day that does not exist in the month rolls over, so it is refused instead of accepted wrong.
        return if (iso(day) == "%04d-%02d-%02d".format(Locale.ROOT, y, m, d)) day else null
    }

    /** أرقام عربية هندية أو فارسية ← أرقام لاتينية، وغير الأرقام بيفضل زي ما هو. */
    /** Arabic-Indic or Persian digits to Western digits; everything else stays as it is. */
    fun asciiDigits(text: String): String = text.map { c ->
        when (c) {
            in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
            in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
            else -> c
        }
    }.joinToString("")
}
