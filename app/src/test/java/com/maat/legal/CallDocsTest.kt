package com.maat.legal

import com.maat.legal.calls.CallDoc
import com.maat.legal.calls.CallDocs
import com.maat.legal.calls.CallMember
import com.maat.legal.calls.LegDoc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * اللي التطبيق بيكتبه في مستند المكالمة والـleg: الرفض والقفل بحقولهم اللي القواعد بتسمح بيها، وحقل
 * العضو اللي بيقول إنه خرج، والـleg اللي بيتقرا ويتكتب للزوج بس، والقراءة بتمشي على مستند ناقص من
 * غير ما تقع.
 *
 * What the app writes into the call document and the leg: a decline and an end with the fields the
 * rules allow, the member field saying the person left, the leg read and written for that pair alone,
 * and a read that walks a half-written document without falling over.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CallDocsTest {

    @Test
    fun theDeclineCarriesItsOwnFieldsAndSaysTheDeclinerLeft() {
        val fields = CallDocs.declineFields("callee-1")
        assertEquals(setOf("status", "endedBy", "endedAt", "m_callee-1.state", "m_callee-1.lastSeen"), fields.keys)
        assertEquals(CallDoc.DECLINED, fields["status"])
        assertEquals("callee-1", fields["endedBy"])
        assertTrue("the time is the server's", fields.containsKey("endedAt"))
        // الرفض معناه إن اللي رفض خرج، والقواعد بترفض رفض من غير الخروج ده. والخروج بيتكتب بمسار
        // الحقل نفسه، عشان الاسم والدور اللي الـWorker كتبهم ما يتمسحوش والكتابة تتعرض.
        // A decline means the decliner left, and the rules refuse a decline without that exit. The
        // exit is written at the field's own path, so the name and role the Worker wrote are not wiped
        // and the write is not refused.
        assertEquals(CallMember.LEFT, fields["m_callee-1.state"])
        assertTrue("and the heartbeat goes with it", fields.containsKey("m_callee-1.lastSeen"))
    }

    @Test
    fun aDeclineGoesToTheCallWithThoseFields() {
        var seenId: String? = null
        var seenFields: Map<String, Any>? = null
        var answered: Boolean? = null
        CallDocs.writeOverride = { callId, fields, done ->
            seenId = callId
            seenFields = fields
            done(Result.success(Unit))
            answered = true
        }
        try {
            CallDocs.decline("call-1", "callee-1") { }
            assertEquals("call-1", seenId)
            assertEquals("declined", seenFields?.get("status"))
            assertEquals("callee-1", seenFields?.get("endedBy"))
            assertEquals(true, answered)
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun theEndIsTheSameFieldsWithTheEndedStatus() {
        val fields = CallDocs.endFields("caller-1")
        assertEquals(setOf("status", "endedBy", "endedAt", "m_caller-1.state", "m_caller-1.lastSeen"), fields.keys)
        assertEquals(CallDoc.ENDED, fields["status"])
        assertEquals("caller-1", fields["endedBy"])
        assertEquals(CallMember.LEFT, fields["m_caller-1.state"])
    }

    @Test
    fun aMemberWriteIsTheStateAndTheHeartbeatAndNothingElse() {
        // مسار الحقل مش خريطة: الكتابة بخريطة بتستبدل حقل العضو كله، فالاسم والدور بيتمسحوا والقواعد
        // بترفض، والنبضة ما بتوصلش، والصوت بيقطع بعد ٩٠ ثانية.
        // The field path, not a map: a map write replaces the whole member field, so the name and role
        // are wiped, the rules refuse it, the heartbeat never lands, and the audio dies after ninety
        // seconds.
        val fields = CallDocs.memberFields("me-1", CallMember.JOINED)
        assertEquals(setOf("m_me-1.state", "m_me-1.lastSeen"), fields.keys)
        assertEquals(CallMember.JOINED, fields["m_me-1.state"])
        assertTrue("the heartbeat is the server's time", fields.containsKey("m_me-1.lastSeen"))
    }

    @Test
    fun theTwoSidesOfAPairNameTheirLegTheSameWay() {
        assertEquals("a_b", CallDocs.legId("a", "b"))
        assertEquals("the same leg whichever side computes it", CallDocs.legId("b", "a"), CallDocs.legId("a", "b"))
        assertEquals("call-1/legs/a_b", CallDocs.legPath("call-1", CallDocs.legId("a", "b")))
    }

    @Test
    fun theLegOfferAndAnswerKeepToTheFieldsTheRulesAccept() {
        val uids = listOf("a", "b")
        assertEquals(setOf("uids", "offer", "createdAt", "updatedAt"), CallDocs.legOfferFields(uids, "v=0").keys)
        assertEquals(
            "the offer write never touches the answer, so a second offer does not clear it",
            false,
            CallDocs.legOfferFields(uids, "v=0").containsKey("answer")
        )
        assertEquals(setOf("uids", "answer", "createdAt", "updatedAt"), CallDocs.legAnswerFields(uids, "v=0").keys)
        assertEquals(uids, CallDocs.legOfferFields(uids, "v=0")["uids"])
    }

    @Test
    fun aLegCandidateCarriesTheIdOfWhoeverWroteIt() {
        val fields = CallDocs.legCandidateFields(listOf("a", "b"), "b", listOf("c1", "c2"))
        assertEquals(setOf("uids", "candidates", "createdAt", "updatedAt"), fields.keys)
        // المرشح بيتخزن ومعاه معرّف اللي كتبه، والطرف التاني هو اللي بيقراه.
        // The candidate is stored with its writer's id, and the other side is what reads it.
        val leg = LegDoc(uids = listOf("a", "b"), candidates = listOf("b|c1", "a|c2"))
        assertEquals(listOf("c2"), leg.candidatesFrom("b"))
        assertEquals(listOf("c1"), leg.candidatesFrom("a"))
        assertEquals("nobody reads their own candidates", emptyList<String>(), leg.candidatesFrom("c"))
    }

    @Test
    fun aLegIsWatchedOnItsOwnPathOrNotAtAll() {
        var seenCall: String? = null
        var seenPair: String? = null
        CallDocs.legWatchOverride = { callId, pairId, _ ->
            seenCall = callId
            seenPair = pairId
        }
        try {
            assertNull("no call, no listener", CallDocs.watchLeg("", "a_b") { })
            assertNull("no pair, no listener", CallDocs.watchLeg("call-1", "") { })
            CallDocs.watchLeg("call-1", "a_b") { }
            assertEquals("call-1", seenCall)
            assertEquals("a_b", seenPair)
        } finally {
            CallDocs.legWatchOverride = null
        }
    }

    @Test
    fun aLegThatArrivesHalfWrittenReadsWithoutFallingOver() {
        val leg = LegDoc.from(mapOf("uids" to listOf("a", "b"), "offer" to "v=0", "candidates" to listOf("a|x", 5)))
        assertEquals(listOf("a", "b"), leg.uids)
        assertEquals("v=0", leg.offer)
        assertEquals("", leg.answer)
        assertEquals("a value that is not text is skipped", listOf("a|x"), leg.candidates)
        assertEquals("an empty leg is empty, not broken", LegDoc(), LegDoc.from(mapOf()))
    }

    @Test
    fun aDeclineWithNoCallOrNoAccountSendsNothing() {
        var called = false
        CallDocs.writeOverride = { _, _, _ -> called = true }
        try {
            CallDocs.decline("", "callee-1") { }
            CallDocs.decline("call-1", "") { }
            assertTrue("nothing was written", !called)
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun aHalfWrittenDocumentIsReadWithoutFallingOver() {
        val doc = CallDoc.from(mapOf("status" to "declined", "calleeName" to "يوسف"))
        assertEquals("declined", doc.status)
        assertEquals("يوسف", doc.calleeName)
        assertEquals("", doc.callerUid)
        assertEquals("", doc.endedBy)
    }

    @Test
    fun aDocumentWithTheWrongTypesReadsAsEmpty() {
        val doc = CallDoc.from(mapOf("status" to 5, "callerUid" to true))
        assertEquals("", doc.status)
        assertEquals("", doc.callerUid)
    }

    @Test
    fun watchingWithNoCallDoesNothing() {
        var called = false
        CallDocs.watchOverride = { _, _ -> called = true }
        try {
            assertNull("no listener without a call", CallDocs.watch("") { })
            assertTrue("nothing was listened to", !called)
        } finally {
            CallDocs.watchOverride = null
        }
    }
}
