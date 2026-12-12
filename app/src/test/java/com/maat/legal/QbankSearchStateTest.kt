package com.maat.legal

import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.QbankActivity
import com.maat.legal.ui.QbankSearchViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * نص البحث في بنك الأسئلة بيفضل موجود لما الشاشة تتعاد (rotation أو إعادة بناء بعد تغيير الثيم) ولما
 * النظام يقتل العملية ويرجّعها. اللي بيدوّر على سؤال بيكتب استعلام طويل، وضياعه معناه يدوّر تاني.
 *
 * The question-bank search text stays when the screen is rebuilt (a rotation, or a rebuild after a
 * theme change) and when the system kills the process and restores it. Somebody looking for a
 * question types a long query, and losing it means searching all over again.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class QbankSearchStateTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private val typed = "ميعاد الطعن في حكم الجنايات"

    /** الفهرس وأسماء القوانين بيتقروا بره الخيط الرئيسي، فبنستنى مع تدوير الخيط الرئيسي. */
    /** The index and the law titles are read off the main thread, so wait while idling the main thread. */
    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun theSearchTextSurvivesTheScreenBeingRebuilt() {
        val controller = Robolectric.buildActivity(QbankActivity::class.java).setup()
        settle(1500)
        controller.get().actions.onQueryChange(typed)
        settle(200)

        // إعادة الشاشة زي تغيير الثيم أو حجم الخط أو الـrotation.
        // Rebuilding the screen like a theme or text-size change or a rotation.
        controller.configurationChange()
        settle(1500)

        assertEquals(typed, controller.get().uiState.query)
    }

    @Test fun theSearchTextSurvivesTheProcessBeingKilled() {
        // موت العملية: الحالة المحفوظة بتتفك في ViewModel جديد، زي ما النظام بيعمل.
        // A process death: the saved state is read back into a new ViewModel, the way the system does it.
        val handle = SavedStateHandle()
        QbankSearchViewModel(handle).setQuery(typed)

        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        val restored = QbankSearchViewModel(restoredHandle)

        assertEquals(typed, restored.query)
    }

    @Test fun anEmptySearchIsEmptyNotMissing() {
        // مفيش بحث محفوظ: الشاشة بتفتح بخانة فاضية، مش بانهيار.
        // No saved search: the screen opens with an empty field, not a crash.
        val vm = QbankSearchViewModel(SavedStateHandle())
        assertEquals("", vm.query)
    }
}
