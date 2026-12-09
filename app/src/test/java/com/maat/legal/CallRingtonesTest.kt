package com.maat.legal

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import com.maat.legal.calls.CallRingtones
import com.maat.legal.data.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * رنة المكالمات والفايبرشن: رنة التطبيق هي الأصل، واللي الطالب بيختاره من التليفون بيتخزن وبيترن بيه،
 * والفايبرشن بيحترم المفتاح ووضع الصامت.
 *
 * The call ringtone and the vibration: the app's own ring is the default, what the student picks from
 * the phone is stored and rung, and the vibration obeys the switch and silent mode.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class CallRingtonesTest {

    private fun context(): Context = org.robolectric.RuntimeEnvironment.getApplication()

    /** مدير الصوت الحقيقي: وضع الرنين بيتغيّر من عليه زي ما التليفون بيعمل. */
    /** The real audio manager: the ringer mode is set through it the way the phone does. */
    private fun audio(): AudioManager = context().getSystemService(AudioManager::class.java)

    @Before
    fun clean() {
        SettingsStore.setCallRingtone(context(), "", "")
        SettingsStore.setCallVibrate(context(), true)
        audio().ringerMode = AudioManager.RINGER_MODE_NORMAL
    }

    @Test
    fun theAppsOwnRingIsWhatRingsUntilTheStudentPicksOne() {
        // من غير اختيار: رنة التطبيق نفسها، واسمها في الإعدادات.
        // With no choice yet: the app's own ring, and its name in settings.
        assertEquals(context().getString(R.string.settings_call_ringtone_default), CallRingtones.label(context()))
        assertEquals(
            "android.resource://" + context().packageName + "/" + R.raw.maat_ring,
            CallRingtones.uri(context()).toString()
        )
    }

    @Test
    fun aRingtonePickedFromThePhoneIsRememberedAndUsed() {
        val picked = "content://media/internal/audio/media/42"
        CallRingtones.set(context(), picked, "نغمة الجامعة")
        assertEquals("نغمة الجامعة", CallRingtones.label(context()))
        assertEquals(Uri.parse(picked), CallRingtones.uri(context()))
    }

    @Test
    fun pickingTheAppRingAgainBringsTheNameBack() {
        // الرجوع لرنة التطبيق بيتخزن كـفاضي، والاسم بيرجع لاسم التطبيق.
        // Going back to the app's ring is stored as empty, and the name goes back with it.
        CallRingtones.set(context(), "content://media/internal/audio/media/42", "نغمة الجامعة")
        CallRingtones.set(context(), "", "")
        assertEquals(context().getString(R.string.settings_call_ringtone_default), CallRingtones.label(context()))
    }

    @Test
    fun theSwitchStopsTheVibration() {
        assertTrue("it vibrates by default", CallRingtones.shouldVibrate(context()))
        SettingsStore.setCallVibrate(context(), false)
        assertFalse("the switch is off, so no vibration", CallRingtones.shouldVibrate(context()))
    }

    @Test
    fun silentModeStopsTheVibrationEvenWhenTheSwitchIsOn() {
        assertTrue("the switch is on", SettingsStore.callVibrate(context()))
        audio().ringerMode = AudioManager.RINGER_MODE_SILENT
        assertFalse("a silent phone does not shake", CallRingtones.shouldVibrate(context()))
    }

    @Test
    fun theVibrationStopsWithTheRing() {
        // الهزّ بيتوقف لما الرنة تتوقف، زي ما بيبدأ معاها.
        // The shake stops when the ring stops, the same way it starts with it.
        com.maat.legal.calls.IncomingRing.hook = { }
        try {
            com.maat.legal.calls.IncomingRing.start(context())
            com.maat.legal.calls.IncomingRing.stop()
            assertFalse("the ring is off", com.maat.legal.calls.IncomingRing.isStarted())
        } finally {
            com.maat.legal.calls.IncomingRing.hook = null
        }
    }
}
