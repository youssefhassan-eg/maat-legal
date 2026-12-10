package com.maat.legal

import com.maat.legal.calls.CallDiagnostics
import com.maat.legal.calls.CallPush
import com.maat.legal.util.ErrorLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * سطور تشخيص المكالمات: إشعار `call` ما اتفهمش بيسيب سطر فيه معرّف المكالمة، والرد من غير `turn`
 * بيسيب سطر فيه المسار والحالة والكود. الرسالة اللي مش مكالمة مابتسيبش أي سطر.
 *
 * The call diagnostic lines: a `call` push that was not understood leaves a line with its call id, and
 * a reply with no `turn` leaves a line with the route, the status and the code. A message that is not
 * a call leaves no line at all.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class CallDiagnosticsTest {

    private fun context() = org.robolectric.RuntimeEnvironment.getApplication()

    private fun lines() = ErrorLog.recent(context())

    @Test
    fun aCallPushThatCannotBeReadLeavesALineWithItsCallId() {
        ErrorLog.clear(context())
        // إشعار نوعه call ومعاه معرّف المكالمة بس، من غير fromUid: ده الشكل اللي بيتفهمش.
        // A push of type call with its call id but no fromUid: this is the shape that is not understood.
        val unreadable = mapOf("type" to "call", "callId" to "call-7")
        assertFalse("it is still not a handled call", CallPush.handle(context(), unreadable))
        val line = lines().firstOrNull { it.contains("call_push") }.orEmpty()
        assertTrue("a line about the unreadable push exists", line.isNotEmpty())
        assertTrue("the line carries the call id", line.contains("callId=call-7"))
        assertTrue("and says the push had no sender", line.contains("fromUid=none"))
    }

    @Test
    fun aMessageThatIsNotACallLeavesNoCallLine() {
        ErrorLog.clear(context())
        assertFalse(CallPush.handle(context(), mapOf("type" to "update", "versionCode" to "38")))
        assertFalse(CallPush.handle(context(), emptyMap()))
        assertTrue("nothing about calls is written for a non-call message",
            lines().none { it.contains("call_push") })
    }

    @Test
    fun aCallThatIsUnderstoodLeavesNoPushLine() {
        ErrorLog.clear(context())
        val good = mapOf("type" to "call", "callId" to "call-8", "fromUid" to "uid-9", "callerName" to "أ. أحمد")
        try {
            assertTrue("a whole call push is handled", CallPush.handle(context(), good))
            assertTrue("a handled call writes no diagnostic line",
                lines().none { it.contains("call_push") })
        } finally {
            com.maat.legal.calls.IncomingRing.stop()
            com.maat.legal.calls.CallNotifications.cancel(context())
        }
    }

    @Test
    fun thePushLineSaysNoneWhenThePushCarriedNothing() {
        val line = CallDiagnostics.pushLine(mapOf("type" to "call"))
        assertTrue(line.contains("callId=none"))
        assertTrue(line.contains("fromUid=none"))
        assertTrue(line.contains("role=none"))
    }

    @Test
    fun theRelayLineSaysTheRouteTheStatusAndTheCode() {
        assertEquals("route=answer status=200 turn=none error=none",
            CallDiagnostics.relayLine("answer", 200, ""))
        assertEquals("route=start status=200 turn=none error=none",
            CallDiagnostics.relayLine("start", 200, "  "))
        assertEquals("route=join status=503 turn=none error=relay_down",
            CallDiagnostics.relayLine("join", 503, "relay_down"))
    }

    @Test
    fun theFailedRequestLineSaysWhichRouteFailedAndHow() {
        assertEquals("route=answer request_failed=net_timeout",
            CallDiagnostics.relayFailedLine("answer", "net_timeout"))
        assertEquals("route=join request_failed=none",
            CallDiagnostics.relayFailedLine("join", ""))
    }

    @Test
    fun theTwoAreasAreDistinctSoTheLogSaysWhichFaultItWas() {
        assertTrue(CallDiagnostics.AREA_PUSH != CallDiagnostics.AREA_RELAY)
        assertEquals("call_push", CallDiagnostics.AREA_PUSH)
        assertEquals("call_relay", CallDiagnostics.AREA_RELAY)
    }
}
