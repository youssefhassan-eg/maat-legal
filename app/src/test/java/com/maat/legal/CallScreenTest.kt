package com.maat.legal

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import com.maat.legal.calls.CallDoc
import com.maat.legal.calls.LegDoc
import com.maat.legal.calls.CallDocs
import com.maat.legal.calls.CallLog
import com.maat.legal.calls.CallRuntime
import com.maat.legal.calls.CallSounds
import com.maat.legal.calls.IncomingRing
import com.maat.legal.calls.CallFailure
import com.maat.legal.calls.CallNotifications
import com.maat.legal.calls.CallState
import com.maat.legal.calls.SignalCandidate
import com.maat.legal.calls.TurnConfig
import com.maat.legal.ui.CallActivity
import com.maat.legal.ui.CallAddActivity
import com.maat.legal.util.MicPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * شاشة المكالمة الجاية زي ما حد بيسمعها: مين بيتصل وإيه دوره، والحالة، وزرارين كل واحد ليه وصف
 * بيقول هو بيعمل إيه، والحالة بتتعلن لوحدها لما تتغير، والصوت بيتوصّل بعد الرد وبيتقال لما يوصل
 * أو يفشل أو المايك يتمنع، وكتم المايك والسماعة ليهم أسماء واضحة.
 *
 * The incoming call screen as somebody hears it: who is calling and their role, the state, two
 * buttons each carrying a description of what it does, the state announced when it changes, and the
 * audio connecting after the answer, said when it is up, failed or the microphone is refused, with
 * clear names on the mute and speaker controls.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class CallScreenTest {

    @get:Rule val compose = createEmptyComposeRule()

    /** محرك الصوت البديل اللي كل شاشة بتاخده بدل WebRTC. / The stand-in engine every screen takes instead of WebRTC. */
    private lateinit var engine: FakeVoiceEngine

    /** النغمات اللي اتنادت، والرنة اشتغلت ولا وقفت: بيتسجلوا بدل ما يتشغلوا. */
    /** The tones that were called, and whether the ring started or stopped: recorded instead of played. */
    private val tones = ArrayList<Int>()
    private val rings = ArrayList<Boolean>()

    @Before
    fun voiceSetUp() {
        // مكالمة سايبة من تست قبله بتتقفل من غير ما تكتب حاجة، والمحرك البديل بيتحط من جديد.
        // A call left over from an earlier test is closed without writing anything, and the stand-in
        // engine is set again.
        CallRuntime.reset()
        CallLog.forget(context())
        CallDocs.readOverride = null
        written.clear()
        // كل كتابة بتتسجل وبتنجح، والتست اللي عايز حقول معيّنة بيحط بديله هو.
        // Every write is recorded and succeeds; a test that wants exact fields puts its own stand-in.
        CallDocs.writeOverride = { _, fields, done -> written.add(fields); done(Result.success(Unit)) }
        engine = FakeVoiceEngine()
        CallRuntime.voiceFactory = { engine }
        // مفيش صوت حقيقي في تست: النغمة والرنة بيتسجلوا، والرنة بتتصفّر قبل كل تست.
        // No real sound in a test: the tone and the ring are recorded, and the ring is reset per test.
        IncomingRing.hook = { rings.add(it) }
        IncomingRing.stop()
        rings.clear()
        tones.clear()
        CallSounds.hook = { tones.add(it) }
        // إعلان الـdecor view الحقيقي بيسيب Compose مش قادر يهدى في Robolectric، فبيتسجّل هنا بدل
        // ما يتبعت. الكلام المعروض بيتقرأ من الشجرة زي ما هو.
        // The real decor-view announcement leaves Compose unable to go idle under Robolectric, so it
        // is recorded here instead of sent. The text on screen is read from the tree as usual.
        CallActivity.announceHook = { }
        org.robolectric.Shadows.shadowOf(context()).grantPermissions(Manifest.permission.RECORD_AUDIO)
    }

    @After
    fun closeScreens() {
        for (controller in screens) {
            try {
                controller.pause().stop().destroy()
            } catch (e: Throwable) {
            }
        }
        screens.clear()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }

    @After
    fun voiceTearDown() {
        // المفتاح بيفضل مسيَّب للتستات كلها: شاشة سايبة من تست قبله وبتعلن على decor view الحقيقي
        // بتسيب Compose في حلقة مابتهدىش، والتست اللي بعدها بيقع من غير ما يكون فيه حاجة غلط.
        // The hook stays set for the whole class: a screen left over from an earlier test that
        // announces on the real decor view leaves Compose looping, and the next test fails for
        // nothing it did.
        CallSounds.hook = null
        IncomingRing.hook = null
        IncomingRing.stop()
        CallRuntime.reset()
        CallLog.forget(context())
        CallDocs.readOverride = null
        MicPermission.permanentlyDeniedOverride = null
    }

    private fun context() = org.robolectric.RuntimeEnvironment.getApplication()

    /** مكالمة جاية كاملة، أو Intent فاضي لو مش عايزين مكالمة. / A full incoming call, or an empty intent. */
    private fun callIntent(withCall: Boolean = true): Intent =
        Intent(context(), CallActivity::class.java).apply {
            if (withCall) {
                putExtra(CallNotifications.EXTRA_CALL_ID, "call-1")
                putExtra(CallNotifications.EXTRA_FROM_UID, "uid-9")
                putExtra(CallNotifications.EXTRA_CALLER_NAME, "أ. أحمد")
                putExtra(CallNotifications.EXTRA_CALLER_ROLE, "teacher")
            }
        }

    /** مكالمة صادرة: الشاشة دي للمتصل. / An outgoing call: this screen is the caller's side. */
    private fun callerIntent(): Intent =
        Intent(context(), CallActivity::class.java).apply {
            putExtra(CallActivity.EXTRA_AS_CALLER, true)
            putExtra(CallNotifications.EXTRA_CALL_ID, "call-1")
            putExtra(CallActivity.EXTRA_CALLEE_NAME, "يوسف")
            putExtra(CallActivity.EXTRA_CALLEE_UID, "uid-9")
        }

    /**
     * كل شاشة بتتفتح في تست بيتسجّل كنترولرها، والـ@After بيمرّرها على pause/stop/destroy عشان
     * مؤقّت المدة والملاحظة مايفضلوش شغالين بعد التست ويسيبوا اللي بعده من غير سكون.
     *
     * Every screen opened in a test has its controller recorded, and @After takes each one through
     * pause/stop/destroy so the length counter and the note do not keep running after the test and
     * leave the next one unable to go idle.
     */
    private val screens = ArrayList<org.robolectric.android.controller.ActivityController<CallActivity>>()

    private fun screen(intent: Intent): CallActivity {
        val controller = Robolectric.buildActivity(CallActivity::class.java, intent)
        screens.add(controller)
        val a = controller.setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        return a
    }

    private fun open(withCall: Boolean = true): CallActivity = screen(callIntent(withCall))

    /** بينتظر لحد ما الشرط يتحقق، وبيرجع بعد ١٠ ثواني. / Waits for the condition, giving up after ten seconds. */
    private fun await(what: String, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!cond() && System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        compose.waitForIdle()
        assertTrue(what, cond())
    }

    /** الكلام اللي القارئ الصوتي بيقوله على عنصر واحد. / What the reader says for one element. */
    private fun said(tag: String): String =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()

    /** النص اللي على عنصر واحد. / The text on one element. */
    private fun textOf(tag: String): String =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theScreenSaysWhoIsCallingAndThatItIsRinging() {
        val a = open()
        compose.waitForIdle()

        val caller = textOf("call_caller")
        assertTrue("the caller's name is on the screen: $caller", caller.contains("أ. أحمد"))
        assertTrue("the role is said too: $caller", caller.contains(a.getString(R.string.call_role_teacher)))
        assertEquals(a.getString(R.string.call_incoming_title), textOf("call_title"))
        assertEquals(a.getString(R.string.call_status_ringing), textOf("call_status"))
        assertTrue("answer is offered", exists("call_accept"))
        assertTrue("decline is offered", exists("call_decline"))
        assertTrue("nothing to close yet", !exists("call_close"))
    }

    @Test
    fun everyButtonSaysWhatItDoes() {
        val a = open()
        compose.waitForIdle()

        assertEquals(
            a.getString(R.string.call_accept) + ". " + a.getString(R.string.call_accept_hint),
            said("call_accept")
        )
        assertEquals(
            a.getString(R.string.call_decline) + ". " + a.getString(R.string.call_decline_hint),
            said("call_decline")
        )
    }

    @Test
    fun aCallWithNoNameStillSaysSomebodyIsCalling() {
        val a = screen(
            Intent(context(), CallActivity::class.java).apply {
                putExtra(CallNotifications.EXTRA_CALL_ID, "call-2")
                putExtra(CallNotifications.EXTRA_FROM_UID, "uid-9")
            }
        )
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        compose.waitForIdle()

        val caller = textOf("call_caller")
        assertTrue("a name is never invented, «someone» is said: $caller", caller.contains(a.getString(R.string.call_someone)))
        assertEquals(a.getString(R.string.call_role_student), caller.substringAfter(" · "))
    }

    @Test
    fun answeringSaysTheCallStartedAndThatTheAudioIsConnecting() {
        val a = open()
        a.answerOverride = { Result.success(Unit) }
        a.actions.onAccept()
        await("the call was accepted") { a.uiState.state == CallState.ACCEPTED }

        assertEquals(a.getString(R.string.call_status_accepted, "أ. أحمد"), textOf("call_status"))
        assertEquals(a.getString(R.string.call_audio_connecting), textOf("call_note"))
        assertTrue("nothing left to answer", !exists("call_accept"))
        assertTrue("nothing left to decline", !exists("call_decline"))
        assertTrue("the screen can be closed", exists("call_close"))
        // زرار واحد بعد ما المكالمة بدأت، واسمه بيقول إنه بيقفل المكالمة مش الشاشة بس.
        // One control once the call started, named for ending the call, not just closing the screen.
        assertEquals(
            a.getString(R.string.call_end) + ". " + a.getString(R.string.call_end_hint),
            said("call_close")
        )
    }

    @Test
    fun closingAfterTheAnswerEndsTheCallForBothSides() {
        var seenId: String? = null
        var seenFields: Map<String, Any>? = null
        CallDocs.writeOverride = { callId, fields, done ->
            seenId = callId
            seenFields = fields
            done(Result.success(Unit))
        }
        try {
            val a = open()
            a.uidOverride = "me-1"
            a.answerOverride = { Result.success(Unit) }
            a.actions.onAccept()
            await("the call was accepted") { a.uiState.state == CallState.ACCEPTED }

            a.actions.onClose()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            assertEquals("the end goes to this very call", "call-1", seenId)
            assertEquals("ended, so the other screen closes too", "ended", seenFields?.get("status"))
            assertEquals("under the account that ended it", "me-1", seenFields?.get("endedBy"))
            assertEquals(
                "the fields the rules allow and nothing else: the end, and the member saying it left",
                setOf("status", "endedBy", "endedAt", "m_me-1.state", "m_me-1.lastSeen"),
                seenFields?.keys
            )
            assertTrue("the screen is gone once the call ended", a.isFinishing)
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun anEndThatDidNotArriveKeepsTheScreenOpenAndSaysSo() {
        CallDocs.writeOverride = { _, _, done -> done(Result.failure(CallFailure("end_failed", ""))) }
        try {
            val a = open()
            a.uidOverride = "me-1"
            a.answerOverride = { Result.success(Unit) }
            a.actions.onAccept()
            await("the call was accepted") { a.uiState.state == CallState.ACCEPTED }

            a.actions.onClose()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            assertEquals(a.getString(R.string.call_end_failed), textOf("call_note"))
            assertTrue("the screen stays open so it can be tried again", !a.isFinishing)
            assertTrue("the end button is still there", exists("call_close"))
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun aRefusalIsSaidInTheServiceOwnWords() {
        val a = open()
        val line = "المكالمة دي مش بترن دلوقتي."
        a.answerOverride = { Result.failure(CallFailure("call_not_ringing", line)) }
        a.actions.onAccept()
        await("the refusal arrived") { a.uiState.state == CallState.FAILED }

        assertEquals("the service's own Arabic line, not a generic one", line, textOf("call_status"))
        assertTrue(exists("call_close"))
    }

    @Test
    fun decliningSaysTheCallWasDeclined() {
        val a = open()
        a.actions.onDecline()
        compose.waitForIdle()

        assertEquals(a.getString(R.string.call_status_declined), textOf("call_status"))
        assertTrue(!exists("call_accept"))
        assertTrue("the screen can be closed", exists("call_close"))
    }

    @Test
    fun theStateIsAnnouncedOnItsOwnWhenItChanges() {
        open()
        compose.waitForIdle()
        val mode = compose.onAllNodesWithTag("call_status", useUnmergedTree = true)
            .fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.LiveRegion)
        assertEquals("the state speaks without being touched", LiveRegionMode.Assertive, mode)
    }

    @Test
    fun aScreenOpenedWithoutACallSaysItFailed() {
        val a = open(withCall = false)
        compose.waitForIdle()

        assertEquals(a.getString(R.string.call_status_failed), textOf("call_status"))
        assertTrue("no answer button on a broken call", !exists("call_accept"))
        assertTrue("no decline button on a broken call", !exists("call_decline"))
        assertTrue("only a close control is left", exists("call_close"))
    }

    @Test
    fun decliningWritesItIntoTheCallSoTheCallerStopsRinging() {
        var seenId: String? = null
        var seenFields: Map<String, Any>? = null
        CallDocs.writeOverride = { callId, fields, done ->
            seenId = callId
            seenFields = fields
            done(Result.success(Unit))
        }
        try {
            val a = open()
            a.uidOverride = "me-1"
            a.actions.onDecline()
            compose.waitForIdle()

            assertEquals("the decline goes to this very call", "call-1", seenId)
            assertEquals("declined", seenFields?.get("status"))
            assertEquals("under the account that declined", "me-1", seenFields?.get("endedBy"))
            assertEquals(
                "the fields the rules allow and nothing else: the decline, and the member saying it left",
                setOf("status", "endedBy", "endedAt", "m_me-1.state", "m_me-1.lastSeen"),
                seenFields?.keys
            )
            assertEquals(a.getString(R.string.call_status_declined), textOf("call_status"))
            assertTrue("the note says nothing went wrong", textOf("call_note").isEmpty())
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun aDeclineThatDidNotArriveIsSaidOutLoudOnlyAfterTheLastTry() {
        val tries = ArrayList<Map<String, Any>>()
        CallDocs.writeOverride = { _, fields, done ->
            tries.add(fields)
            done(Result.failure(com.maat.legal.calls.CallFailure("decline_failed", "")))
        }
        try {
            val a = open()
            a.uidOverride = "me-1"
            a.actions.onDecline()
            compose.waitForIdle()

            // أول محاولة فشلت: مفيش كلام لسه، لأن المحاولة اللي بعدها ممكن تنجح.
            // The first try failed: nothing is said yet, because the next try may land.
            assertEquals("nothing is said while the retries are still coming", "", textOf("call_note"))

            // الإعادات بفواصل متزايدة: ٤ و٨ و١٢ ثانية، فالمحاولة الرابعة بتحصل عند ٢٤ ثانية. بنعدّ
            // كتابات الرفض بس، عشان نبضة المكالمة بتقع في نفس النافذة.
            // The retries are spaced out: 4, 8 and 12 seconds, so the fourth try happens at 24 seconds.
            // Only the decline writes are counted, since the call's heartbeat lands in the same window.
            org.robolectric.shadows.ShadowLooper.idleMainLooper(25, java.util.concurrent.TimeUnit.SECONDS)
            compose.waitForIdle()

            // محاولة واحدة + تلات إعادات: الرفض الضايع بيسيب المتصل يرن لحد آخر وقت الرنين.
            // One try plus three retries: a lost decline leaves the caller ringing until the ring time ends.
            assertEquals(
                "a lost decline is retried, not written once",
                4,
                tries.count { it["status"] == "declined" }
            )
            assertEquals(a.getString(R.string.call_decline_failed), textOf("call_note"))
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun aDeclineThatLandsOnTheRetryIsNotSaidAsAFailure() {
        var calls = 0
        val landed = ArrayList<Map<String, Any>>()
        CallDocs.writeOverride = { _, fields, done ->
            calls++
            if (calls == 1) {
                done(Result.failure(com.maat.legal.calls.CallFailure("decline_failed", "")))
            } else {
                landed.add(fields)
                done(Result.success(Unit))
            }
        }
        try {
            val a = open()
            a.uidOverride = "me-1"
            a.actions.onDecline()
            compose.waitForIdle()
            org.robolectric.shadows.ShadowLooper.idleMainLooper(5, java.util.concurrent.TimeUnit.SECONDS)
            compose.waitForIdle()

            assertEquals("the write is tried again", 2, calls)
            assertEquals("the decline landed on the retry", "declined", landed.firstOrNull()?.get("status"))
            assertEquals("and no failure is said", "", textOf("call_note"))
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun theCallerIsToldWhoDeclinedAndCanClose() {
        var feed: ((CallDoc?) -> Unit)? = null
        CallDocs.watchOverride = { _, onChange -> feed = onChange }
        try {
            val a = screen(callerIntent())
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            a.uidOverride = "caller-me"
            compose.waitForIdle()

            // المتصل مابيردش على مكالمته: مفيش زرار رد، والقفل موجود من الأول.
            // The caller does not answer its own call: no answer button, and close is there already.
            assertTrue("no answer button for the caller", !exists("call_accept"))
            assertTrue("no decline button for the caller", !exists("call_decline"))
            assertTrue("the caller can close", exists("call_close"))
            assertTrue(
                "the screen says who is being rung: " + textOf("call_caller"),
                textOf("call_caller").contains("يوسف")
            )

            // الطرف التاني رفض: المتصل بيسمع مين رفض، والشاشة بتفضل مفتوحة بقفل.
            // The other side declined: the caller hears who, and the screen stays with a close button.
            feed?.invoke(CallDoc(CallDoc.DECLINED, "caller-me", "callee-1", "أ. أحمد", "يوسف", "callee-1"))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            assertEquals(a.getString(R.string.call_declined_by, "يوسف"), textOf("call_status"))
            assertTrue("the caller can close after the decline", exists("call_close"))
            assertTrue(!exists("call_accept"))
        } finally {
            CallDocs.watchOverride = null
        }
    }

    @Test
    fun theCalleeScreenClosesWhenTheCallerEndsIt() {
        var feed: ((CallDoc?) -> Unit)? = null
        CallDocs.watchOverride = { _, onChange -> feed = onChange }
        try {
            val a = open()
            a.uidOverride = "me-1"
            compose.waitForIdle()

            feed?.invoke(CallDoc(CallDoc.ENDED, "uid-9", "me-1", "أ. أحمد", "أنا", "uid-9"))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            assertEquals(a.getString(R.string.call_status_ended), textOf("call_status"))
            assertTrue("the callee can close", exists("call_close"))
            assertTrue(!exists("call_accept"))
        } finally {
            CallDocs.watchOverride = null
        }
    }

    @Test
    fun theCallerClosingStopsTheRingingOnTheOtherPhone() {
        var seenFields: Map<String, Any>? = null
        CallDocs.writeOverride = { _, fields, done ->
            seenFields = fields
            done(Result.success(Unit))
        }
        try {
            val a = screen(callerIntent())
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            a.uidOverride = "caller-me"
            compose.waitForIdle()

            a.actions.onClose()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            assertEquals("the call is ended, not just the screen", "ended", seenFields?.get("status"))
            assertEquals("under the account that closed it", "caller-me", seenFields?.get("endedBy"))
            assertEquals(
                "the fields the rules allow and nothing else: the end, and the member saying it left",
                setOf("status", "endedBy", "endedAt", "m_caller-me.state", "m_caller-me.lastSeen"),
                seenFields?.keys
            )
            assertTrue("the screen is gone", a.isFinishing)
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun aCallerWhoseEndDidNotArriveWhileRingingIsToldAndStaysOnTheCall() {
        CallDocs.writeOverride = { _, _, done -> done(Result.failure(CallFailure("end_failed", ""))) }
        try {
            val a = screen(callerIntent())
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            a.uidOverride = "caller-me"
            a.actions.onClose()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            // القفل مابوصلش والطرف التاني لسه بيرن: الشاشة مابتتقفلش، والكلام بيقولها، والمكالمة
            // بتتحفظ معلّمة إن قفلها ناقص.
            // The end did not arrive and the other side is still ringing: the screen does not close,
            // the words say so, and the call stays remembered as an end that did not land.
            assertTrue("the screen does not close on an end that did not arrive", !a.isFinishing)
            assertEquals(a.getString(R.string.call_end_failed), a.uiState.note)
            assertTrue(
                "and the call is kept for the next start",
                CallLog.last(context())?.pendingEnd == true
            )
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun theCalleeIsNotToldAboutItsOwnDeclineAgain() {
        var feed: ((CallDoc?) -> Unit)? = null
        CallDocs.watchOverride = { _, onChange -> feed = onChange }
        CallDocs.writeOverride = { _, _, done -> done(Result.success(Unit)) }
        try {
            val a = open()
            a.uidOverride = "me-1"
            a.actions.onDecline()
            compose.waitForIdle()
            val afterOwnDecline = textOf("call_status")

            // نفس الرفض رجع من المستند: الشاشة مابتتغيّرش ولا بتقول حاجة تانية.
            // The same decline comes back from the document: the screen does not change its words.
            feed?.invoke(CallDoc(CallDoc.DECLINED, "uid-9", "me-1", "أ. أحمد", "أنا", "me-1"))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            assertEquals(afterOwnDecline, textOf("call_status"))
        } finally {
            CallDocs.writeOverride = null
            CallDocs.watchOverride = null
        }
    }

    // ---- الصوت / Voice ----

    /**
     * كل كتابة في مستند المكالمة بتحصل في التست، عشان اللي بيتأكد إن مفيش كتابة يحصل فعلًا يشوفها.
     * Every write to the call document during a test, so a check that nothing was written can see it.
     */
    private val written = ArrayList<Map<String, Any>>()

    /** مستقبل رد والمحرك البديل بدأ: شاشة جاهزة للتجارب. / A callee that answered, the stand-in engine started. */
    private fun answered(): CallActivity {
        val a = open()
        a.uidOverride = "me-1"
        a.answerOverride = { Result.success(Unit) }
        a.actions.onAccept()
        await("the call was accepted") { a.uiState.state == CallState.ACCEPTED }
        return a
    }

    /** مستند مكالمة بأعضائه وحالتهم، زي ما الشاشة بتقراه. / A call document with its members and states. */
    private fun callDoc(vararg members: Pair<String, String>): CallDoc {
        val data = LinkedHashMap<String, Any?>()
        data["status"] = "accepted"
        data["callerUid"] = "me-1"
        data["calleeUid"] = "uid-9"
        data["participants"] = members.map { it.first }
        for (member in members) {
            data["m_" + member.first] = mapOf(
                "state" to member.second,
                "name" to "اسم " + member.first,
                "role" to "student",
                "lastSeen" to System.currentTimeMillis()
            )
        }
        return CallDoc.from(data)
    }

    @Test
    fun aThirdPersonJoiningAndLeavingIsSaidOutLoud() {
        val pushes = ArrayList<(CallDoc?) -> Unit>()
        CallDocs.watchOverride = { _, onChange -> pushes.add(onChange) }
        try {
            val a = answered()
            pushes.forEach { it(callDoc("me-1" to "joined", "uid-9" to "joined", "u3" to "joined")) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            assertEquals("who came in is said", a.getString(R.string.call_joined, "اسم u3"), textOf("call_note"))
            assertTrue("and nothing about the echo is on the screen", !exists("call_echo"))

            pushes.forEach { it(callDoc("me-1" to "joined", "uid-9" to "joined", "u3" to "left")) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            assertEquals("who left is said", a.getString(R.string.call_left, "اسم u3"), textOf("call_note"))
            assertTrue("and it is still nothing at two", !exists("call_echo"))
        } finally {
            CallDocs.watchOverride = null
        }
    }

    @Test
    fun theCallOffersAddingSomebodyAndOpensTheList() {
        val a = answered()
        compose.waitForIdle()

        assertTrue("the button is there once the call is on", exists("call_add"))
        assertEquals(
            a.getString(R.string.call_add_person) + ". " + a.getString(R.string.call_add_person_hint),
            said("call_add")
        )

        a.actions.onAddPerson()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val opened = org.robolectric.Shadows.shadowOf(a).nextStartedActivity
        assertTrue("the list of accounts opens", opened != null)
        assertEquals("for this call", "call-1", opened?.getStringExtra(CallAddActivity.EXTRA_CALL_ID))
    }

    @Test
    fun aCallOfThreeIsSaidAsAGroupAndNamesWhoIsInIt() {
        val pushes = ArrayList<(CallDoc?) -> Unit>()
        CallDocs.watchOverride = { _, onChange -> pushes.add(onChange) }
        try {
            val a = answered()
            pushes.forEach { it(callDoc("me-1" to "joined", "uid-9" to "joined", "u3" to "joined")) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            assertEquals("the title says it is a group", a.getString(R.string.call_group_title), a.uiState.title)
            assertEquals(
                "and a line under the state names who is in it",
                a.getString(R.string.call_in_call, "اسم uid-9 واسم u3"),
                textOf("call_in_call")
            )
            assertEquals(
                "while the state itself stays the plain one",
                a.getString(R.string.call_status_accepted, "أ. أحمد"),
                textOf("call_status")
            )

            pushes.forEach { it(callDoc("me-1" to "joined", "uid-9" to "joined", "u3" to "left")) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            assertEquals("back to two, so the title goes back", a.getString(R.string.call_incoming_title), a.uiState.title)
            assertTrue("and the names line is gone", !exists("call_in_call"))
            assertEquals(
                "and the state is the two-person one again",
                a.getString(R.string.call_status_accepted, "أ. أحمد"),
                textOf("call_status")
            )
        } finally {
            CallDocs.watchOverride = null
        }
    }

    @Test
    fun anIncomingGroupCallSaysSoFromTheFirstMoment() {
        val intent = callIntent().putExtra(CallNotifications.EXTRA_GROUP, true)
        val a = screen(intent)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(a.getString(R.string.call_incoming_group_title), a.uiState.title)
    }

    @Test
    fun aDroppedLegOffersTheWayBack() {
        val a = answered()
        engine.listener!!.onFailed("ice_failed")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        compose.waitForIdle()

        // الاسم مش معروف من غير مستند، فالسطر بيقول «حد» زي باقي الشاشة.
        // The name is not known without a document, so the line says "someone" like the rest of the screen.
        assertEquals(
            "the drop is said",
            a.getString(R.string.call_leg_failed, a.getString(R.string.call_someone)),
            textOf("call_note")
        )
        assertTrue("and the way back is there", exists("call_rejoin"))
        assertEquals(
            a.getString(R.string.call_rejoin) + ". " + a.getString(R.string.call_rejoin_hint),
            said("call_rejoin")
        )
        assertEquals("the call is still on", CallState.ACCEPTED, a.uiState.state)

        a.actions.onRejoin()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        compose.waitForIdle()
        assertTrue("the button goes once it is back", !exists("call_rejoin"))
    }

    @Test
    fun answeringStartsTheVoiceAsTheCalleeAndSaysWhenTheAudioIsUp() {
        val a = answered()
        assertEquals("the engine started once", 1, engine.startCount)
        // الleg بيحكم مين يعمل العرض: اللي معرّفه أصغر، مش اللي اتصل. معرّف المستقبل هنا أصغر.
        // The leg decides who makes the offer: the smaller id, not the one who placed the call. The
        // callee's id is the smaller one here.
        assertEquals("as the offerer of this leg", true, engine.asCaller)
        assertEquals("the call's audio mode is on", AudioManager.MODE_IN_COMMUNICATION,
            (a.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager).mode)

        engine.listener!!.onConnected()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        compose.waitForIdle()
        assertEquals(a.getString(R.string.call_audio_connected), textOf("call_note"))
    }

    @Test
    fun aWeakLinkIsSaidAndNotTreatedAsAFailure() {
        val a = answered()
        engine.listener!!.onDisconnected()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        compose.waitForIdle()
        assertEquals(a.getString(R.string.call_audio_weak), textOf("call_note"))
        assertEquals("the call is still on", CallState.ACCEPTED, a.uiState.state)
    }

    @Test
    fun theOtherSidesOfferAndCandidatesReachTheEngine() {
        // المستند بقى بيدّي أعضائه، والleg هو اللي بيوصّل اللي الطرف التاني كتبه للمحرك.
        // The document names its members now, and the leg is what carries what the other side wrote
        // to the engine.
        var feed: ((CallDoc?) -> Unit)? = null
        var legFeed: ((LegDoc?) -> Unit)? = null
        CallDocs.watchOverride = { _, onChange -> feed = onChange }
        CallDocs.legWatchOverride = { _, _, onChange -> legFeed = onChange }
        try {
            val a = answered()
            feed?.invoke(callDoc("me-1" to "joined", "uid-9" to "joined"))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()
            assertTrue("the leg is watched", legFeed != null)
            // me-1 هو الأصغر، فهو اللي بيعمل العرض، واللي بيوصل للمحرك هو رد الطرف التاني ومرشحينه.
            // me-1 is the smaller id, so it makes the offer; what reaches the engine is the other
            // side's answer and their candidates.
            legFeed?.invoke(
                LegDoc(
                    uids = listOf("me-1", "uid-9"),
                    answer = "v=0 answer",
                    candidates = listOf("uid-9|" + SignalCandidate("0", 0, "far").encode())
                )
            )
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()
            assertEquals(listOf("v=0 answer"), engine.remoteAnswers)
            assertEquals(listOf("far"), engine.remoteCandidates.map { it.sdp })
            assertEquals(CallState.ACCEPTED, a.uiState.state)
        } finally {
            CallDocs.legWatchOverride = null
            CallDocs.watchOverride = null
        }
    }

    @Test
    fun anEndThatDidNotArriveKeepsTheCallRemembered() {
        // القفل مابوصلش: المكالمة بتفضل محفوظة على الجهاز عشان أول فتحة بعدها تقفلها، بدل ما المستند
        // يفضل مفتوح على السيرفر ويقفل على الطالب كل مكالمة جديدة لحد آخر الـexpiresAt.
        // The end did not land: the call stays remembered on the device so the next start closes it,
        // instead of the document staying open on the server and blocking the student's next call
        // until expiresAt.
        CallLog.storeOverride = HashMap()
        try {
            CallDocs.writeOverride = { _, fields, done ->
                if (fields["status"] == "ended") {
                    done(Result.failure(CallFailure("end_failed", "")))
                } else {
                    done(Result.success(Unit))
                }
            }
            val a = open()
            a.uidOverride = "me-1"
            a.answerOverride = { Result.success(Unit) }
            a.actions.onAccept()
            await("the call was accepted") { a.uiState.state == CallState.ACCEPTED }

            a.actions.onClose()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            val last = CallLog.last(context())
            assertTrue("the call is still remembered", last != null)
            assertTrue("and it is marked as an end that did not land", last!!.pendingEnd)
            assertEquals("it is the same call", "call-1", last.callId)
        } finally {
            CallLog.storeOverride = null
        }
    }

    @Test
    fun theCounterStopsWhenTheScreenClosesAndTheCallGoesOn() {
        val a = answered()
        engine.listener!!.onConnected()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        compose.waitForIdle()
        val before = a.uiState.duration
        assertTrue("the counter is running", before.isNotBlank())
        // الشاشة بتتقفل والمكالمة شغالة: المؤقّت بيمشي معاها، مش يفضل يصحّي المعالج كل ثانية.
        // The screen closes while the call goes on: the counter goes with it instead of waking the
        // processor every second.
        screens.last().pause().stop().destroy()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(5))
        assertEquals("the call is still on", CallState.ACCEPTED, a.uiState.state)
        assertEquals("the counter stopped with the screen", before, a.uiState.duration)
    }

    @Test
    fun anAudioFailureKeepsTheCallOnAndRecordsThePeerThatDropped() {
        val pushes = ArrayList<(CallDoc?) -> Unit>()
        CallDocs.watchOverride = { _, onChange -> pushes.add(onChange) }
        try {
            val a = answered()
            pushes.forEach { it(callDoc("me-1" to "joined", "uid-9" to "joined")) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            engine.listener!!.onFailed("ice_failed")
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            // الصوت وقع في طرف واحد: المكالمة مابتتقفلش على الطرفين، واللي وقع بيتقال باسمه، وطريق
            // الرجوع بيتعرض، والطرف اللي وقع بيتسجل عشان يبقى معروف.
            // The audio failed on one leg: the call is not ended for both, the one that dropped is
            // named, the way back is offered, and the peer that dropped is recorded.
            assertEquals("the call stays on", CallState.ACCEPTED, a.uiState.state)
            assertEquals(
                "the drop is said with the peer's name",
                a.getString(R.string.call_leg_failed, "اسم uid-9"),
                textOf("call_note")
            )
            assertTrue("the way back is on the screen", a.uiState.canRejoin)
            assertTrue("and it is a control, not just a line", exists("call_rejoin"))
            assertEquals(
                "the peer that dropped is the one recorded",
                listOf("uid-9"),
                CallRuntime.current?.failedPeerUids
            )
        } finally {
            CallDocs.watchOverride = null
        }
    }

    @Test
    fun aLateConnectedOrWeakLineIsNotSaidAfterTheCallIsOver() {
        val a = answered()
        // المكالمة خلصت بقفل من الطرف التاني: فشل الصوت بقى مش نهاية للمكالمة، فالتست بيمشي من
        // الحالة اللي فعلاً بتقفل الشاشة.
        // The call is over through the other side's close: an audio failure no longer ends the call,
        // so the test goes through the state that really finishes the screen.
        a.onCallEnded()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(CallState.ENDED, a.uiState.state)
        val status = a.uiState.status
        val note = a.uiState.note

        // الـleg بتوصل متأخرة بعد ما الصوت فشل: مفيش «اتوصلت» ولا عدّاد بيرجع يشتغل على مكالمة خلصت.
        // The leg arrives late after the audio failed: no "connected", and no counter starting again on
        // a call that is over.
        a.onVoiceConnected()
        a.onVoiceWeak()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals("the failure stays on screen", status, a.uiState.status)
        assertEquals("and nothing new is said", note, a.uiState.note)
        assertEquals("and no counter starts on a failed call", "", a.uiState.duration)
    }

    @Test
    fun theCallEndingElsewhereClosesTheEngineAndRestoresTheAudio() {
        var feed: ((CallDoc?) -> Unit)? = null
        CallDocs.watchOverride = { _, onChange -> feed = onChange }
        try {
            val a = answered()
            feed?.invoke(CallDoc(CallDoc.ENDED, "uid-9", "me-1", "أ. أحمد", "أنا", "uid-9"))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            assertEquals("the engine is closed", 1, engine.stopCount)
            assertEquals(AudioManager.MODE_NORMAL,
                (a.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager).mode)
        } finally {
            CallDocs.watchOverride = null
        }
    }

    @Test
    fun endingTheCallClosesTheEngineAndRestoresTheAudio() {
        CallDocs.writeOverride = { _, _, done -> done(Result.success(Unit)) }
        try {
            val a = answered()
            a.actions.onClose()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            assertEquals(1, engine.stopCount)
            assertEquals(AudioManager.MODE_NORMAL,
                (a.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager).mode)
            assertTrue(a.isFinishing)
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun muteAndSpeakerEachHaveANameThatSaysWhatTheyWillDo() {
        val a = answered()
        compose.waitForIdle()
        assertEquals(a.getString(R.string.call_mute) + ". " + a.getString(R.string.call_mute_hint), said("call_mute"))
        assertEquals("the speaker has a name and no description under it", a.getString(R.string.call_speaker_on), said("call_speaker"))

        a.actions.onToggleMute()
        compose.waitForIdle()
        assertTrue("the engine was muted", engine.mutedState)
        assertEquals("the name now says what unmuting does",
            a.getString(R.string.call_unmute) + ". " + a.getString(R.string.call_unmute_hint), said("call_mute"))
        assertEquals("and the change is said out loud", a.getString(R.string.call_note_muted), textOf("call_note"))
        assertEquals("muting does not close the call", CallState.ACCEPTED, a.uiState.state)

        a.actions.onToggleSpeaker()
        compose.waitForIdle()
        assertTrue((a.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager).isSpeakerphoneOn)
        assertEquals("and the speaker is not announced any more", a.getString(R.string.call_note_muted), textOf("call_note"))
        assertEquals(a.getString(R.string.call_speaker_off) + ". " + a.getString(R.string.call_speaker_off_hint), said("call_speaker"))

        a.actions.onToggleMute()
        compose.waitForIdle()
        assertFalse(engine.mutedState)
    }

    @Test
    fun noMuteOrSpeakerBeforeTheCallStarts() {
        open()
        compose.waitForIdle()
        assertTrue(!exists("call_mute"))
        assertTrue(!exists("call_speaker"))
        assertTrue("and still one close control at most", !exists("call_close"))
    }

    @Test
    fun aRefusedMicrophoneKeepsTheCalleeRingingAndSaysWhy() {
        org.robolectric.Shadows.shadowOf(context()).denyPermissions(Manifest.permission.RECORD_AUDIO)
        MicPermission.permanentlyDeniedOverride = false
        val a = open()
        a.answerOverride = { Result.success(Unit) }
        a.actions.onAccept()

        val asked = org.robolectric.Shadows.shadowOf(a).lastRequestedPermission
        assertTrue("the microphone was asked for", asked.requestedPermissions.contains(Manifest.permission.RECORD_AUDIO))
        assertEquals("not answered while the question is open", CallState.RINGING, a.uiState.state)

        a.onRequestPermissionsResult(CallActivity.REQ_MIC, arrayOf(Manifest.permission.RECORD_AUDIO), intArrayOf(PackageManager.PERMISSION_DENIED))
        compose.waitForIdle()
        assertEquals(a.getString(R.string.call_mic_denied), textOf("call_note"))
        assertEquals("still ringing, so it can be declined or tried again", CallState.RINGING, a.uiState.state)
        assertEquals("no voice was started", 0, engine.startCount)
        assertTrue("decline is still there", exists("call_decline"))
    }

    @Test
    fun anAllowedMicrophoneCompletesTheAnswer() {
        org.robolectric.Shadows.shadowOf(context()).denyPermissions(Manifest.permission.RECORD_AUDIO)
        val a = open()
        a.uidOverride = "me-1"
        a.answerOverride = { Result.success(Unit) }
        a.actions.onAccept()
        assertEquals(CallState.RINGING, a.uiState.state)

        org.robolectric.Shadows.shadowOf(context()).grantPermissions(Manifest.permission.RECORD_AUDIO)
        a.onRequestPermissionsResult(CallActivity.REQ_MIC, arrayOf(Manifest.permission.RECORD_AUDIO), intArrayOf(PackageManager.PERMISSION_GRANTED))
        await("the answer went through") { a.uiState.state == CallState.ACCEPTED }
        assertEquals(1, engine.startCount)
    }

    @Test
    fun theCallerStartsTheVoiceWithTheRelayFromTheStartReply() {
        val relay = TurnConfig(listOf("turn:relay.example:3478"), "u", "p")
        val intent = callerIntent().putExtra(CallActivity.EXTRA_TURN, TurnConfig.toJson(relay))
        screen(intent)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals("the engine started on its own", 1, engine.startCount)
        assertEquals("as the caller", true, engine.asCaller)
        assertEquals("with the relay the start reply carried", relay, engine.turn)
    }

    @Test
    fun theCallKeepsRunningWhenTheScreenLeavesTheForeground() {
        val controller = Robolectric.buildActivity(CallActivity::class.java, callIntent())
        screens.add(controller)
        val a = controller.setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        a.uidOverride = "me-1"
        a.answerOverride = { Result.success(Unit) }
        a.actions.onAccept()
        await("the call was accepted") { a.uiState.state == CallState.ACCEPTED }
        assertEquals("the engine started once", 1, engine.startCount)

        // التطبيق راح للخلفية والشاشة اتقفت: الصوت مابيتوقفش، والمكالمة هي هي.
        // The app went to the background and the screen closed: the audio is not stopped, and the
        // call is the same call.
        controller.pause().stop()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals("the audio was not stopped", 0, engine.stopCount)
        assertEquals("the call is still the live one", "call-1", CallRuntime.current?.callId)

        // والشاشة اتشالت خلاص من غير ما حد يقفلها: المكالمة لسه شغالة.
        // The screen is gone altogether without anybody closing it: the call is still up.
        controller.destroy()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals("the engine is still running", 0, engine.stopCount)
        assertEquals("the call outlived the screen", "call-1", CallRuntime.current?.callId)
        assertEquals("nothing was written to the call", 0, written.size)
    }

    @Test
    fun backHidesTheScreenAndLeavesTheCallRunning() {
        val controller = Robolectric.buildActivity(CallActivity::class.java, callIntent())
        screens.add(controller)
        val a = controller.setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        a.uidOverride = "me-1"
        a.answerOverride = { Result.success(Unit) }
        a.actions.onAccept()
        await("the call was accepted") { a.uiState.state == CallState.ACCEPTED }
        assertEquals("the engine started once", 1, engine.startCount)

        // الرجوع مش إنهاء: الشاشة بتختفي، والمكالمة بتفضل شغالة.
        // Back is not ending: the screen hides and the call keeps running.
        a.onBackPressedDispatcher.onBackPressed()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("the screen went away", a.isFinishing)

        controller.pause().stop().destroy()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals("the audio was not stopped", 0, engine.stopCount)
        assertEquals("the call is still the live one", "call-1", CallRuntime.current?.callId)
        assertTrue("the call was not ended in the document", written.none { it["status"] == "ended" })
    }

    @Test
    fun aStuckCallOpensFromTheDocumentAndEndsFromItsOwnButton() {
        CallDocs.readOverride = { _, done ->
            done(CallDoc(CallDoc.ACCEPTED, "caller-1", "callee-2", "أ. أحمد", "يوسف", ""))
        }
        CallLog.remember(context(), "call-9", true, "يوسف")
        try {
            // إشعار المكالمة الشغالة أو زرار «افتح المكالمة الحالية»: معرّف مكالمة وبس.
            // The live call's notification or the "open the current call" button: a call id and nothing else.
            val a = screen(
                Intent(context(), CallActivity::class.java)
                    .putExtra(CallNotifications.EXTRA_CALL_ID, "call-9")
            )
            a.uidOverride = "me-1"
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            assertEquals("the call's own state, from the document", CallState.ACCEPTED, a.uiState.state)
            assertEquals(
                a.getString(R.string.call_status_accepted, "أ. أحمد"),
                textOf("call_status")
            )
            assertTrue("the way out is a button that ends it", exists("call_close"))
            assertEquals(
                a.getString(R.string.call_end) + ". " + a.getString(R.string.call_end_hint),
                said("call_close")
            )
            // مفيش صوت في التطبيق ده للمكالمة دي، فكتم المايك والسماعة مالهمش لازمة عليها.
            // There is no audio in this app for this call, so mute and the speaker have no place on it.
            assertTrue("no mute on a call with no audio here", !exists("call_mute"))
            assertTrue("no speaker either", !exists("call_speaker"))

            a.actions.onClose()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            assertTrue("the stuck call is ended in the document", written.any { it["status"] == "ended" })
            assertEquals(
                "under the account that ended it",
                "me-1",
                written.firstOrNull { it["status"] == "ended" }?.get("endedBy")
            )
            assertTrue("the screen is gone once the call ended", a.isFinishing)
        } finally {
            CallDocs.readOverride = null
        }
    }

    @Test
    fun aRefusedMicrophoneEndsTheCallersCallSoTheOtherSideStopsRinging() {
        org.robolectric.Shadows.shadowOf(context()).denyPermissions(Manifest.permission.RECORD_AUDIO)
        MicPermission.permanentlyDeniedOverride = false
        val written = ArrayList<Map<String, Any>>()
        CallDocs.writeOverride = { _, fields, done -> written.add(fields); done(Result.success(Unit)) }
        try {
            val a = screen(callerIntent())
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            a.uidOverride = "caller-me"
            a.onRequestPermissionsResult(CallActivity.REQ_MIC, arrayOf(Manifest.permission.RECORD_AUDIO), intArrayOf(PackageManager.PERMISSION_DENIED))
            compose.waitForIdle()

            assertEquals(CallState.FAILED, a.uiState.state)
            assertEquals(a.getString(R.string.call_mic_denied_caller), textOf("call_status"))
            assertTrue("the call is ended on the server", written.any { it["status"] == "ended" })
            assertEquals("no voice was started", 0, engine.startCount)
        } finally {
            CallDocs.writeOverride = null
        }
    }

    @Test
    fun theLineAboutWhoCameInGoesAwayByItself() {
        val pushes = ArrayList<(CallDoc?) -> Unit>()
        CallDocs.watchOverride = { _, onChange -> pushes.add(onChange) }
        try {
            val a = answered()
            pushes.forEach { it(callDoc("me-1" to "joined", "uid-9" to "joined", "u3" to "joined")) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()
            assertEquals(
                "the line is there when it happens",
                a.getString(R.string.call_joined, "اسم u3"),
                textOf("call_note")
            )

            // أربع ثواني وبعدها السطر بيمشي لوحده، والإعلان فضل زي ما هو.
            // Four seconds and the line clears itself, with the announcement unchanged.
            org.robolectric.shadows.ShadowLooper.idleMainLooper(4, java.util.concurrent.TimeUnit.SECONDS)
            compose.waitForIdle()
            assertEquals("and it clears itself after a moment", "", textOf("call_note"))
            assertTrue("and nothing about the echo came back", !exists("call_echo"))
        } finally {
            CallDocs.watchOverride = null
        }
    }

    @Test
    fun comingInAndGoingOutEachHaveTheirOwnTone() {
        val pushes = ArrayList<(CallDoc?) -> Unit>()
        CallDocs.watchOverride = { _, onChange -> pushes.add(onChange) }
        try {
            answered()
            // الطرف التاني اللي المكالمة اتبنت عليه: مفيش نغمة ومفيش سطر، «الصوت وصل» بيقول كده.
            // The other side the call was built on: no tone and no line, "the audio is up" says it.
            pushes.forEach { it(callDoc("me-1" to "joined", "uid-9" to "joined")) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()
            assertTrue("the first one in makes no tone", tones.isEmpty())
            // سطر الدخول مالوش وجود؛ سطر «الصوت وصل» مسموح وبيتقفل لوحده.
            // There is no join line; the "audio is up" line is expected and clears itself.
            assertTrue("and no join line either", !textOf("call_note").contains("دخل"))

            pushes.forEach { it(callDoc("me-1" to "joined", "uid-9" to "joined", "u3" to "joined")) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()
            assertEquals(
                "and the tone comes with the second one in",
                listOf(R.raw.maat_join),
                tones
            )

            pushes.forEach { it(callDoc("me-1" to "joined", "uid-9" to "joined", "u3" to "left")) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()
            assertEquals(
                "and the leave tone is a different one",
                listOf(R.raw.maat_join, R.raw.maat_leave),
                tones
            )
        } finally {
            CallDocs.watchOverride = null
        }
    }

    @Test
    fun theNamesLineIsShownWithoutBeingAnnounced() {
        val pushes = ArrayList<(CallDoc?) -> Unit>()
        CallDocs.watchOverride = { _, onChange -> pushes.add(onChange) }
        try {
            answered()
            pushes.forEach { it(callDoc("me-1" to "joined", "uid-9" to "joined", "u3" to "joined")) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()

            val names = compose.onAllNodesWithTag("call_in_call", useUnmergedTree = true)
                .fetchSemanticsNodes().firstOrNull()
            assertTrue("the names are on the screen", names != null)
            assertTrue(
                "and it is not a live region, so it is not said on its own",
                names?.config?.getOrNull(SemanticsProperties.LiveRegion) == null
            )
        } finally {
            CallDocs.watchOverride = null
        }
    }
}
