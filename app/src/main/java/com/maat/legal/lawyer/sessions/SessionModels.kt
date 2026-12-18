package com.maat.legal.lawyer.sessions

import com.maat.legal.R
import com.maat.legal.lawyer.deadlines.CivilDates
import com.maat.legal.util.toArabicDigits
import java.util.Calendar
import java.util.GregorianCalendar

/**
 * الجلسة كما بتتحفظ على الجهاز: التاريخ والوقت والمحكمة والموكل والملاحظة، وقبلها بكام دقيقة
 * التنبيه.
 *
 * A session as it is kept on the device: the day, the time, the court, the client and the note, and
 * how many minutes before it the reminder comes.
 */
data class Session(
    val id: String,
    val clientId: String,
    val clientName: String,
    val court: String,
    val day: String,
    val time: String,
    val note: String,
    val remindMinutes: Int,
    val updatedAt: Long
)

/**
 * صف في القايمة: الجلسة، وهل فاتت ولا لسه. الصفوف اللي فاتت بتتعرض بعد الجاية، ومكتوب عليها إنها
 * فاتت بالكلام مش باللون.
 *
 * A row in the list: the session, and whether it has passed. Past rows come after the coming ones and
 * say so in words, not in colour.
 */
data class SessionRow(val session: Session, val past: Boolean)

/**
 * خيارات التنبيه: قبلها بخمس دقايق، أو بساعة، أو بيوم، أو من غير تنبيه. الصفر معناه من غير تنبيه،
 * وهو المخزَّن في الجلسة.
 *
 * The reminder choices: five minutes, an hour, a day, or no reminder. Zero means no reminder, and
 * that is what the session stores.
 */
enum class SessionLead(val minutes: Int, val labelRes: Int) {
    FIVE(5, R.string.session_lead_five),
    HOUR(60, R.string.session_lead_hour),
    DAY(1440, R.string.session_lead_day),
    NONE(0, R.string.session_lead_none);

    companion object {
        /** الخيار اللي بيوافق عدد الدقايق المخزَّن. / The choice matching a stored number of minutes. */
        fun of(minutes: Int): SessionLead = values().firstOrNull { it.minutes == minutes } ?: NONE

        /** الخيارات بترتيب العرض: الأقرب الأول، ومن غير تنبيه الآخر. / The choices in display order. */
        val shown: List<SessionLead> = listOf(FIVE, HOUR, DAY, NONE)
    }
}

/**
 * حساب التاريخ والوقت والترتيب، من غير شاشة ومن غير قاعدة بيانات، عشان يتختبر لوحده.
 *
 * The date, the time and the ordering, with no screen and no database, so it can be tested on its own.
 *
 * التواريخ بتتكتب زي ما المحامي بيكتبها: ٢٠٢٦-٠١-١٢، والوقت ١٤:٣٠. الأرقام العربية والهندية
 * بتتقبل زي اللاتينية، لأن الكيبورد العربي بيكتبها.
 *
 * Dates are written the way the lawyer writes them: 2026-01-12, and the time 14:30. Arabic-Indic and
 * Persian digits are accepted like Western ones, because an Arabic keyboard writes them.
 */
object SessionTimes {

    private val ARABIC_DIGITS = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    private val MONTHS = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    private val WEEKDAYS = arrayOf(
        "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
    )

