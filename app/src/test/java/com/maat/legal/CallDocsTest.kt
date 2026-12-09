package com.maat.legal

import com.maat.legal.calls.CallDoc
import com.maat.legal.calls.CallDocs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * اللي التطبيق بيكتبه في مستند المكالمة: الرفض بثلاث حقول بالظبط زي ما القواعد بتسمح، والقراءة
 * بتمشي على مستند ناقص من غير ما تقع.
 *
 * What the app writes into the call document: a decline with exactly the three fields the rules
 * allow, and a read that walks a half-written document without falling over.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CallDocsTest {

    @Test
    fun theDeclineIsTheThreeFieldsTheRulesAllow() {
        val fields = CallDocs.declineFields("callee-1")
        assertEquals(setOf("status", "endedBy", "endedAt"), fields.keys)
        assertEquals(CallDoc.DECLINED, fields["status"])
        assertEquals("callee-1", fields["endedBy"])
        assertTrue("the time is the server's", fields.containsKey("endedAt"))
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
    fun theEndIsTheSameThreeFieldsWithTheEndedStatus() {
        val fields = CallDocs.endFields("caller-1")
        assertEquals(setOf("status", "endedBy", "endedAt"), fields.keys)
        assertEquals(CallDoc.ENDED, fields["status"])
        assertEquals("caller-1", fields["endedBy"])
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
