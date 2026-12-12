package com.maat.legal

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.RecorderViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * خبر التسجيل اللي اتقطع بإعادة الشاشة لازم يوصل للشاشة الجديدة مرة واحدة، وبعدها يتمسح.
 *
 * The news that a rebuild interrupted a recording has to reach the new screen once, and then be
 * cleared.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class RecorderStateTest {

    @Test fun theInterruptedRecordingIsKnownAfterARebuild() {
        val vm = RecorderViewModel(SavedStateHandle())
        assertNull(vm.interruptedSeconds)

        vm.recordInterrupted(seconds = 83, name = "rec_1.m4a")

        assertEquals(83, vm.interruptedSeconds)
        assertEquals("rec_1.m4a", vm.interruptedName)
    }

    @Test fun theNewsSurvivesTheProcessBeingKilled() {
        // موت العملية: الحالة المحفوظة بتتفك في ViewModel جديد، زي ما النظام بيعمل.
        // A process death: the saved state is read back into a new ViewModel, the way the system does it.
        val handle = SavedStateHandle()
        RecorderViewModel(handle).recordInterrupted(seconds = 42, name = "rec_2.m4a")

        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        val restored = RecorderViewModel(restoredHandle)

        assertEquals(42, restored.interruptedSeconds)
        assertEquals("rec_2.m4a", restored.interruptedName)
    }

    @Test fun theNewsIsSaidOnceOnly() {
        val vm = RecorderViewModel(SavedStateHandle())
        vm.recordInterrupted(seconds = 10, name = "rec_3.m4a")

        vm.clearInterrupted()

        assertNull(vm.interruptedSeconds)
        assertNull(vm.interruptedName)
    }
}
