package com.maat.legal

import android.media.AudioManager
import com.maat.legal.calls.AudioRouter
import com.maat.legal.calls.CallApi
import com.maat.legal.calls.CallDoc
import com.maat.legal.calls.CallDocs
import com.maat.legal.calls.CallFailure
import com.maat.legal.calls.CallVoice
import com.maat.legal.calls.LegDoc
import com.maat.legal.calls.SignalCandidate
import com.maat.legal.calls.TurnConfig
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * صوت الleg من غير WebRTC: قراءة خادم الترحيل، وشكل المرشحين، وإن كل كتابة في الleg بتلتزم بالحقول
 * والحدود اللي قواعد فايرستور المنشورة بتقبلها، وإن الطرفين بيتبادلوا العرض والرد والمرشحين بالترتيب
 * الصح، وإن مرشحين الواحد ما بيرجعوش ليه، وإن المستند القديم بيتقري لمكالمة الاتنين بس، ووضع الصوت
 * بيرجع طبيعي أول ما آخر leg يخرج.
 *
 * Leg voice without WebRTC: reading the relay server, the shape of the candidates, every write into
 * the leg keeping to the fields and limits the published Firestore rules accept, the two sides trading
 * offer, answer and candidates in the right order, nobody's own candidates coming back to them, the
 * old document read for a two-person call only, and the audio mode returning to normal the moment the
 * last leg leaves.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CallVoiceTest {

    private val relay = TurnConfig(listOf("turn:relay.example:3478"), "user", "secret")
    private val writes = ArrayList<Pair<String, Map<String, Any>>>()
    private var held: ((Result<Unit>) -> Unit)? = null
    private var holdWrites = false
    private var failWhen: (Map<String, Any>) -> Boolean = { false }
    private val engine = FakeVoiceEngine()
    private val events = ArrayList<String>()

    private val callback = object : CallVoice.Callback {
        override fun connected() { events.add("connected") }
        override fun weak() { events.add("weak") }
        override fun failed(code: String) { events.add("failed:" + code) }
    }

    private fun ctx() = RuntimeEnvironment.getApplication()

    private fun audio() = ctx().getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager

    private fun voice(asCaller: Boolean) =
        CallVoice("call-1", "u2", "me-1", asCaller, engine, AudioRouter(ctx()), callback)

    private fun legacyVoice(asCaller: Boolean) =
        CallVoice("call-1", "u2", "me-1", asCaller, engine, AudioRouter(ctx()), callback, legacy = true)

    @Before
    fun standIn() {
        CallDocs.writeOverride = { id, fields, done ->
            writes.add(id to fields)
            if (holdWrites) {
                held = done
            } else if (failWhen(fields)) {
                done(Result.failure(CallFailure("x", "")))
            } else {
                done(Result.success(Unit))
            }
        }
    }

    @After
    fun clear() {
        CallDocs.writeOverride = null
    }

    // ---- خادم الترحيل / The relay server ----

    @Test
    fun theRelayIsReadFromAnArrayOrOneString() {
        val many = TurnConfig.from(JSONObject("""{"urls":["stun:a:3478","turn:a:3478?transport=udp","turns:a:5349"],"username":"u","credential":"c"}"""))
        assertEquals(3, many?.urls?.size)
        assertEquals("u", many?.username)
        assertEquals("c", many?.credential)
        val one = TurnConfig.from(JSONObject("""{"urls":"stun:b:3478"}"""))
        assertEquals(listOf("stun:b:3478"), one?.urls)
        assertEquals("a STUN-only reply has no secret", "", one?.credential)
    }

    @Test
    fun aRelayWithNoUsableAddressIsNothing() {
        assertNull(TurnConfig.from(null))
        assertNull(TurnConfig.from(JSONObject("""{"urls":[]}""")))
        assertNull("an address with another scheme is not trusted", TurnConfig.from(JSONObject("""{"urls":["http://evil.example"]}""")))
        assertNull(TurnConfig.parse("not json"))
        assertNull(TurnConfig.parse(""))
    }

    @Test
    fun theRelayCapsItsAddressesAndNeverPrintsItsSecret() {
        val urls = (1..20).joinToString(",") { "\"turn:h$it:3478\"" }
        assertEquals(TurnConfig.MAX_URLS, TurnConfig.from(JSONObject("""{"urls":[$urls]}"""))?.urls?.size)
        assertFalse("the secret is not in the text form", relay.toString().contains("secret"))
        assertFalse(relay.toString().contains("user"))
    }

    @Test
    fun theRelayTravelsInTheIntentAndComesBackWhole() {
        assertEquals(relay, TurnConfig.parse(TurnConfig.toJson(relay)))
    }

    @Test
    fun theStartReplyCarriesTheRelay() {
        val started = CallApi.parseStart("""{"callId":"c1","calleeName":"يوسف","turn":{"urls":["turn:r:3478"],"username":"u","credential":"p","ttl":600}}""")
        assertEquals("c1", started?.callId)
        assertEquals(listOf("turn:r:3478"), started?.turn?.urls)
        assertNull("no relay in the reply, none in the start", CallApi.parseStart("""{"callId":"c1"}""")?.turn)
    }

    @Test
    fun theAnswerReplyCarriesTheRelay() {
        assertEquals(listOf("turn:r:3478"), CallApi.parseTurn("""{"turn":{"urls":["turn:r:3478"],"username":"u","credential":"p"}}""")?.urls)
        assertNull(CallApi.parseTurn("""{"ok":true}"""))
        assertNull(CallApi.parseTurn("<html>"))
    }

    // ---- المرشحين / The candidates ----

    @Test
    fun aCandidateSurvivesTheTripThroughTheDocument() {
        val sent = SignalCandidate("0", 0, "candidate:1 1 udp 2122260223 10.0.0.2 50000 typ host")
        assertEquals(sent, SignalCandidate.decode(sent.encode()))
    }

    @Test
    fun aBrokenCandidateIsSkippedNotCrashed() {
        assertNull(SignalCandidate.decode("not json"))
        assertNull(SignalCandidate.decode("""{"m":"0","i":0}"""))
        assertNull("an oversized candidate is refused", SignalCandidate.decode(JSONObject().put("s", "x".repeat(2000)).toString()))
    }

    // ---- الكتابة في المستند / Writing into the document ----

    @Test
    fun everyWriteKeepsToTheFieldsTheRulesAccept() {
        assertEquals(setOf("offer", "updatedAt"), CallDocs.offerFields("v=0").keys)
        assertEquals(setOf("answer", "updatedAt"), CallDocs.answerFields("v=0").keys)
        assertEquals("the caller writes only its own candidates", setOf("callerCandidates", "updatedAt"), CallDocs.candidateFields(true, listOf("a")).keys)
        assertEquals("the callee writes only its own candidates", setOf("calleeCandidates", "updatedAt"), CallDocs.candidateFields(false, listOf("a")).keys)
    }

    @Test
    fun theDocumentCarriesTheSignalsBothWays() {
        val doc = CallDoc.from(
            mapOf(
                "status" to "accepted",
                "offer" to "v=0\r\no=- 1\r\n",
                "answer" to "v=0\r\no=- 2\r\n",
                "callerCandidates" to listOf("a", "b", 3),
                "calleeCandidates" to listOf("c")
            )
        )
        assertEquals("the SDP is kept exactly, line breaks and all", "v=0\r\no=- 1\r\n", doc.offer)
        assertEquals("v=0\r\no=- 2\r\n", doc.answer)
        assertEquals("a value that is not text is skipped", listOf("a", "b"), doc.callerCandidates)
        assertEquals(listOf("c"), doc.calleeCandidates)
        assertEquals("a document with none of it is empty, not broken", "", CallDoc.from(mapOf("status" to "ringing")).offer)
    }

    // ---- المتصل / The caller ----

    @Test
    fun theCallerStartsTheEngineWithTheRelayAndTheCallerRole() {
        val v = voice(true)
        v.start(relay)
        assertEquals(1, engine.startCount)
        assertEquals(true, engine.asCaller)
        assertEquals(relay, engine.turn)
        assertEquals("the audio mode is the call's mode", AudioManager.MODE_IN_COMMUNICATION, audio().mode)
        assertFalse("the earpiece to begin with", v.speakerOn)
    }

    @Test
    fun theCallerWritesItsOfferAndOnlyThenItsCandidates() {
        holdWrites = true
        val v = voice(true)
        v.start(relay)
        engine.listener!!.onLocalOffer("v=0")
        engine.listener!!.onLocalCandidate(SignalCandidate("0", 0, "candidate:1"))
        assertEquals("only the offer so far, the candidate waits for it", 1, writes.size)
        assertEquals(setOf("uids", "offer", "createdAt", "updatedAt"), writes[0].second.keys)
        assertEquals("the leg of the pair, not the whole call", "call-1/legs/me-1_u2", writes[0].first)

        holdWrites = false
        held!!.invoke(Result.success(Unit))
        assertEquals("the waiting candidate goes once the offer is written", 2, writes.size)
        assertEquals(setOf("uids", "candidates", "createdAt", "updatedAt"), writes[1].second.keys)
    }

    @Test
    fun candidatesThatPileUpWhileAWriteIsOpenGoInOneWrite() {
        val v = voice(true)
        v.start(relay)
        engine.listener!!.onLocalOffer("v=0")
        writes.clear()
        holdWrites = true
        engine.listener!!.onLocalCandidate(SignalCandidate("0", 0, "c1"))
        engine.listener!!.onLocalCandidate(SignalCandidate("0", 0, "c2"))
        engine.listener!!.onLocalCandidate(SignalCandidate("0", 0, "c3"))
        assertEquals("one write open, the rest wait", 1, writes.size)
        holdWrites = false
        held!!.invoke(Result.success(Unit))
        assertEquals("the waiting two go together", 2, writes.size)
    }

    @Test
    fun theCallerStopsAtTheCandidateCapUnderTheRulesLimit() {
        val v = voice(true)
        v.start(relay)
        engine.listener!!.onLocalOffer("v=0")
        writes.clear()
        for (i in 1..150) engine.listener!!.onLocalCandidate(SignalCandidate("0", 0, "c$i"))
        assertEquals("at most one side's cap, under the rules' 128 for the whole leg", SignalCandidate.MAX_LEG_SENT, writes.size)
        assertTrue(SignalCandidate.MAX_LEG_SENT * 2 <= 128)
        assertTrue("nothing failed for being over", events.isEmpty())
    }

    @Test
    fun anOfferTooBigForTheRulesFailsOutLoudWithoutWriting() {
        val v = voice(true)
        v.start(relay)
        engine.listener!!.onLocalOffer("x".repeat(SignalCandidate.MAX_SDP + 1))
        assertTrue("nothing was written", writes.isEmpty())
        assertEquals(listOf("failed:sdp_big"), events)
        assertEquals("the engine was closed", 1, engine.stopCount)
        assertEquals("the audio mode is back", AudioManager.MODE_NORMAL, audio().mode)
    }

    @Test
    fun anOfferThatDidNotArriveFailsTheCall() {
        failWhen = { it.containsKey("offer") }
        val v = voice(true)
        v.start(relay)
        engine.listener!!.onLocalOffer("v=0")
        assertEquals(listOf("failed:offer_failed"), events)
        assertEquals(1, engine.stopCount)
    }

    @Test
    fun aCandidateWriteThatKeepsFailingIsRetriedThenFailsTheCall() {
        val v = voice(true)
        v.start(relay)
        engine.listener!!.onLocalOffer("v=0")
        writes.clear()
        failWhen = { it.containsKey("candidates") }
        engine.listener!!.onLocalCandidate(SignalCandidate("0", 0, "c1"))
        assertEquals("the first try and two retries", 1 + CallVoice.MAX_RETRIES, writes.size)
        assertEquals(listOf("failed:candidates_failed"), events)
    }

    @Test
    fun theCallerGivesTheEngineTheAnswerOnceAndTheCandidatesInOrder() {
        val v = voice(true)
        v.start(relay)
        val c1 = SignalCandidate("0", 0, "c1").encode()
        val c2 = SignalCandidate("0", 0, "c2").encode()
        v.onLeg(LegDoc(uids = listOf("me-1", "u2"), offer = "v=0"))
        assertTrue("its own offer is not an answer", engine.remoteAnswers.isEmpty())

        v.onLeg(LegDoc(uids = listOf("me-1", "u2"), offer = "v=0", answer = "v=0 answer", candidates = listOf("u2|" + c1)))
        v.onLeg(LegDoc(uids = listOf("me-1", "u2"), offer = "v=0", answer = "v=0 answer", candidates = listOf("u2|" + c1, "u2|" + c2)))
        assertEquals("the answer goes in once", listOf("v=0 answer"), engine.remoteAnswers)
        assertEquals("each candidate goes in once, in order", listOf("c1", "c2"), engine.remoteCandidates.map { it.sdp })
    }

    // ---- المستقبل / The callee ----

    @Test
    fun theCalleeAnswersTheOfferAndWritesItsOwnCandidates() {
        val v = voice(false)
        v.start(relay)
        assertEquals(false, engine.asCaller)
        v.onLeg(LegDoc(uids = listOf("me-1", "u2"), offer = "v=0 offer"))
        v.onLeg(LegDoc(uids = listOf("me-1", "u2"), offer = "v=0 offer"))
        assertEquals("the offer goes in once", listOf("v=0 offer"), engine.remoteOffers)

        engine.listener!!.onLocalAnswer("v=0 answer")
        engine.listener!!.onLocalCandidate(SignalCandidate("0", 0, "c1"))
        assertEquals(setOf("uids", "answer", "createdAt", "updatedAt"), writes[0].second.keys)
        assertEquals(setOf("uids", "candidates", "createdAt", "updatedAt"), writes[1].second.keys)
    }

    @Test
    fun theCalleeTakesTheCallersCandidatesNotItsOwn() {
        val v = voice(false)
        v.start(relay)
        v.onLeg(
            LegDoc(
                uids = listOf("me-1", "u2"),
                candidates = listOf("u2|" + SignalCandidate("0", 0, "far").encode(), "me-1|" + SignalCandidate("0", 0, "mine").encode())
            )
        )
        assertEquals("only the other side's, never its own", listOf("far"), engine.remoteCandidates.map { it.sdp })
    }

    // ---- التحكم والتنضيف / Controls and cleanup ----

    @Test
    fun muteReachesTheEngineAndTheLinkStaysUp() {
        val v = voice(true)
        v.start(relay)
        v.setMuted(true)
        assertTrue(engine.mutedState)
        assertTrue(v.micMuted)
        v.setMuted(false)
        assertFalse(engine.mutedState)
        assertEquals("muting never closes the engine", 0, engine.stopCount)
    }

    @Test
    fun theSpeakerSwitchesAndComesBackWithTheCall() {
        val v = voice(true)
        v.start(relay)
        assertTrue(v.setSpeaker(true))
        assertTrue(audio().isSpeakerphoneOn)
        v.stop()
        assertFalse("the speaker is back to how it was", audio().isSpeakerphoneOn)
        assertEquals(AudioManager.MODE_NORMAL, audio().mode)
    }

    @Test
    fun stoppingTwiceClosesTheEngineOnceAndNothingRunsAfterIt() {
        val v = voice(true)
        v.start(relay)
        v.stop()
        v.stop()
        assertEquals(1, engine.stopCount)
        engine.listener!!.onLocalOffer("v=0")
        engine.listener!!.onLocalCandidate(SignalCandidate("0", 0, "c1"))
        engine.listener!!.onConnected()
        v.onLeg(LegDoc(uids = listOf("me-1", "u2"), answer = "v=0"))
        assertTrue("no write after the call is over", writes.isEmpty())
        assertTrue("nothing is said after the call is over", events.isEmpty())
        assertTrue("nothing reaches the engine after the call is over", engine.remoteAnswers.isEmpty())
    }

    @Test
    fun aTwoPersonCallWritesTheLegAndTheOldDocumentBoth() {
        // النسخة اللي على التليفون التاني لو لسه قديمة بتحتاج حقول المستند القديمة عشان تسمع.
        // A phone still on the old build needs the old document fields to hear anything.
        val v = legacyVoice(true)
        v.start(relay)
        engine.listener!!.onLocalOffer("v=0")
        assertEquals("the old document and the leg", 2, writes.size)
        assertEquals("call-1", writes[0].first)
        assertEquals(setOf("offer", "updatedAt"), writes[0].second.keys)
        assertEquals("call-1/legs/me-1_u2", writes[1].first)
    }

    @Test
    fun theOldDocumentIsReadWhileTheLegIsEmpty() {
        val v = legacyVoice(true)
        v.start(relay)
        v.onDoc(
            CallDoc(
                "accepted", "me-1", "u2", "", "", "",
                answer = "v=0 answer",
                calleeCandidates = listOf(SignalCandidate("0", 0, "c1").encode())
            )
        )
        assertEquals(listOf("v=0 answer"), engine.remoteAnswers)
        assertEquals(listOf("c1"), engine.remoteCandidates.map { it.sdp })
    }

    @Test
    fun theLegWinsOnceItDelivers() {
        val v = legacyVoice(true)
        v.start(relay)
        v.onLeg(LegDoc(uids = listOf("me-1", "u2"), answer = "v=0 leg"))
        v.onDoc(CallDoc("accepted", "me-1", "u2", "", "", "", answer = "v=0 old"))
        assertEquals("one answer, from the leg", listOf("v=0 leg"), engine.remoteAnswers)
    }

    @Test
    fun aCallOfThreeNeverWritesTheOldDocument() {
        val v = voice(true)
        v.start(relay)
        engine.listener!!.onLocalOffer("v=0")
        assertEquals("only the leg", 1, writes.size)
        assertEquals("call-1/legs/me-1_u2", writes[0].first)
    }

    @Test
    fun theEngineSaysConnectedWeakAndFailed() {
        val v = voice(true)
        v.start(relay)
        engine.listener!!.onConnected()
        engine.listener!!.onDisconnected()
        engine.listener!!.onFailed("ice_failed")
        assertEquals(listOf("connected", "weak", "failed:ice_failed"), events)
        assertEquals("a failure closes everything", 1, engine.stopCount)
        assertEquals(AudioManager.MODE_NORMAL, audio().mode)
    }

    @Test
    fun theAudioModeStaysUntilTheLastLegLeaves() {
        // وضع الصوت واحد للجهاز كله: أول leg بيدخله، وآخر leg هو اللي بيرجّعه.
        // One audio mode for the whole device: the first leg enters it and the last leg puts it back.
        val router = AudioRouter(ctx())
        router.begin()
        router.begin()
        router.release()
        assertEquals(
            "one leg left, so the call's audio mode stays",
            AudioManager.MODE_IN_COMMUNICATION,
            audio().mode
        )
        router.release()
        assertEquals("the last leg left, so the mode is back", AudioManager.MODE_NORMAL, audio().mode)
        router.release()
        assertEquals("an extra release changes nothing", AudioManager.MODE_NORMAL, audio().mode)
    }

    @Test
    fun startingTwiceStartsTheEngineOnce() {
        val v = voice(true)
        v.start(relay)
        v.start(relay)
        assertEquals(1, engine.startCount)
    }
}
