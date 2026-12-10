package com.maat.legal

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import com.maat.legal.calls.CallAdded
import com.maat.legal.calls.CallFailure
import com.maat.legal.lessons.PeopleDirectory
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.ui.CallAddActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * شاشة «إضافة شخص» زي ما حد بيسمعها: قايمة الحسابات بالاسم، واللي في المكالمة مش فيها، والبحث
 * بيضيّق القايمة، وكل رد من الـWorker بيتقال بنصه — كاملة، ومشغولة، ومش متاحة، وأي فشل تاني بكوده.
 *
 * The "add a person" screen as somebody hears it: the accounts by name, whoever is in the call left
 * out, the search narrowing the list, and every answer from the Worker said in its own line — full,
 * busy, not reachable, and any other failure with its code.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class CallAddTest {

    @get:Rule val compose = createEmptyComposeRule()

    /** اللي الـWorker بيرد بيه في التست ده. / What the Worker answers in this test. */
    private var answer: (String) -> Result<CallAdded> = { Result.success(CallAdded("call-1", "أحمد", 3)) }

    /** اللي اتطلب إضافته، بالترتيب. / Who was asked to be added, in order. */
    private val asked = ArrayList<String>()

    private fun context() = org.robolectric.RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        asked.clear()
        PeopleDirectory.clear()
        PeopleDirectory.loadOverride = { _, done ->
            done(
                Result.success(
                    listOf(
                        PeopleDirectory.Person("u3", "أحمد", "a@example.com"),
                        PeopleDirectory.Person("u2", "منى", "m@example.com"),
                        PeopleDirectory.Person("me-1", "أنا", "me@example.com")
                    )
                )
            )
        }
    }

    @After
    fun tearDown() {
        PeopleDirectory.loadOverride = null
    }

    /**
     * بيفتح الشاشة على مكالمة فيها me-1 وu2، فالقايمة المفروض تبقى أحمد بس.
     * Opens the screen on a call with me-1 and u2 in it, so the list is Ahmed alone.
     */
    private fun open(): CallAddActivity {
        val controller = Robolectric.buildActivity(
            CallAddActivity::class.java,
            CallAddActivity.intent(context(), "call-1", listOf("me-1", "u2"))
        )
        val a = controller.get()
        // الحساب قبل الفتح، لأن القايمة بتتقرا في onCreate.
        // The account before the screen opens, because the list is read in onCreate.
        a.userOverride = SignedInUser(uid = "me-1", email = "me@example.com")
        a.addOverride = { uid ->
            asked.add(uid)
            answer(uid)
        }
        controller.setup()
        compose.waitForIdle()
        return a
    }

    private fun said(tag: String): String =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()

    private fun textOf(tag: String): String =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theListIsTheAccountsMinusWhoeverIsInTheCall() {
        val a = open()
        assertEquals("the one who can be added", "أحمد", said("call_add_row_0"))
        assertFalse("the list ends there", exists("call_add_row_1"))
        assertFalse("the one already in the call is not offered", exists("call_add_empty"))
        assertEquals(a.getString(R.string.call_add_title), a.title)
    }

    @Test
    fun theSearchNarrowsTheListAndSaysWhenNothingMatches() {
        val a = open()
        a.actions.onSearchChange("أح")
        compose.waitForIdle()
        assertEquals("the match stays", "أحمد", said("call_add_row_0"))

        a.actions.onSearchChange("منى")
        compose.waitForIdle()
        assertFalse("no row for somebody in the call", exists("call_add_row_0"))
        assertEquals(
            "and the screen says there is nobody",
            a.getString(R.string.call_add_empty),
            textOf("call_add_empty")
        )
    }

    @Test
    fun pickingSomebodyAsksTheWorkerAndComesBack() {
        val a = open()
        a.actions.onPick("u3")
        compose.waitForIdle()

        assertEquals("the one that was picked", listOf("u3"), asked)
        assertTrue("the screen is on its way back", a.isFinishing)
        assertEquals(
            "and it says the request worked",
            android.app.Activity.RESULT_OK,
            org.robolectric.Shadows.shadowOf(a).resultCode
        )
    }

    @Test
    fun aFullCallSaysSoAndStaysOpen() {
        answer = { Result.failure(CallFailure("full", "")) }
        val a = open()
        a.actions.onPick("u3")
        compose.waitForIdle()

        assertEquals(a.getString(R.string.call_add_full), textOf("call_add_status"))
        assertFalse("the screen stays so another try is possible", a.isFinishing)
    }

    @Test
    fun somebodyBusyIsSaidByName() {
        answer = { Result.failure(CallFailure("conflict", "")) }
        val a = open()
        a.actions.onPick("u3")
        compose.waitForIdle()

        assertEquals(a.getString(R.string.call_add_busy, "أحمد"), textOf("call_add_status"))
    }

    @Test
    fun somebodyNotRegisteredIsSaidByName() {
        answer = { Result.failure(CallFailure("callee_unreachable", "")) }
        val a = open()
        a.actions.onPick("u3")
        compose.waitForIdle()

        assertEquals(a.getString(R.string.call_add_unreachable, "أحمد"), textOf("call_add_status"))
    }

    @Test
    fun aDeviceOnAnotherFirebaseProjectSaysSoAndIsNotCalledUnreachable() {
        answer = { Result.failure(CallFailure("callee_push_mismatch", "")) }
        val a = open()
        a.actions.onPick("u3")
        compose.waitForIdle()

        val shown = textOf("call_add_status")
        assertEquals(a.getString(R.string.call_add_push_mismatch, "أحمد"), shown)
        assertTrue(
            "the line must not say the person is unavailable / السطر مابيقولش إنه مش متاح",
            !shown.contains(a.getString(R.string.call_add_unreachable, "أحمد"))
        )
    }

    @Test
    fun anyOtherFailureCarriesItsCode() {
        answer = { Result.failure(CallFailure("forbidden", "")) }
        val a = open()
        a.actions.onPick("u3")
        compose.waitForIdle()

        assertEquals(a.getString(R.string.call_add_failed, "أحمد", "forbidden"), textOf("call_add_status"))
        assertFalse(a.isFinishing)
    }
}
