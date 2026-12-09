package com.maat.legal

import com.maat.legal.calls.CallAdded
import com.maat.legal.calls.CallApi
import com.maat.legal.calls.CallFailure
import com.maat.legal.calls.CallStart
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * نداءات المكالمات: شكل الطلب، والفحوصات اللي قبله، وشكل الخطأ اللي راجع من الـWorker، والانضمام
 * والإضافة كمان. الاختبار بيمشي على الفحوصات نفسها بدل الشبكة، فمابيعلقش على إنترنت ومابيبعتش توكن
 * لأي مكان.
 *
 * The call routes: the request shape, the checks before it, the error shape coming back from the
 * Worker, and joining and adding too. The test walks the checks themselves instead of the network,
 * so it neither waits on the internet nor sends a token anywhere.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CallApiTest {

    @Test
    fun everyNetworkExceptionGetsItsOwnShortCode() {
        assertEquals("net_dns", CallApi.classify(java.net.UnknownHostException("x")).code)
        assertEquals("net_timeout", CallApi.classify(java.net.SocketTimeoutException("x")).code)
        assertEquals("net_connect", CallApi.classify(java.net.ConnectException("x")).code)
        assertEquals("net_ssl", CallApi.classify(javax.net.ssl.SSLException("x")).code)
        assertEquals("net_io", CallApi.classify(java.io.IOException("x")).code)
        assertEquals("net_main", CallApi.classify(android.os.NetworkOnMainThreadException()).code)
        assertEquals("err_IllegalStateException", CallApi.classify(IllegalStateException("x")).code)
        val own = CallFailure("conflict", "سطر")
        assertTrue("a CallFailure passes through untouched", CallApi.classify(own) === own)
    }

    @Test
    fun theBodyCarriesTheCallId() {
        val body = JSONObject(CallApi.body("call-1"))
        assertEquals("call-1", body.getString("callId"))
        assertEquals("nothing else is sent", 1, body.length())
    }

    @Test
    fun aBuildWithNoAddressIsRefusedBeforeAnythingLeaves() {
        assertEquals("no_endpoint", CallApi.guard("tok", "call-1", false)?.code)
    }

    @Test
    fun aMissingTokenIsRefused() {
        assertEquals("no_token", CallApi.guard("", "call-1", true)?.code)
        assertEquals("no_token", CallApi.guard("   ", "call-1", true)?.code)
    }

    @Test
    fun aMissingCallIdIsRefused() {
        assertEquals("bad_request", CallApi.guard("tok", "", true)?.code)
    }

    @Test
    fun everythingInPlaceGoesThrough() {
        assertNull(CallApi.guard("tok", "call-1", true))
    }

    @Test
    fun aRefusalKeepsItsCodeAndItsArabicLine() {
        val body = """{"error":{"code":"call_not_ringing","message_ar":"المكالمة دي مش بترن دلوقتي."}}"""
        val failure = CallApi.parseError(409, body)
        assertEquals("call_not_ringing", failure.code)
        assertEquals("المكالمة دي مش بترن دلوقتي.", failure.messageAr)
    }

    @Test
    fun aFailureWithNoBodyStillGetsACode() {
        val failure = CallApi.parseError(502, "<html>502</html>")
        assertEquals("http_502", failure.code)
        assertEquals("", failure.messageAr)
    }

    @Test
    fun aRefusalWithNoCodeFallsBackToTheStatus() {
        val failure = CallApi.parseError(403, """{"error":{"message_ar":"مش مسموح."}}""")
        assertEquals("http_403", failure.code)
        assertEquals("مش مسموح.", failure.messageAr)
    }

    @Test
    fun theStartBodyCarriesTheCalleeAndNothingElse() {
        val body = JSONObject(CallApi.startBody("uid-9"))
        assertEquals("uid-9", body.getString("calleeUid"))
        assertEquals(1, body.length())
    }

    @Test
    fun theStartReplyGivesTheCallIdAndTheName() {
        val started = CallApi.parseStart("""{"callId":"call-7","calleeName":"يوسف","turn":{"username":"u"}}""")
        assertEquals("call-7", started?.callId)
        assertEquals("يوسف", started?.calleeName)
    }

    @Test
    fun aStartReplyWithNoCallIdIsNotACall() {
        assertNull("no id, no call", CallApi.parseStart("""{"calleeName":"يوسف"}"""))
        assertNull("not json at all", CallApi.parseStart("<html>502</html>"))
    }

    @Test
    fun theStartStandInTakesTheSamePathAsTheNetwork() {
        CallApi.startOverride = { uid ->
            if (uid == "uid-9") {
                Result.success(CallStart("call-7", "يوسف"))
            } else {
                Result.failure(CallFailure("forbidden", "مش مسموح بالمكالمة دي."))
            }
        }
        assertEquals("call-7", CallApi.start("token", "uid-9").getOrNull()?.callId)
        assertEquals(
            "forbidden",
            (CallApi.start("token", "uid-8").exceptionOrNull() as CallFailure).code
        )
        CallApi.startOverride = null
    }

    @Test
    fun startingWithTheAccountGoesThroughTheSameStandIn() {
        CallApi.startOverride = { Result.success(CallStart("call-7", "يوسف")) }
        var got: CallStart? = null
        CallApi.startWithAccount("uid-9") { result -> got = result.getOrNull() }
        assertEquals("call-7", got?.callId)
        CallApi.startOverride = null
    }

    @Test
    fun theAddBodyCarriesTheCallAndThePersonAdded() {
        val body = JSONObject(CallApi.addBody("call-1", "uid-9"))
        assertEquals("call-1", body.getString("callId"))
        assertEquals("uid-9", body.getString("uid"))
        assertEquals("nothing else is sent", 2, body.length())
    }

    @Test
    fun theAddReplyGivesTheCallTheNameAndTheHeadCount() {
        val added = CallApi.parseAdd("""{"callId":"call-1","calleeName":"أ. أحمد","participants":3,"group":true}""")
        assertEquals("call-1", added?.callId)
        assertEquals("أ. أحمد", added?.calleeName)
        assertEquals(3, added?.participants)
        assertNull("no id, no call", CallApi.parseAdd("""{"calleeName":"أ. أحمد"}"""))
        assertNull("not json at all", CallApi.parseAdd("<html>409</html>"))
    }

    @Test
    fun addingWithNobodyToAddIsRefusedBeforeAnythingLeaves() {
        assertEquals(
            "bad_request",
            (CallApi.addPerson("token", "call-1", "  ").exceptionOrNull() as CallFailure).code
        )
        assertEquals("bad_request", CallApi.guard("tok", "", true)?.code)
    }

    @Test
    fun theAddStandInTakesTheSamePathAsTheNetwork() {
        CallApi.addOverride = { callId, uid ->
            if (uid == "uid-9") {
                Result.success(CallAdded(callId, "أ. أحمد", 3))
            } else {
                Result.failure(CallFailure("full", "المكالمة كاملة."))
            }
        }
        assertEquals(3, CallApi.addPerson("token", "call-1", "uid-9").getOrNull()?.participants)
        assertEquals(
            "full",
            (CallApi.addPerson("token", "call-1", "uid-8").exceptionOrNull() as CallFailure).code
        )
        var got: CallAdded? = null
        CallApi.addWithAccount("call-1", "uid-9") { result -> got = result.getOrNull() }
        assertEquals("call-1", got?.callId)
        CallApi.addOverride = null
    }

    @Test
    fun theJoinStandInTakesTheSamePathAsTheNetwork() {
        CallApi.joinOverride = { callId ->
            if (callId == "call-1") {
                Result.success(null)
            } else {
                Result.failure(CallFailure("call_not_active", "المكالمة دي خلصت."))
            }
        }
        assertTrue("a member joins a live call", CallApi.joinWithTurn("token", "call-1").isSuccess)
        assertEquals(
            "call_not_active",
            (CallApi.joinWithTurn("token", "call-2").exceptionOrNull() as CallFailure).code
        )
        var seen = false
        CallApi.joinWithAccount("call-1") { result -> seen = result.isSuccess }
        assertTrue("joining with the account goes through the same stand-in", seen)
        CallApi.joinOverride = null
    }

    @Test
    fun joiningGoesThroughTheSameChecksAsEveryOtherCallRoute() {
        assertEquals("no_token", CallApi.guard("", "call-1", true)?.code)
        assertEquals("bad_request", CallApi.guard("tok", " ", true)?.code)
        assertNull("nothing in the way when everything is there", CallApi.guard("tok", "call-1", true))
    }

    @Test
    fun theStandInTakesTheSamePathAsTheNetwork() {
        CallApi.senderOverride = { callId ->
            if (callId == "call-1") Result.success(Unit) else Result.failure(CallFailure("call_not_found", "المكالمة مش موجودة."))
        }
        assertTrue(CallApi.answer("token", "call-1").isSuccess)
        assertEquals(
            "call_not_found",
            (CallApi.answer("token", "call-2").exceptionOrNull() as CallFailure).code
        )
        CallApi.senderOverride = null
    }
}
