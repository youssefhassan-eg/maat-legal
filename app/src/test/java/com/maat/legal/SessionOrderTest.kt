package com.maat.legal

import com.maat.legal.lawyer.sessions.Session
import com.maat.legal.lawyer.sessions.SessionText
import com.maat.legal.lawyer.sessions.SessionTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * حساب الجلسات لوحده: قراءة التاريخ والوقت بالأرقام العربية، والترتيب اللي بيحط الجاي الأول
 * واللي فات بعده، ولحظة التنبيه.
 *
 * The session arithmetic on its own: reading the day and the time with Arabic digits, the order that
 * puts the coming sessions first and the past ones after them, and the reminder's moment.
 */
class SessionOrderTest {

    private fun session(
        id: String,
        day: String,
        time: String,
        client: String = "موكل",
        court: String = "محكمة",
        remind: Int = 60
    ) = Session(
        id = id,
        clientId = "",
        clientName = client,
        court = court,
        day = day,
        time = time,
        note = "",
        remindMinutes = remind,
        updatedAt = 0L
    )

    @Test fun arabicDigitsInTheDayAndTheTimeAreRead() {
        assertEquals(SessionTimes.parseDay("2026-01-12"), SessionTimes.parseDay("٢٠٢٦-٠١-١٢"))
        assertNotNull(SessionTimes.parseDay("٢٠٢٦-٠١-١٢"))
        assertEquals(14 * 60 + 30, SessionTimes.parseMinutes("١٤:٣٠"))
        assertEquals(9 * 60 + 5, SessionTimes.parseMinutes("0905"))
    }

    @Test fun aDayThatDoesNotExistIsNotRead() {
        assertEquals(null, SessionTimes.parseDay("2026-02-30"))
        assertEquals(null, SessionTimes.parseMinutes("25:10"))
        assertEquals(null, SessionTimes.parseDay("غير مفهوم"))
    }

    @Test fun theComingSessionComesFirstAndThePastIsMarked() {
        val now = SessionTimes.millis("2026-01-12", 12 * 60)!!
        val rows = SessionTimes.ordered(
            listOf(
                session("past-old", "2026-01-01", "09:00"),
                session("coming-far", "2026-02-20", "10:00"),
                session("past-new", "2026-01-10", "09:00"),
                session("coming-near", "2026-01-13", "09:00")
            ),
            now
        )
        assertEquals(
            listOf("coming-near", "coming-far", "past-new", "past-old"),
            rows.map { it.session.id }
        )
        assertEquals(listOf(false, false, true, true), rows.map { it.past })
    }

    @Test fun aSessionWithoutAReadableTimeIsNeitherComingNorPast() {
        val now = System.currentTimeMillis()
        val rows = SessionTimes.ordered(listOf(session("broken", "غير مفهوم", "غير مفهوم")), now)
        assertEquals(1, rows.size)
        assertFalse(rows[0].past)
    }

    @Test fun theReminderIsTheSessionMinusTheLead() {
        val at = SessionTimes.millis("2026-01-12", 10 * 60)!!
        assertEquals(at - 5 * 60_000L, SessionTimes.reminderAt(at, 5))
        assertEquals(at - 60 * 60_000L, SessionTimes.reminderAt(at, 60))
        assertEquals(at - 24 * 60 * 60_000L, SessionTimes.reminderAt(at, 1440))
        assertEquals(at, SessionTimes.reminderAt(at, 0))
    }

    @Test fun theDayAndTheTimeAreSaidInWords() {
        assertTrue(SessionText.dayLine("2026-01-12").contains("يناير"))
        assertTrue(SessionText.dayLine("2026-01-12").contains("٢٠٢٦"))
        assertEquals("٢:٣٠ مساءً", SessionText.timeLine("14:30"))
        assertEquals("١٠:٠٠ صباحًا", SessionText.timeLine("10:00"))
    }
}
