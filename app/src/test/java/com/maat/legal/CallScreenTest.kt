package com.maat.legal

import android.content.Intent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import com.maat.legal.calls.CallFailure
import com.maat.legal.calls.CallNotifications
import com.maat.legal.calls.CallState
import com.maat.legal.ui.CallActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * شاشة المكالمة الجاية زي ما حد بيسمعها: مين بيتصل وإيه دوره، والحالة، وزرارين كل واحد ليه وصف
 * بيقول هو بيعمل إيه، والحالة بتتعلن لوحدها لما تتغير، والصوت لما يبقى مش في البناء بيتقال صريح.
 *
 * The incoming call screen as somebody hears it: who is calling and their role, the state, two
 * buttons each carrying a description of what it does, the state announced when it changes, and the
 * missing audio said plainly instead of pretended.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class CallScreenTest {

    @get:Rule val compose = createEmptyComposeRule()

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

    private fun open(withCall: Boolean = true): CallActivity {
        val a = Robolectric.buildActivity(CallActivity::class.java, callIntent(withCall)).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        return a
    }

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
        val a = Robolectric.buildActivity(
            CallActivity::class.java,
            Intent(context(), CallActivity::class.java).apply {
                putExtra(CallNotifications.EXTRA_CALL_ID, "call-2")
                putExtra(CallNotifications.EXTRA_FROM_UID, "uid-9")
            }
        ).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        compose.waitForIdle()

        val caller = textOf("call_caller")
        assertTrue("a name is never invented, «someone» is said: $caller", caller.contains(a.getString(R.string.call_someone)))
        assertEquals(a.getString(R.string.call_role_student), caller.substringAfter(" · "))
    }

    @Test
    fun answeringSaysTheCallStartedAndThatAudioIsNotInThisBuild() {
        val a = open()
        a.answerOverride = { Result.success(Unit) }
        a.actions.onAccept()
        await("the call was accepted") { a.uiState.state == CallState.ACCEPTED }

        assertEquals(a.getString(R.string.call_status_accepted), textOf("call_status"))
        assertEquals(a.getString(R.string.call_audio_not_ready), textOf("call_note"))
        assertTrue("nothing left to answer", !exists("call_accept"))
        assertTrue("nothing left to decline", !exists("call_decline"))
        assertTrue("the screen can be closed", exists("call_close"))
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
}
