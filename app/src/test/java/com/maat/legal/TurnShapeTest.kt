package com.maat.legal

import com.maat.legal.calls.CallApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * شكل الرد اللي من غير `turn` مقروء: فاضي، ولا مفيهوش `turn`، ولا فيه `turn` وعناوينه مرفوضة — وعدد
 * العناوين بعد الفلترة، والبريفيكس بس من غير أي جزء من العنوان نفسه ولا من الاعتماد.
 *
 * The shape of a reply with no usable `turn`, readable: empty, no `turn` at all, or a `turn` whose
 * addresses were rejected — with the count after filtering and the prefix alone, never any part of an
 * address or of the credential.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class TurnShapeTest {

    @Test
    fun anEmptyOrBrokenBodySaysEmpty() {
        assertEquals("body=empty urls=0 prefixes=none", CallApi.turnShape(""))
        assertEquals("body=empty urls=0 prefixes=none", CallApi.turnShape("   "))
        assertEquals("body=empty urls=0 prefixes=none", CallApi.turnShape("<html>gateway</html>"))
    }

    @Test
    fun aBodyWithoutTurnSaysSo() {
        assertEquals("body=no_turn urls=0 prefixes=none", CallApi.turnShape("{\"ok\":true}"))
        assertEquals("body=no_turn urls=0 prefixes=none", CallApi.turnShape("{\"callId\":\"c-1\",\"calleeName\":\"x\"}"))
        assertEquals("body=no_turn urls=0 prefixes=none", CallApi.turnShape("{\"turn\":\"turn:h:3478\"}"))
    }

    @Test
    fun anUppercaseSchemeIsRejectedAndItsPrefixIsAllThatIsSaid() {
        val body = "{\"turn\":{\"urls\":[\"TURN:relay.example.com:3478\"],\"username\":\"u\",\"credential\":\"c\"}}"
        val shape = CallApi.turnShape(body)
        assertEquals("body=turn_unusable urls=0 prefixes=TURN", shape)
        assertFalse("no host leaves the line", shape.contains("example"))
        assertFalse("no secret leaves the line", shape.contains("credential") || shape.contains("\"c\""))
    }

    @Test
    fun anAddressWithNoSchemeIsCountedAsNone() {
        val body = "{\"turn\":{\"urls\":[\"relay.example.com:3478\"],\"username\":\"u\",\"credential\":\"c\"}}"
        assertEquals("body=turn_unusable urls=0 prefixes=none", CallApi.turnShape(body))
    }

    @Test
    fun theCountIsAfterFilteringAndThePrefixesAreDistinct() {
        val body = "{\"turn\":{\"urls\":[\"turn:relay.example.com:3478\",\"stun:stun.example.com:19302\",\"relay.example.com:3479\"],\"username\":\"u\",\"credential\":\"c\"}}"
        val shape = CallApi.turnShape(body)
        // التلاتة في الرد، واتنين بس عدّوا الفلتر، والتالت من غير بريفيكس بيتقال none.
        // Three in the reply, only two passed the filter, and the scheme-less one is said as none.
        assertEquals("body=turn_ok urls=2 prefixes=turn,stun,none", shape)
        assertFalse(shape.contains("example"))
    }

    @Test
    fun aUsableTurnIsNeverReportedAsAMissingOne() {
        val body = "{\"turn\":{\"urls\":[\"turn:relay.example.com:3478\"],\"username\":\"u\",\"credential\":\"c\"}}"
        assertTrue("a usable turn reads fine", CallApi.turnShape(body).startsWith("body=turn_ok"))
        assertTrue("and it is not a missing turn", CallApi.parseTurn(body) != null)
    }

    @Test
    fun theLineCarriesTheShapeAfterTheStatusAndTheCode() {
        assertEquals("route=start status=200 turn=none error=none body=no_turn urls=0 prefixes=none",
            com.maat.legal.calls.CallDiagnostics.relayLine("start", 200, "", "body=no_turn urls=0 prefixes=none"))
        assertEquals("route=answer status=502 turn=none error=upstream_error",
            com.maat.legal.calls.CallDiagnostics.relayLine("answer", 502, "upstream_error"))
    }
}
