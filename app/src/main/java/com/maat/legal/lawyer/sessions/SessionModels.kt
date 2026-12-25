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
 * اللي بيتكتب في خانات الجلسة قبل الحفظ، وهو نفسه حالة الشاشة. الطلب بيتجمّع مرة واحدة وبعدين
 * بيتحفظ، فالمخزن ما بياخدش ثمانية باراميترات.
 *
 * [clientId] هو ملف الموكل في الأرشيف لما المحامي يختاره من القائمة، و[clientName] هو الاسم كما
 * بيتكتب أو كما اتنسخ من الملف. الجلسة القديمة اللي اتكتب اسمها بالإيد بيفضل [clientId] فاضي فيها
 * وبتشتغل زي ما هي.
 *
 * What is written in the session's fields before saving, and it is the screen's own state. The
 * request is put together once and then saved, so the store never takes eight parameters.
 *
 * [clientId] is the client's file in the archive when the lawyer picks it from the list, and
 * [clientName] is the name as typed or as copied from the file. An old session whose name was typed
 * by hand keeps an empty [clientId] and works as it is.
 */
data class SessionDraft(
    val clientId: String = "",
    val clientName: String = "",
    val court: String = "",
    val day: String = "",
    val time: String = "",
    val note: String = "",
    val remindMinutes: Int = 60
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
        val parts = westernDigits(text.trim()).replace('/', '-').replace('.', '-').split('-')
        if (parts.size != 3) return null
        val year = parts[0].toIntOrNull()
        val month = parts[1].toIntOrNull()
        val day = parts[2].toIntOrNull()
        if (year == null || month == null || day == null) return null
        if (!isRealDate(year, month, day)) return null
        return CivilDates.epochDay(year, month, day)
    }

    /**
     * تاريخ موجود فعلًا: في المدى المعقول، والشهر واليوم زي ما التقويم بيرجعهم، فـ٣٠ فبراير ما بيعديش.
     *
     * A date that really exists: in a sane range, and the month and day the calendar gives back, so
     * 30 February never passes.
     */
    private fun isRealDate(year: Int, month: Int, day: Int): Boolean {
        if (year !in 1900..2200) return false
        if (month !in 1..12) return false
        if (day !in 1..31) return false
        val stamp = GregorianCalendar().apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }
        val back = GregorianCalendar().apply { timeInMillis = stamp.timeInMillis }
        return back.get(Calendar.YEAR) == year && back.get(Calendar.MONTH) + 1 == month &&
            back.get(Calendar.DAY_OF_MONTH) == day
    }

    /** الوقت «١٤:٣٠» كدقايق من أول اليوم، أو null لو مش مفهوم. / The time "14:30" as minutes, or null. */
    fun parseMinutes(text: String): Int? {
        val parts = westernDigits(text.trim())
            .replace('٫', ':')
            .replace('.', ':')
            .replace(" ", "")
            .split(':')
        val clock = readClock(parts) ?: return null
        val hour = clock.first
        val minute = clock.second
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    /**
     * الساعة والدقيقة من الأجزاء: «١٤:٣٠» جزءين، أو «١٤٣٠» جزء واحد بأربع أرقام.
     *
     * The hour and the minute from the parts: "14:30" is two parts, and "1430" is one part of four
     * digits.
     */
    private fun readClock(parts: List<String>): Pair<Int, Int>? {
        val pieces = when {
            parts.size == 2 -> listOf(parts[0], parts[1])
            parts.size == 1 && parts[0].length in 3..4 -> {
                val digits = parts[0]
                listOf(digits.substring(0, digits.length - 2), digits.substring(digits.length - 2))
            }
            else -> return null
        }
        val hour = pieces[0].toIntOrNull()
        val minute = pieces[1].toIntOrNull()
        return if (hour == null || minute == null) null else hour to minute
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

}

/**
 * الجلسة بالكلام: التاريخ والوقت زي ما بيتقالوا للمحامي، في مكانه الخاص بعيد عن الحساب، لأن التنسيق
 * بيتغيّر لوحده والحساب لأ.
 *
 * The session in words: the day and the time as they are said to the lawyer, kept apart from the
 * arithmetic, because formatting changes on its own and the arithmetic does not.
 */
object SessionText {

    private val MONTHS = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    private val WEEKDAYS = arrayOf(
        "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
    )

    /** التاريخ بالكلام: «الجمعة ١٢ يونيو ٢٠٢٦». / The day in words: "Friday 12 June 2026". */
    fun dayLine(day: String): String {
        val epochDay = SessionTimes.parseDay(day) ?: return day
        val (year, month, dayOfMonth) = CivilDates.yearMonthDay(epochDay)
        val weekday = WEEKDAYS[(CivilDates.dayOfWeek(epochDay) - Calendar.SUNDAY).coerceIn(0, 6)]
        return weekday + " " + dayOfMonth.toArabicDigits() + " " + MONTHS[month - 1] + " " + year.toArabicDigits()
    }

    /** الوقت بالكلام: «٢:٣٠ مساءً» أو «١٠:٠٠ صباحًا». / The time in words: "2:30 in the afternoon". */
    fun timeLine(time: String): String {
        val minutes = SessionTimes.minutesOf(time) ?: return time
        val hour24 = minutes / 60
        val minute = minutes % 60
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val suffix = if (hour24 < 12) "صباحًا" else "مساءً"
        val minuteText = if (minute < 10) "٠" + minute.toArabicDigits() else minute.toArabicDigits()
        return hour12.toArabicDigits() + ":" + minuteText + " " + suffix
    }
}
