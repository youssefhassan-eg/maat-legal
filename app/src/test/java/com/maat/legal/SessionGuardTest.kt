package com.maat.legal

import com.maat.legal.ui.SessionGuard
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionGuardTest {
    private var clock = 1_000_000L

    private fun away(ms: Long) {
        SessionGuard.now = { clock }
        SessionGuard.appWentToBackground()
        clock += ms
        SessionGuard.appCameToForeground()
    }

    @After fun tearDown() = SessionGuard.reset()

    @Test fun aLongAbsenceSendsThePersonHomeOnce() {
        away(SessionGuard.LIMIT_MS + 1)
        assertTrue(SessionGuard.consumeHomeRequest())
        assertFalse(SessionGuard.consumeHomeRequest())
    }

    @Test fun aShortAbsenceKeepsTheScreen() {
        away(SessionGuard.LIMIT_MS - 1000)
        assertFalse(SessionGuard.consumeHomeRequest())
    }

    @Test fun theSameScreenOptionNeverSendsHome() {
        SessionGuard.enabled = false
        away(SessionGuard.LIMIT_MS * 10)
        assertFalse(SessionGuard.consumeHomeRequest())
    }
}