    /** الأرقام اللاتينية، بعد تحويل العربي والفارسي. / Western digits, after converting Arabic and Persian. */
    fun westernDigits(text: String): String {
        val out = StringBuilder(text.length)
        for (ch in text) {
            val arabic = ARABIC_DIGITS.indexOf(ch)
            val persian = PERSIAN_DIGITS.indexOf(ch)
            when {
                arabic >= 0 -> out.append(('0' + arabic))
                persian >= 0 -> out.append(('0' + persian))
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    /** التاريخ «٢٠٢٦-٠١-١٢» كرقم يوم، أو null لو مش مفهوم. / The day "2026-01-12" as a day number, or null. */
    fun parseDay(text: String): Long? {
        val clean = westernDigits(text.trim()).replace('/', '-').replace('.', '-')
        val parts = clean.split('-')
        if (parts.size != 3) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        if (year < 1900 || year > 2200 || month !in 1..12 || day !in 1..31) return null
        // اليوم الغلط (٣٠ فبراير) بيرجع في التحويل نفسه، فمفيش تاريخ بيعدي وهو مش موجود.
        // A day that does not exist (30 February) fails the conversion itself, so no such date passes.
        val stamp = GregorianCalendar().apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }
        val back = GregorianCalendar().apply { timeInMillis = stamp.timeInMillis }
        if (back.get(Calendar.YEAR) != year || back.get(Calendar.MONTH) + 1 != month ||
            back.get(Calendar.DAY_OF_MONTH) != day
        ) return null
        return CivilDates.epochDay(year, month, day)
    }

    /** الوقت «١٤:٣٠» كدقايق من أول اليوم، أو null لو مش مفهوم. / The time "14:30" as minutes, or null. */
    fun parseMinutes(text: String): Int? {
        val clean = westernDigits(text.trim()).replace('٫', ':').replace('.', ':').replace(' ', "")
        val parts = clean.split(':')
        val hour: Int
        val minute: Int
        if (parts.size == 2) {
            hour = parts[0].toIntOrNull() ?: return null
            minute = parts[1].toIntOrNull() ?: return null
        } else if (parts.size == 1 && parts[0].length in 3..4) {
            // «١٤٣٠» من غير نقطتين: الساعتين الأول والاتنين اللي بعدهم.
            // "1430" with no colon: the first two digits are the hour and the next two the minutes.
            val digits = parts[0]
            hour = digits.substring(0, digits.length - 2).toIntOrNull() ?: return null
            minute = digits.substring(digits.length - 2).toIntOrNull() ?: return null
        } else {
            return null
        }
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    /** الوقت المخزَّن «١٤:٣٠» كدقايق. / A stored time "14:30" as minutes. */
    fun minutesOf(time: String): Int? = parseMinutes(time)

    /** التاريخ المخزَّن والوقت كدقايق، بالساعة المحلية للتليفون. / A stored day and time as local millis. */
    fun millis(day: String, minutes: Int): Long? {
        val epochDay = parseDay(day) ?: return null
        val (year, month, dayOfMonth) = CivilDates.yearMonthDay(epochDay)
        return GregorianCalendar().apply {
            clear()
            set(year, month - 1, dayOfMonth, minutes / 60, minutes % 60, 0)
        }.timeInMillis
    }

    /** وقت الجلسة نفسه، أو null لو التاريخ أو الوقت مش مفهوم. / The session's own time, or null. */
    fun millisOf(session: Session): Long? {
        val minutes = minutesOf(session.time) ?: return null
        return millis(session.day, minutes)
    }

    /** لحظة التنبيه: وقت الجلسة ناقص المدة اللي اختارها المحامي. / The reminder: the session minus the lead. */
    fun reminderAt(sessionMillis: Long, leadMinutes: Int): Long = sessionMillis - leadMinutes * 60_000L

    /**
     * الترتيب: الجاي الأول (الأقرب فالأبعد)، وبعده اللي فات (الأحدث فالأقدم). الجلسة اللي وقتها
     * مش مفهوم بتتحط في الآخر، لأنها مش جاية ولا فاتت.
     *
     * The order: the coming first (nearest first), then the past (latest first). A session whose time
     * cannot be read goes last, because it is neither coming nor past.
     */
    fun ordered(sessions: List<Session>, now: Long): List<SessionRow> {
        val timed = sessions.mapNotNull { session -> millisOf(session)?.let { it to session } }
        val coming = timed.filter { it.first >= now }.sortedBy { it.first }
        val past = timed.filter { it.first < now }.sortedByDescending { it.first }
        val unknown = sessions.filter { millisOf(it) == null }
        return coming.map { SessionRow(it.second, false) } +
            past.map { SessionRow(it.second, true) } +
            unknown.map { SessionRow(it, false) }
    }

    /** التاريخ بالكلام: «الجمعة ١٢ يونيو ٢٠٢٦». / The day in words: "Friday 12 June 2026". */
    fun dayLine(day: String): String {
        val epochDay = parseDay(day) ?: return day
        val (year, month, dayOfMonth) = CivilDates.yearMonthDay(epochDay)
        val weekday = WEEKDAYS[(CivilDates.dayOfWeek(epochDay) - Calendar.SUNDAY).coerceIn(0, 6)]
        return weekday + " " + dayOfMonth.toString().toArabicDigits() + " " + MONTHS[month - 1] + " " + year.toString().toArabicDigits()
    }

    /** الوقت بالكلام: «٢:٣٠ مساءً» أو «١٠:٠٠ صباحًا». / The time in words: "2:30 in the afternoon". */
    fun timeLine(time: String): String {
        val minutes = minutesOf(time) ?: return time
        val hour24 = minutes / 60
        val minute = minutes % 60
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val suffix = if (hour24 < 12) "صباحًا" else "مساءً"
        val minuteText = if (minute < 10) "٠" + minute.toString().toArabicDigits() else minute.toString().toArabicDigits()
        return hour12.toString().toArabicDigits() + ":" + minuteText + " " + suffix
    }
}
