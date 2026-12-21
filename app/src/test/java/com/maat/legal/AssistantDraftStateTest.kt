package com.maat.legal

import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.AssistantActivity
import com.maat.legal.ui.AssistantDraftViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * سؤال المساعد بيفضل موجود لما الشاشة تتعاد (rotation أو إعادة بناء بعد تغيير الثيم) ولما النظام يقتل
 * العملية ويرجّعها. اللي بيكتب سؤاله بالصوت بياخد وقت، وضياعه معناه يعيده من الأول.
 *
 * The assistant question stays when the screen is rebuilt (a rotation, or a rebuild after a theme
 * change) and when the system kills the process and restores it. Somebody dictating a question takes
 * a while, and losing it means starting over.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AssistantDraftStateTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private val typed = "إيه ميعاد الطعن في الحكم الصادر من محكمة الجنايات، وإيه المادة اللي بتنظمه؟"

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

    @Test fun theQuestionSurvivesTheScreenBeingRebuilt() {
        val controller = Robolectric.buildActivity(AssistantActivity::class.java).setup()
        settle(300)
        controller.get().actions.onQuestionChange(typed)
        settle(100)

        // إعادة الشاشة زي تغيير الثيم أو حجم الخط أو الـrotation.
        // Rebuilding the screen like a theme or text-size change or a rotation.
        controller.configurationChange()
        settle(300)

        assertEquals(typed, controller.get().uiState.question)
    }

    @Test fun theQuestionSurvivesTheProcessBeingKilled() {
        // موت العملية: الحالة المحفوظة بتتفك في ViewModel جديد، زي ما النظام بيعمل.
        // A process death: the saved state is read back into a new ViewModel, the way the system does it.
        val handle = SavedStateHandle()
        AssistantDraftViewModel(handle).setQuestion(typed)

        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        val restored = AssistantDraftViewModel(restoredHandle)

        assertEquals(typed, restored.question)
    }

    @Test fun anEmptyDraftIsEmptyNotMissing() {
        // مفيش سؤال محفوظ: الشاشة بتفتح بخانة فاضية، مش بانهيار.
        // No saved question: the screen opens with an empty field, not a crash.
        val vm = AssistantDraftViewModel(SavedStateHandle())
        assertEquals("", vm.question)
    }
}
