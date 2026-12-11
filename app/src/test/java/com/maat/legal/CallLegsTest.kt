package com.maat.legal

import android.content.Context
import com.maat.legal.calls.CallDoc
import com.maat.legal.calls.CallDocs
import com.maat.legal.calls.CallLog
import com.maat.legal.calls.CallRuntime
import com.maat.legal.calls.LegDoc
import com.maat.legal.calls.TurnConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/**
 * المكالمة بأكتر من واحد، من غير شاشة ومن غير WebRTC: كل واحد تاني له leg لوحده، واللي خرج leg بتاعه
 * بيتقفل، واللي ما نبضش ٩٠ ثانية بيتعامل كإنه خرج، والنبضة بتتكتب كل ٢٥ ثانية، واللي leg بتاعه وقع
 * بيرجع بمستنده هو من غير مكالمة جديدة.
 *
 * The call with more than two people, with no screen and no WebRTC: every other person has their own
 * leg, whoever left has theirs closed, whoever has not beaten for 90 seconds counts as gone, the
 * heartbeat is written every 25 seconds, and whoever's leg dropped comes back on the same document
 * with no new call.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CallLegsTest {

    private val relay = TurnConfig(listOf("turn:relay.example:3478"), "u", "p")
    private val engines = ArrayList<FakeVoiceEngine>()
    private val writes = ArrayList<Pair<String, Map<String, Any>>>()
    private val docs = ArrayList<(CallDoc?) -> Unit>()
    private val legs = ArrayList<(LegDoc?) -> Unit>()
    private val events = ArrayList<String>()

    private fun ctx(): Context = RuntimeEnvironment.getApplication()

    private fun now(): Long = System.currentTimeMillis()

    @Before
    fun setUp() {
        CallRuntime.reset()
        CallLog.forget(ctx())
        engines.clear()
        writes.clear()
        docs.clear()
        legs.clear()
        events.clear()
        CallDocs.writeOverride = { path, fields, done ->
            writes.add(path to fields)
            done(Result.success(Unit))
        }
        CallDocs.watchOverride = { _, onChange -> docs.add(onChange) }
        CallDocs.legWatchOverride = { _, _, onChange -> legs.add(onChange) }
        CallRuntime.voiceFactory = { FakeVoiceEngine().also { engines.add(it) } }
    }

    @After
    fun tearDown() {
        CallRuntime.reset()
        CallDocs.writeOverride = null
        CallDocs.watchOverride = null
        CallDocs.legWatchOverride = null
    }

    private fun listen(runtime: CallRuntime) {
        runtime.attach(object : CallRuntime.Listener {
            override fun onCallAccepted() {
                events.add("accepted")
            }

            override fun onVoiceConnected() {
                events.add("connected")
            }

            override fun onVoiceWeak() {
                events.add("weak")
            }

            override fun onVoiceFailed(code: String) {
                events.add("failed:" + code)
            }

            override fun onCallDeclined(by: String) {
                events.add("declined")
            }

            override fun onCallEnded() {
                events.add("ended")
            }

            override fun onMicSilenced(silenced: Boolean) {
            }

            override fun onPeerJoined(name: String) {
                events.add("joined:" + name)
            }

            override fun onPeerLeft(name: String, alone: Boolean) {
                events.add("left:" + name)
                if (alone) events.add("leftalone:" + name)
            }

            override fun onPeerFailed(name: String) {
                events.add("peerfailed:" + name)
            }

            override fun onCanRejoin(can: Boolean) {
                events.add("canrejoin:" + can)
            }
        })
    }

    /** مستند مكالمة بأعضائه وحالتهم وآخر نبضة لكل واحد. / A call document with its members, their states and heartbeats. */
    private fun doc(vararg members: Triple<String, String, Long>): CallDoc {
        val data = LinkedHashMap<String, Any?>()
        data["status"] = "accepted"
        data["callerUid"] = "me-1"
        data["calleeUid"] = "u2"
        data["participants"] = members.map { it.first }
        for (member in members) {
            data["m_" + member.first] = mapOf(
                "state" to member.second,
                "name" to "اسم " + member.first,
                "role" to "student",
                "lastSeen" to member.third
            )
        }
        return CallDoc.from(data)
    }

    private fun push(doc: CallDoc) {
        for (onChange in docs) onChange(doc)
    }

    private fun begin(peer: String = "u2"): CallRuntime {
        val runtime = CallRuntime.begin(ctx(), "call-1", true, "صديق", peer)
        runtime.uid = "me-1"
        listen(runtime)
        runtime.start(relay)
        return runtime
    }

    /**
     * المستقبل: معرّفه أكبر من الطرف التاني، فهو اللي بيستنى العرض ومابيعملوش.
     * The callee: its id is larger than the other side's, so it waits for the offer and does not make one.
     */
    private fun beginCallee(): CallRuntime {
        val runtime = CallRuntime.begin(ctx(), "call-1", false, "صديق", "u2")
        runtime.uid = "z-9"
        listen(runtime)
        runtime.start(relay)
        return runtime
    }

    /** leg بيتحدّث بالعرض (أو بالرد) زي ما الطرف التاني كتبه. / The leg updates with the offer (or answer) the other side wrote. */
    private fun pushLeg(offer: String = "", answer: String = "") {
        val data = LinkedHashMap<String, Any?>()
        data["uids"] = listOf("u2", "z-9")
        if (offer.isNotEmpty()) data["offer"] = offer
        if (answer.isNotEmpty()) data["answer"] = answer
        val leg = LegDoc.from(data)
        for (onChange in legs.toList()) onChange(leg)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }

    @Test
    fun anEngineThatCannotStartIsADroppedLegAndNotACrash() {
        CallRuntime.voiceFactory = { FakeVoiceEngine().also { it.throwOnStart = true; engines.add(it) } }
        val runtime = begin()
        // المحرك اللي مابيبدأش: مفيش رمية بتطلع من المكالمة، واللي وقع بيتقال وطريق الرجوع بيتعرض.
        // An engine that cannot start: nothing is thrown out of the call, and the drop is said with
        // the way back offered.
        assertTrue("the drop is said", events.any { it.startsWith("peerfailed") })
        assertTrue("and the way back is offered", events.contains("canrejoin:true"))
        assertTrue("the call is still the live one", CallRuntime.current === runtime)
    }

    @Test
    fun aRejoinKeepsTheMutedMicrophoneTheUserLeftOn() {
        val runtime = begin()
        runtime.setMuted(true)
        engines[0].listener!!.onFailed("ice_failed")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        runtime.rejoin()

        assertEquals("the rejoin opened a new leg", 2, engines.size)
        // المايك كان مكتوم قبل ما الساق تقع: الساق الجديدة بتبدأ مكتومة، والواجهة والمايك متفقين.
        // The microphone was muted before the leg dropped: the new leg starts muted, so the screen and
        // the microphone agree.
        assertTrue("the new leg starts muted", engines.last().mutedState)
    }

    @Test
    fun theFirstLegOpensOnTheOtherSideBeforeAnyDocument() {
        begin()
        assertEquals("one leg, to the other side", 1, engines.size)
        assertEquals("the smaller id makes the offer", true, engines[0].asCaller)
        assertEquals("with the relay", relay, engines[0].turn)
    }

    @Test
    fun aThirdPersonGetsALegAndTheirExitClosesIt() {
        begin()
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now()), Triple("u3", "joined", now())))
        assertEquals("two legs: one per other person", 2, engines.size)
        assertTrue("the newcomer is named once", events.contains("joined:اسم u3"))

        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now()), Triple("u3", "left", now())))
        assertEquals("the one who left has their leg closed", 1, engines[1].stopCount)
        assertEquals("and the other leg is untouched", 0, engines[0].stopCount)
    }

    @Test
    fun aMemberLeavingIsAnnouncedByName() {
        begin()
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now()), Triple("u3", "joined", now())))
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now()), Triple("u3", "left", now())))
        assertTrue("their name is said", events.contains("left:اسم u3"))
        assertFalse("somebody is still here, so it is not the last one", events.contains("leftalone:اسم u3"))
        assertTrue("and the call is not ended", writes.none { it.second["status"] == "ended" })
    }

    @Test
    fun anEndThatFailsWhenTheLastOneIsLeftIsKeptForTheNextStart() {
        val store = HashMap<String, CallLog.Entry>()
        store["last"] = CallLog.Entry("call-1", true, "صديق", now())
        CallLog.storeOverride = store
        try {
            begin()
            push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now())))
            // القفل بيفشل: الكتابة اللي بيعملها «آخر واحد» مابتوصلش للسيرفر.
            // The end fails: the write the last one makes never reaches the server.
            CallDocs.writeOverride = { path, fields, done ->
                writes.add(path to fields)
                done(Result.failure(com.maat.legal.calls.CallFailure("end_failed", "")))
            }
            push(doc(Triple("me-1", "joined", now()), Triple("u2", "left", now())))
            org.robolectric.shadows.ShadowLooper.idleMainLooper(30, TimeUnit.SECONDS)

            val ends = writes.count { it.second["status"] == "ended" }
            assertTrue("the end is tried again instead of written once and dropped", ends > 1)
            assertTrue(
                "and the call stays remembered as an end that did not land",
                CallLog.last(ctx())?.pendingEnd == true
            )
        } finally {
            CallDocs.writeOverride = null
            CallLog.storeOverride = null
        }
    }

    @Test
    fun theLastOneLeavingEndsTheCallForWhoeverIsLeft() {
        begin()
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now())))
        writes.clear()
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "left", now())))
        assertTrue("it is said that nobody is left", events.contains("leftalone:اسم u2"))
        val ended = writes.firstOrNull { it.second["status"] == "ended" }
        assertTrue("and the call is ended in the document", ended != null)
        assertEquals("by the one who is left", "me-1", ended?.second?.get("endedBy"))
    }

    @Test
    fun aMemberSilentForNinetySecondsIsTreatedAsGone() {
        begin()
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now() - 100_000L)))
        org.robolectric.shadows.ShadowLooper.idleMainLooper(26, TimeUnit.SECONDS)
        assertTrue("their name is said", events.contains("left:اسم u2"))
        assertEquals("and their leg is closed", 1, engines[0].stopCount)
    }

    @Test
    fun theHeartbeatIsWrittenEveryTwentyFiveSeconds() {
        begin()
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now())))
        writes.clear()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(26, TimeUnit.SECONDS)
        // النبضة بتتكتب على مسار الحقل نفسه: الكتابة بخريطة بتستبدل حقل العضو والاسم والدور بيتمسحوا.
        // The heartbeat goes to the field's own path: a map write replaces the member field and wipes
        // the name and the role.
        val beat = writes.firstOrNull { it.second.containsKey("m_me-1.state") }
        assertTrue("the member field went out", beat != null)
        assertEquals("on this call", "call-1", beat?.first)
        assertEquals("saying it is still inside", "joined", beat?.second?.get("m_me-1.state"))
    }

    @Test
    fun aSideWithNoWorkingLegStopsBeatingSoTheOtherSideGivesUpOnIt() {
        val runtime = begin()
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now())))
        writes.clear()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(26, TimeUnit.SECONDS)
        assertTrue("a working call beats", writes.any { it.second.containsKey("m_me-1.state") })

        engines[0].listener!!.onFailed("ice_failed")
        writes.clear()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(26, TimeUnit.SECONDS)
        // ساقي الوحيدة وقعت: مفيش نبضة، فالطرف التاني بيعدّي ٩٠ ثانية ويسيبني بدل ما يفضل معلّق.
        // My only leg is down: there is no beat, so the other side counts ninety seconds and lets go
        // instead of sitting there hanging.
        assertFalse(
            "a side with no working leg does not beat",
            writes.any { it.second.containsKey("m_me-1.state") }
        )

        runtime.rejoin()
        writes.clear()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(26, TimeUnit.SECONDS)
        assertTrue(
            "the beat comes back after a rejoin",
            writes.any { it.second.containsKey("m_me-1.state") }
        )
    }

    @Test
    fun theWayBackReopensTheLegThatDropped() {
        val runtime = begin()
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now())))

        engines[0].listener!!.onFailed("ice_failed")

        assertEquals("the dropped leg is closed", 1, engines[0].stopCount)
        assertTrue("the way back is offered", runtime.canRejoin)
        assertTrue(events.contains("canrejoin:true"))
        assertTrue(events.contains("peerfailed:اسم u2"))

        runtime.rejoin()
        assertEquals("a fresh leg to the same person", 2, engines.size)
        assertFalse("nothing left to rejoin", runtime.canRejoin)
        assertEquals("on the same call", "call-1", runtime.callId)
    }

    @Test
    fun aLegThatDropsWithNoScreenEndsTheCall() {
        // من غير شاشة خالص: زي ما الشاشة اتخبّت والمكالمة شغالة.
        // With no screen at all: the screen was hidden and the call is running.
        val runtime = CallRuntime.begin(ctx(), "call-1", true, "صديق", "u2")
        runtime.uid = "me-1"
        runtime.start(relay)
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now())))
        engines[0].listener!!.onFailed("ice_failed")
        val ended = writes.any { it.second["status"] == "ended" }
        assertTrue("the call is ended in the document, as before", ended)
    }

    @Test
    fun anOfferThatArrivesLaterThanTwelveSecondsIsStillAnswered() {
        // اللي حصل في مكالمة ٠٣:٤٣: المستقبل قبل، والعرض وصل بعد أكتر من ١٢ ثانية، ومؤقت الصوت كان
        // بيقفل المكالمة قبل ما يوصل، فالleg فضلت من غير رد ولا مرشحين.
        // What happened in the 03:43 call: the callee accepted, the offer arrived more than 12 seconds
        // later, and the audio timer ended the call before it arrived, so the leg was left with no
        // answer and no candidates.
        val runtime = beginCallee()
        runtime.markAccepted()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(13, TimeUnit.SECONDS)
        assertFalse("accepting alone does not end the call", events.any { it.startsWith("failed:") })
        assertEquals("and the engine is not closed", 0, engines[0].stopCount)

        pushLeg(offer = "offer-sdp")
        assertEquals("the late offer still reaches the engine", listOf("offer-sdp"), engines[0].remoteOffers)

        engines[0].listener!!.onLocalAnswer("answer-sdp")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val answered = writes.firstOrNull { it.first == "call-1/legs/u2_z-9" && it.second.containsKey("answer") }
        assertTrue("the answer goes into the leg", answered != null)
        assertEquals("and it is the answer the engine made", "answer-sdp", answered?.second?.get("answer"))
        assertFalse("the call is still live", events.any { it.startsWith("failed:") })
        assertFalse("and nobody was told the call ended", events.contains("ended"))
    }

    @Test
    fun theAudioTimerCountsFromTheNegotiationAndEndsAtThirtySeconds() {
        // المؤقت بيبدأ من التفاوض: خمسة وعشرين ثانية تفاوض مش كفاية عشان يتقال إن الصوت مات،
        // وتلاتين هي السقف اللي بعده في حاجة غلط فعلًا.
        // The timer counts from the negotiation: twenty-five seconds of negotiating is not enough to
        // call the audio dead, and thirty is the ceiling after which something is really wrong.
        val runtime = beginCallee()
        runtime.markAccepted()
        pushLeg(offer = "offer-sdp")
        assertEquals("the offer reached the engine", listOf("offer-sdp"), engines[0].remoteOffers)

        org.robolectric.shadows.ShadowLooper.idleMainLooper(25, TimeUnit.SECONDS)
        assertFalse("25 seconds of negotiating is not a failure", events.any { it.startsWith("failed:") })

        org.robolectric.shadows.ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS)
        assertTrue("at 30 seconds the audio is declared dead", events.contains("failed:audio_timeout"))
    }

    @Test
    fun aDeadAudioWritesOneReportWithTheCallAndTheReason() {
        // من غير التقرير ده كنا بنقرا الداتابيز بايدينا عشان نعرف سبب فشل أي مكالمة.
        // Without this report we had to read the database by hand to learn why a call failed.
        val reports = ArrayList<String>()
        CallRuntime.failureSink = { reports.add(it) }
        val runtime = beginCallee()
        runtime.markAccepted()
        pushLeg(offer = "offer-sdp")
        org.robolectric.shadows.ShadowLooper.idleMainLooper(31, TimeUnit.SECONDS)

        assertEquals("one report for one dead call", 1, reports.size)
        val line = reports[0]
        assertTrue("the call id is in it", line.contains("call=call-1"))
        assertTrue("the reason code is in it", line.contains("code=audio_timeout"))
        assertTrue("the role is in it", line.contains("role=callee"))
        assertTrue("and how long it waited", line.contains(" ms="))
        assertFalse("nothing from the call itself", line.contains("offer-sdp"))
    }

    @Test
    fun aLegThatFailsWritesItsReasonToTheReport() {
        val reports = ArrayList<String>()
        CallRuntime.failureSink = { reports.add(it) }
        begin()
        push(doc(Triple("me-1", "joined", now()), Triple("u2", "joined", now())))
        engines[0].listener!!.onFailed("no_relay")
        assertTrue(
            "the reason and the role are written",
            reports.any { it.contains("code=no_relay") && it.contains("role=caller") }
        )
    }
}
