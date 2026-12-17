package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.record.DenoiseEngine
import com.maat.legal.record.DenoiseOutcome
import com.maat.legal.record.DenoisePass
import com.maat.legal.record.DenoiseRuntime
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * أول اختبار على جهاز حقيقي: إعادة بناء الشاشة في نص التنقية، والنتيجة بتوصل للشاشة الجديدة.
 *
 * الاختبار بيشتغل على التليفون أو المحاكي بخيوط حقيقية، وبيقيس اللي الشاشة بتعمله بالظبط: الشاشة
 * القديمة بتبدأ التنقية وتسيبه في نصها، والشاشة الجديدة بتاخد المكان، والقديمة بتقفل بعدها زي ما
 * بيحصل في التدوير. العملية نفسها بمحرك بديل، فمفيش موديل ولا كوديك ولا ملف صوت حقيقي محتاج.
 *
 * The first test on a real device: the screen is rebuilt in the middle of the denoise pass, and the
 * result reaches the new screen.
 *
 * It runs on a phone or an emulator with real threads, and measures exactly what the screen does: the
 * old screen starts the pass and leaves it halfway, the new screen takes the place, and the old one
 * closes after it the way a rotation happens. The pass itself uses a stand-in engine, so no model, no
 * codec and no real audio file are needed.
 */
@RunWith(AndroidJUnit4::class)
class DenoiseRecreateOnDeviceTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    /** محرك بيقف في النص لحد ما الاختبار يسيبه. / An engine that stops halfway until the test lets go. */
    private class HeldEngine : DenoiseEngine {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)

        override fun process(
            raw: File,
            output: File,
            attenuationLimitDb: Float,
            progress: (Int) -> Unit,
            beat: () -> Unit
        ): String? {
            progress(0)
            started.countDown()
            release.await(20, TimeUnit.SECONDS)
            beat()
            progress(100)
            output.writeBytes(byteArrayOf(1, 2, 3, 4))
            return null
        }
    }

    private class Screen : DenoiseRuntime.Listener {
        val attached = CopyOnWriteArrayList<DenoiseRuntime.State>()
        val progress = CopyOnWriteArrayList<Int>()
        val done = CountDownLatch(1)
        @Volatile var clean: File? = null
        @Volatile var finishedSeen = false

        override fun onAttach(state: DenoiseRuntime.State) { attached += state }
        override fun onProgress(raw: File, percent: Int) { progress += percent }
        override fun onDone(raw: File, clean: File?) {
            this.clean = clean
            finishedSeen = true
            done.countDown()
        }
    }

    private lateinit var raw: File
    private lateinit var engine: HeldEngine

    @Before fun setUp() {
        DenoiseRuntime.resetForTest()
        engine = HeldEngine()
        DenoiseRuntime.installForTest(DenoisePass(ctx, engine))
        raw = File.createTempFile("rec", ".m4a", ctx.cacheDir).also { it.writeBytes(ByteArray(64)) }
    }

    @After fun tearDown() {
        engine.release.countDown()
        raw.delete()
        DenoiseRuntime.resetForTest()
    }

    @Test fun theResultReachesTheScreenThatWasRebuiltMidPass() {
        val oldScreen = Screen()
        DenoiseRuntime.attach("old", oldScreen)
        assertEquals(DenoiseOutcome.STARTED, DenoiseRuntime.run(ctx, raw))
        assertTrue("the pass reached its first step", engine.started.await(20, TimeUnit.SECONDS))

        // إعادة بناء الشاشة في نص التنقية على الجهاز.
        // The screen is rebuilt in the middle of the pass on the device.
        val newScreen = Screen()
        DenoiseRuntime.attach("new", newScreen)
        DenoiseRuntime.detach("old")

        val running = newScreen.attached.lastOrNull()
        assertNotNull("the new screen was handed the running pass", running)
        assertTrue("it was told the pass is running", running!!.running)
        assertEquals("and which recording it is on", raw.absolutePath, running.rawPath)

        engine.release.countDown()
        assertTrue("the new screen got the finished answer", newScreen.done.await(20, TimeUnit.SECONDS))
        assertNotNull("with the cleaned file", newScreen.clean)
        assertTrue("the cleaned file is on the device", newScreen.clean!!.exists())
        assertFalse("the old screen was told nothing", oldScreen.finishedSeen)
        assertEquals(
            "the state carries the cleaned file",
            newScreen.clean!!.absolutePath,
            DenoiseRuntime.state.value.cleanPath
        )
    }
}
