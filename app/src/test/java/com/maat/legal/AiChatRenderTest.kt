package com.maat.legal

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import com.maat.legal.ai.AiTurn
import com.maat.legal.ui.compose.AiChatActions
import com.maat.legal.ui.compose.AiChatScreen
import com.maat.legal.ui.compose.AiChatUiState
import com.maat.legal.ui.compose.MaatTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * رسم شاشة المساعد بالعين: محادثة فيها سؤال وجواب، وحالة «بفكر…»، وحالة الحد اليومي. الصور بتتكتب
 * في /tmp زي باقي صور الرسم، فالـworkflow بيرفعها في نفس الـartifact (theme-screenshots).
 * مفيش أي نداء شبكة هنا: الحالة بتتبني بالإيد والشاشة بتترسم لوحدها.
 *
 * The assistant screen drawn for the eye: a conversation with a question and an answer, the
 * "thinking…" state, and the daily-limit state. The pictures are written to /tmp like the other render
 * shots, so the workflow uploads them in the same artifact (theme-screenshots). No network call here:
 * the state is built by hand and the screen draws itself.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AiChatRenderTest {

    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(30)
        }
    }

    /** بيرسم الشاشة على صورة ١٠٨٠×٢٤٠٠ ويحفظها في /tmp. / Draws the screen to a 1080×2400 picture in /tmp. */
    private fun shot(activity: ComponentActivity, name: String): Bitmap {
        val decor = activity.window.decorView
        val w = 1080
        val h = 2400
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        java.io.FileOutputStream("/tmp/$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun state(activity: ComponentActivity): AiChatUiState = AiChatUiState(
        banner = activity.getString(R.string.ai_banner),
        intro = activity.getString(R.string.ai_intro),
        hint = activity.getString(R.string.ai_hint),
        micLabel = activity.getString(R.string.ai_mic),
        sendLabel = activity.getString(R.string.ai_send),
        clearLabel = activity.getString(R.string.ai_clear),
        thinkingLine = activity.getString(R.string.ai_thinking),
        emptyLine = activity.getString(R.string.ai_empty),
        limitLine = activity.getString(R.string.ai_limit_done)
    )

    private val noActions = object : AiChatActions {
        override fun onInputChange(text: String) {}
        override fun onSend() {}
        override fun onClear() {}
        override fun onMic() {}
    }

    /** بيبني شاشة فاضية بحالة معيّنة، وبيرسمها، وبيرجّع الصورة. / Builds a screen on a given state, draws it, returns the picture. */
    private fun render(name: String, configure: (AiChatUiState) -> Unit): Bitmap {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val st = state(activity)
        configure(st)
        activity.setContentView(ComposeView(activity).apply {
            setContent { MaatTheme { AiChatScreen(st, noActions) } }
        })
        settle(1500)
        return shot(activity, name)
    }

    /** الصورة مش فاضية: فيه بكسلات مختلفة عن الخلفية، يعني الشاشة اترسمت فعلًا. */
    /** The picture is not blank: some pixels differ from the background, so the screen really drew. */
    private fun assertDrawn(bmp: Bitmap, name: String) {
        val first = bmp.getPixel(4, bmp.height - 4)
        var different = 0
        var y = 40
        while (y < bmp.height - 40) {
            var x = 40
            while (x < bmp.width - 40) {
                if (bmp.getPixel(x, y) != first) different++
                x += 37
            }
            y += 37
        }
        assertTrue("$name drew something", different > 50)
    }

    @Test fun aConversationWithAQuestionAndAnAnswer() {
        val bmp = render("ai_chat_conversation") { st ->
            st.turns = listOf(
                AiTurn(fromUser = true, text = "إيه اللي بتنص عليه المادة ١ من قانون المحاماة؟"),
                AiTurn(fromUser = false, text = "قانون المحاماة — المادة ١: المحاماة مهنة حرة تشارك السلطة القضائية في تحقيق العدالة.")
            )
            st.status = "المصادر: قانون المحاماة — المادة 1"
        }
        assertDrawn(bmp, "ai_chat_conversation")
    }

    @Test fun theThinkingState() {
        val bmp = render("ai_chat_busy") { st ->
            st.turns = listOf(AiTurn(fromUser = true, text = "إيه شروط القبض على المتهم؟"))
            st.busy = true
        }
        assertDrawn(bmp, "ai_chat_busy")
    }

    @Test fun theDailyLimitState() {
        val bmp = render("ai_chat_limit") { st ->
            st.turns = listOf(
                AiTurn(fromUser = true, text = "إيه مدة الاستئناف؟"),
                AiTurn(fromUser = false, text = "قانون المرافعات — المادة ٢٢٧: ميعاد الاستئناف أربعون يومًا.")
            )
            st.status = st.limitLine
        }
        assertDrawn(bmp, "ai_chat_limit")
    }
}
