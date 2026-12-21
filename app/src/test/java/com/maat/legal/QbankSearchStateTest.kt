package com.maat.legal

import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.QbankActivity
import com.maat.legal.ui.QbankSearchViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    /**
     * بينتظر شغل الخلفية يخلص، وبعدها بينفّذ اللي رجع منه على الخيط الرئيسي: الفهرس وأسماء القوانين
     * بيتقروا على خيط تاني، فالنوم بمدة ثابتة كان بيخلّي النتيجة تتغير مع سرعة الجهاز.
     *
     * Waits for the background work to finish, then runs what came back on the main thread: the index
     * and the law titles are read on another thread, so sleeping for a fixed time made the result
     * depend on how fast the machine is.
     */
    private fun awaitLoaded(a: QbankActivity) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!a.loaded && System.currentTimeMillis() < deadline) {
            com.maat.legal.util.AppExecutors.drain(1_000)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertTrue("الفهرس والأسماء وصلوا / the question index loaded", a.loaded)
    }

    /**
     * بينطر الشغل اللي بيرجع على الخيط الرئيسي: الساعة الوهمية بتتقدم بالمدة دي، فكل اللي مستحق فيها
     * بيتنفذ على طول وبنفس النتيجة كل مرة. النوم على الوقت الحقيقي كان بيخلّي النتيجة تتغير مع سرعة
     * الجهاز، والتست اللي بيبني على الوقت الحقيقي بيبقى رهان.
     *
     * Waits for the work that comes back on the main thread: the virtual clock advances by this
     * interval, so everything due in it runs at once and with the same result every time. Sleeping on
     * real time made the result depend on how fast the machine is, and a test built on real time is a
     * gamble.
     */
    private fun settle(ms: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
    }

    @Test fun theSearchTextSurvivesTheScreenBeingRebuilt() {
        val controller = Robolectric.buildActivity(QbankActivity::class.java).setup()
        awaitLoaded(controller.get())
        controller.get().actions.onQueryChange(typed)
        settle(200)

        // إعادة الشاشة زي تغيير الثيم أو حجم الخط أو الـrotation.
        // Rebuilding the screen like a theme or text-size change or a rotation.
        controller.configurationChange()
        awaitLoaded(controller.get())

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
