package com.maat.legal

import android.content.Intent
import com.maat.legal.calls.CallInvite
import com.maat.legal.calls.CallNotifications
import com.maat.legal.calls.CallPush
import com.maat.legal.calls.IncomingRing
import com.maat.legal.ui.CallActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * الرسالة الجاية من فايربيز: المكالمة بتتحول لإشعار وبترجع true (فالتحديثات مابتشوفهاش)، وأي رسالة
 * تانية بترجع false وبتكمل على مسارها القديم. واللي بيتقري في الإشعار هو الاسم والدور.
 *
 * The message arriving from Firebase: a call turns into a notification and returns true (so updates
 * never see it), and any other message returns false and continues on its old path. What the
 * notification reads is the name and the role.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class CallPushTest {

    private fun context() = org.robolectric.RuntimeEnvironment.getApplication()

    private fun callData(name: String = "أ. أحمد", role: String = "teacher") = mapOf(
        "type" to "call",
        "callId" to "call-1",
        "fromUid" to "uid-9",
        "callerName" to name,
        "callerRole" to role
    )

    @Test
    fun aCallMessageIsTakenOverAndTheUpdatePathNeverSeesIt() {
        assertTrue(CallPush.handle(context(), callData()))
    }

    @Test
    fun anUpdateMessageIsLeftToTheOldPath() {
        assertFalse(CallPush.handle(context(), mapOf("type" to "update", "versionCode" to "36")))
        assertFalse(CallPush.handle(context(), emptyMap()))
    }

    @Test
    fun aBrokenCallMessageIsLeftToTheOldPathToo() {
        assertFalse(CallPush.handle(context(), mapOf("type" to "call", "callId" to "", "fromUid" to "uid-9")))
    }

    @Test
    fun whatTheNotificationReadsIsTheNameAndTheRole() {
        val ctx = context()
        val invite = CallInvite.fromData(callData())!!
        val line = CallPush.line(ctx, invite)
        assertTrue("the name is read: $line", line.contains("أ. أحمد"))
        assertTrue("the role is read: $line", line.contains(ctx.getString(R.string.call_role_teacher)))
        assertTrue("the reader knows it is a call from somebody", line.startsWith(ctx.getString(R.string.call_from, "").trim()))
    }

    @Test
    fun aCallWithNoNameIsReadAsSomebody() {
        val ctx = context()
        val invite = CallInvite.fromData(callData(name = ""))!!
        assertTrue(CallPush.line(ctx, invite).contains(ctx.getString(R.string.call_someone)))
    }

    @Test
    fun aGroupAddIsReadAsAGroupWithWhoIsAlreadyThere() {
        val ctx = context()
        val data = callData() + mapOf("group" to "true", "count" to "3", "withName" to "منى")
        val invite = CallInvite.fromData(data)!!
        assertTrue("it is a group call", invite.group)
        assertEquals("three in the call", 3, invite.count)
        assertEquals("and who was already inside", "منى", invite.withName)
        assertEquals(
            ctx.getString(
                R.string.call_group_from,
                "أ. أحمد · " + ctx.getString(R.string.call_role_teacher),
                "منى"
            ),
            CallPush.line(ctx, invite)
        )
    }

    @Test
    fun aGroupAddWithNobodyNamedStillReadsAsSomebody() {
        val ctx = context()
        val invite = CallInvite.fromData(callData() + mapOf("group" to "true", "count" to "3"))!!
        assertTrue(CallPush.line(ctx, invite).contains(ctx.getString(R.string.call_someone)))
    }

    @Test
    fun theIntentCarriesTheGroupToTheScreen() {
        val ctx = context()
        val invite = CallInvite.fromData(
            callData() + mapOf("group" to "true", "count" to "3", "withName" to "منى")
        )!!
        val open = CallNotifications.intentFor(ctx, invite, null)
        assertTrue(open.getBooleanExtra(CallNotifications.EXTRA_GROUP, false))
        assertEquals(3, open.getIntExtra(CallNotifications.EXTRA_COUNT, 0))
        assertEquals("منى", open.getStringExtra(CallNotifications.EXTRA_WITH_NAME))
    }

    @Test
    fun theIntentCarriesTheWholeCallToTheScreen() {
        val ctx = context()
        val invite = CallInvite.fromData(callData())!!
        val open = CallNotifications.intentFor(ctx, invite, null)
        assertEquals(CallActivity::class.java.name, open.component?.className)
        assertEquals("call-1", open.getStringExtra(CallNotifications.EXTRA_CALL_ID))
        assertEquals("uid-9", open.getStringExtra(CallNotifications.EXTRA_FROM_UID))
        assertEquals("أ. أحمد", open.getStringExtra(CallNotifications.EXTRA_CALLER_NAME))
        assertEquals("teacher", open.getStringExtra(CallNotifications.EXTRA_CALLER_ROLE))

        val accept = CallNotifications.intentFor(ctx, invite, CallNotifications.ACTION_ACCEPT)
        assertEquals(CallNotifications.ACTION_ACCEPT, accept.action)
        assertTrue("the screen opens from outside the app", accept.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun theTwoNotificationButtonsDoNotDoTheSameThing() {
        assertTrue(CallNotifications.ACTION_ACCEPT != CallNotifications.ACTION_DECLINE)
    }

    @Test
    fun theRingStartsWithTheNotificationAndStopsWithIt() {
        val started = ArrayList<Boolean>()
        IncomingRing.stop()
        IncomingRing.hook = { started.add(it) }
        try {
            assertTrue(CallPush.handle(context(), callData()))
            // الرنة بتستنى لحظة لو قارئ الشاشة شغال، فبنمشي الوقت لحد ما تبدأ.
            // The ring waits a moment when a screen reader is on, so the time is moved on until it starts.
            org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
            assertTrue("the phone rings from the notification", started.contains(true))

            CallNotifications.cancel(context())
            assertEquals("and it stops when the notification goes", false, started.last())
        } finally {
            IncomingRing.hook = null
            IncomingRing.stop()
        }
    }
}
