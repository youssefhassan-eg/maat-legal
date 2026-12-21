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

    /**
     * بينتظر قراءة القالب على خيط تاني. الشاشة بتقرا القالب من جدول المذكرات، والاختبار ده مابيزرعش
     * الجدول، فالقراءة بترجع فاضي والشاشة بتقفل. الانتظار بيخلص في الحالتين: إما القالب وصل، أو
     * القراءة خلصت والشاشة قفلت. التأكيدات اللي بعده هي اللي بتحكم على النص، مش علم الشاشة.
     *
     * Waits for the template read on another thread. The screen reads the template from the memo table,
     * and this test does not seed that table, so the read comes back empty and the screen closes. The
     * wait ends either way: the template is in, or the read finished and the screen closed. The
     * assertions after it are what judge the text, not a screen flag.
     */
    private fun awaitTemplateRead(a: MemoEditorActivity) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!a.loaded && !a.isFinishing && System.currentTimeMillis() < deadline) {
            com.maat.legal.util.AppExecutors.drain(1_000)
            shadowOf(Looper.getMainLooper()).idle()
        }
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

    @Test fun theTextSurvivesTheScreenBeingRebuilt() {
        val intent = MemoEditorActivity.intent(ctx, "univ_exam_grievance")
        val controller = Robolectric.buildActivity(MemoEditorActivity::class.java, intent).setup()
        awaitTemplateRead(controller.get())
        controller.get().editForTest(typed)
        settle(200)

        // إعادة الشاشة زي تغيير الثيم أو حجم الخط أو الـrotation: نفس النشاط بيتبني من جديد.
        // Rebuilding the screen like a theme or text-size change or a rotation: the activity is
        // created again from its saved state.
        controller.configurationChange()
        awaitTemplateRead(controller.get())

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
