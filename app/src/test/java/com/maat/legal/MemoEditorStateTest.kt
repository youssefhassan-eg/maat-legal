package com.maat.legal

import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.MemoEditorActivity
import com.maat.legal.ui.MemoEditorViewModel
import com.maat.legal.ui.compose.MemoForm
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * نص المذكرة بيفضل موجود لما الشاشة تتعاد (rotation أو إعادة بناء بعد تغيير الثيم) ولما النظام يقتل
 * العملية ويرجّعها. اللي بيكتب بالصوت بيملأ الخانات على مهل، وضياع النص معناه الشغل كله راح.
 *
 * The memo's text stays when the screen is rebuilt (a rotation, or a rebuild after a theme change)
 * and when the system kills the process and restores it. Somebody writing by voice fills the fields
 * slowly, and losing the text means losing all of it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class MemoEditorStateTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private val typed = MemoForm(
        recipient = "السيد الأستاذ الدكتور",
        organization = "كلية الحقوق",
        senderName = "يوسف حسن",
        capacity = "طالب",
        facts = "الوقائع كما كتبها المستخدم بالصوت",
        articles = "المادة ٣",
        datePrefix = "في",
        date = "12/12/2026"
    )

    /** القالب بيتقرا بره الخيط الرئيسي، فبنستنى مع تدوير الخيط الرئيسي. / The template is read off the main thread; wait while idling it. */
    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun theTextSurvivesTheScreenBeingRebuilt() {
        val intent = MemoEditorActivity.intent(ctx, "univ_exam_grievance")
        val controller = Robolectric.buildActivity(MemoEditorActivity::class.java, intent).setup()
        settle(2000)
        controller.get().editForTest(typed)
        settle(200)

        // إعادة الشاشة زي تغيير الثيم أو حجم الخط أو الـrotation: نفس النشاط بيتبني من جديد.
        // Rebuilding the screen like a theme or text-size change or a rotation: the activity is
        // created again from its saved state.
        controller.configurationChange()
        settle(2000)

        assertEquals(typed.facts, controller.get().formNow.facts)
        assertEquals(typed.recipient, controller.get().formNow.recipient)
        assertEquals(typed.date, controller.get().formNow.date)
    }

    @Test fun theTextSurvivesTheProcessBeingKilled() {
        // موت العملية: الحالة المحفوظة بتتفك وتتحط في ViewModel جديد، زي ما النظام بيعمل.
        // A process death: the saved state is read back into a new ViewModel, the way the system does it.
        val handle = SavedStateHandle()
        val first = MemoEditorViewModel(handle)
        first.startWith(MemoForm(recipient = "افتراضي"))
        first.setForm(typed)

        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        val second = MemoEditorViewModel(restoredHandle)

        assertEquals(typed.facts, second.form.value.facts)
        assertEquals(typed.articles, second.form.value.articles)
        assertEquals(typed.organization, second.form.value.organization)
    }

    @Test fun theDefaultsNeverOverwriteWhatWasTyped() {
        val vm = MemoEditorViewModel(SavedStateHandle())
        vm.startWith(MemoForm(recipient = "افتراضي"))
        vm.setForm(typed)

        // الشاشة اتعادت فبتحسب الافتراضي من جديد؛ لازم مايمسحش اللي اتكتب.
        // The screen was rebuilt so it works out the default again; it must not wipe what was typed.
        vm.startWith(MemoForm(recipient = "افتراضي تاني"))

        assertEquals(typed.recipient, vm.form.value.recipient)
        assertEquals(typed.facts, vm.form.value.facts)
    }
}
