package com.maat.legal

import android.content.Context
import com.maat.legal.calls.CallDoc
import com.maat.legal.calls.CallDocs
import com.maat.legal.calls.CallLog
import com.maat.legal.calls.CallRuntime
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
        events.clear()
        CallDocs.writeOverride = { path, fields, done ->
            writes.add(path to fields)
            done(Result.success(Unit))
        }
        CallDocs.watchOverride = { _, onChange -> docs.add(onChange) }
        CallDocs.legWatchOverride = { _, _, _ -> }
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
        val beat = writes.firstOrNull { it.second.containsKey("m_me-1") }
        assertTrue("the member field went out", beat != null)
        assertEquals("on this call", "call-1", beat?.first)
        assertEquals("saying it is still inside", "joined", (beat?.second?.get("m_me-1") as Map<*, *>)["state"])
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
}
