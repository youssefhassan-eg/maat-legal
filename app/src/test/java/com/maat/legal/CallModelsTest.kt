package com.maat.legal

import com.maat.legal.calls.CallAction
import com.maat.legal.calls.CallDoc
import com.maat.legal.calls.CallInvite
import com.maat.legal.calls.CallMember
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

/**
 * الأعضاء على مستند المكالمة: مين جوه، ومين بيترن عليه، ومين خرج، والمستند القديم اللي مافيهوش
 * حقول أعضاء بيتقري كأن طرفيه بس هما اللي في المكالمة.
 *
 * The members on the call document: who is inside, who is being rung, who left, and an old document
 * with no member fields reading as if its two sides are all there is.
 */
class CallMembersTest {

    private fun doc() = CallDoc.from(
        mapOf(
            "status" to "accepted",
            "callerUid" to "a",
            "calleeUid" to "b",
            "callerName" to "يوسف",
            "calleeName" to "صديق",
            "participants" to listOf("a", "b", "c"),
            "m_a" to mapOf("state" to "joined", "name" to "يوسف", "role" to "student", "lastSeen" to 5L),
            "m_b" to mapOf("state" to "left", "name" to "صديق", "role" to "student", "lastSeen" to 7L),
            "m_c" to mapOf("state" to "ringing", "name" to "أ. أحمد", "role" to "teacher", "lastSeen" to 9L)
        )
    )

    @Test
    fun theMembersAreReadWithTheirStateAndTheirName() {
        val doc = doc()
        assertEquals(listOf("a", "b", "c"), doc.participants)
        assertEquals(3, doc.members.size)
        assertEquals(CallMember.JOINED, doc.stateOf("a"))
        assertEquals(CallMember.LEFT, doc.stateOf("b"))
        assertEquals(CallMember.RINGING, doc.stateOf("c"))
        assertEquals("أ. أحمد", doc.nameOf("c"))
        assertEquals(5L, doc.members["a"]?.lastSeen)
    }

    @Test
    fun onlyTheJoinedMembersAreInside() {
        assertEquals(listOf("a"), doc().joinedUids())
        assertEquals(1, doc().insideCount())
    }

    @Test
    fun everyMemberOfTheCallIsAMemberAndNobodyElse() {
        val doc = doc()
        assertTrue(doc.isMember("a"))
        assertTrue(doc.isMember("c"))
        assertFalse("somebody outside is not a member", doc.isMember("z"))
        assertFalse("a blank id is nobody", doc.isMember(""))
    }

    @Test
    fun anOldDocumentWithNoMemberFieldsStillKnowsItsTwoSides() {
        val old = CallDoc.from(mapOf("status" to "accepted", "callerUid" to "a", "calleeUid" to "b", "calleeName" to "صديق"))
        assertTrue(old.isMember("a"))
        assertTrue(old.isMember("b"))
        assertEquals("with no member fields the two sides are the call", 1, old.insideCount())
        assertEquals("the name comes from the side, not a member field", "صديق", old.nameOf("b"))
        assertEquals("no field yet reads as still ringing", CallMember.RINGING, old.stateOf("a"))
    }

    @Test
    fun aMemberFieldThatIsNotAMapIsSkippedNotCrashed() {
        val doc = CallDoc.from(mapOf("status" to "accepted", "m_a" to "joined", "m_" to mapOf("state" to "joined")))
        assertEquals("a field that is not a map is skipped", 0, doc.members.size)
    }
}
