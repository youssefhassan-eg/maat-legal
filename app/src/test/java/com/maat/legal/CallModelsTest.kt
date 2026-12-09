package com.maat.legal

import com.maat.legal.calls.CallAction
import com.maat.legal.calls.CallInvite
import com.maat.legal.calls.CallState
import com.maat.legal.calls.CallTransitions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * آلة حالة المكالمة الجاية: إيه اللي مسموح في كل حالة، وإيه اللي بيطلع منها. الاختبار ده مابيمسش
 * أندرويد خالص، فالفشل فيه معناه إن المنطق نفسه غلط مش إن الشاشة اتغيّرت.
 *
 * The incoming call's state machine: what each state allows and what comes out of it. Nothing here
 * touches Android, so a failure means the logic is wrong, not that a screen changed.
 */
class CallModelsTest {

    @Test
    fun acceptIsOnlyOpenWhileItRings() {
        assertTrue(CallTransitions.canAccept(CallState.RINGING))
        assertFalse(CallTransitions.canAccept(CallState.ANSWERING))
        assertFalse(CallTransitions.canAccept(CallState.ACCEPTED))
        assertFalse(CallTransitions.canAccept(CallState.DECLINED))
        assertFalse(CallTransitions.canAccept(CallState.ENDED))
        assertFalse(CallTransitions.canAccept(CallState.FAILED))
    }

    @Test
    fun declineIsOpenOnlyWhileItRings() {
        assertTrue(CallTransitions.canDecline(CallState.RINGING))
        assertFalse(
            "after the call started there is no decline, only ending it",
            CallTransitions.canDecline(CallState.ACCEPTED)
        )
        assertFalse(CallTransitions.canDecline(CallState.ANSWERING))
        assertFalse(CallTransitions.canDecline(CallState.DECLINED))
        assertFalse(CallTransitions.canDecline(CallState.ENDED))
        assertFalse(CallTransitions.canDecline(CallState.FAILED))
    }

    @Test
    fun answeringGoesThroughPreparingThenAccepted() {
        assertEquals(CallState.ANSWERING, CallTransitions.next(CallState.RINGING, CallAction.ACCEPT))
        assertNull("the same tap twice does not answer twice", CallTransitions.next(CallState.ANSWERING, CallAction.ACCEPT))
    }

    @Test
    fun aDeclineEndsItFromEitherLiveState() {
        assertEquals(CallState.DECLINED, CallTransitions.next(CallState.RINGING, CallAction.DECLINE))
        assertEquals(CallState.ENDED, CallTransitions.next(CallState.ACCEPTED, CallAction.DECLINE))
    }

    @Test
    fun aTimeoutAndAFailureHaveTheirOwnEndings() {
        assertEquals(CallState.ENDED, CallTransitions.next(CallState.RINGING, CallAction.TIMEOUT))
        assertEquals(CallState.FAILED, CallTransitions.next(CallState.RINGING, CallAction.FAILED))
        assertEquals(CallState.FAILED, CallTransitions.next(CallState.ANSWERING, CallAction.FAILED))
    }

    @Test
    fun aFinishedCallTakesNoMoreActions() {
        for (state in listOf(CallState.DECLINED, CallState.ENDED, CallState.FAILED)) {
            assertTrue(CallTransitions.isFinished(state))
            for (action in CallAction.values()) {
                assertNull("$state + $action", CallTransitions.next(state, action))
            }
        }
        assertFalse(CallTransitions.isFinished(CallState.RINGING))
        assertFalse(CallTransitions.isFinished(CallState.ACCEPTED))
    }

    @Test
    fun aCallMessageBecomesAnInvite() {
        val invite = CallInvite.fromData(
            mapOf(
                "type" to "call",
                "callId" to "call-1",
                "fromUid" to "uid-9",
                "callerName" to "أ. أحمد",
                "callerRole" to "teacher"
            )
        )
        assertEquals("call-1", invite?.callId)
        assertEquals("uid-9", invite?.fromUid)
        assertEquals("أ. أحمد", invite?.callerName)
        assertEquals("teacher", invite?.callerRole)
    }

    @Test
    fun aMessageThatIsNotACallIsIgnored() {
        assertNull(CallInvite.fromData(mapOf("type" to "update", "callId" to "call-1", "fromUid" to "uid-9")))
        assertNull(CallInvite.fromData(emptyMap()))
    }

    @Test
    fun aCallWithoutAnIdOrACallerIsIgnored() {
        assertNull(CallInvite.fromData(mapOf("type" to "call", "callId" to "", "fromUid" to "uid-9")))
        assertNull(CallInvite.fromData(mapOf("type" to "call", "callId" to "call-1")))
        assertNull("a path in the id would reach the wrong document", CallInvite.fromData(
            mapOf("type" to "call", "callId" to "calls/other", "fromUid" to "uid-9")
        ))
    }

    @Test
    fun anUnknownRoleIsReadAsAStudent() {
        val invite = CallInvite.fromData(mapOf("type" to "call", "callId" to "c", "fromUid" to "u", "callerRole" to "admin"))
        assertEquals(CallInvite.ROLE_STUDENT, invite?.callerRole)
    }

    @Test
    fun aMissingNameIsEmptySoTheScreenCanSaySomeone() {
        val invite = CallInvite.fromData(mapOf("type" to "call", "callId" to "c", "fromUid" to "u"))
        assertEquals("", invite?.callerName)
    }
}
