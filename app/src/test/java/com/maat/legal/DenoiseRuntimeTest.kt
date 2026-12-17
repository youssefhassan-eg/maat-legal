package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ملكية التنقية: العملية بتعيش في [DenoiseRuntime] مش في الشاشة، فالشاشة اللي بتتعاد بتاخد نتيجتها.
 *
 * قبل كده DenoisePass كان بيتعمل جوه RecorderActivity.onCreate: إعادة الشاشة كانت بتسيب العملية
 * شغالة على خيطها لوحدها، والنسخة الجديدة مش شايفة حاجة، وردود النسخة القديمة بتروح على نشاط ميت.
 * التستات دي بتثبت الحاجتين اللي بيمنعوا ده: الردود بتتنقل للشاشة الجديدة، وonDestroy بتاع الشاشة
 * القديمة ما بيشيلش ردود الجديدة.
 *
 * Ownership of the denoise pass: it lives in [DenoiseRuntime] rather than the screen, so a rebuilt
 * screen gets its result.
 *
 * The pass used to be made inside RecorderActivity.onCreate: a rebuild left it running on its own
 * thread with the new screen blind to it, and the old screen's answers landed on a dead activity.
 * These tests prove the two things that stop that: the answers move to the new screen, and the old
 * screen's onDestroy does not clear the new screen's answers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DenoiseRuntimeTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** محرك بطيء بإيد الاختبار: بيقف في النص لحد ما التست يسيبه، فالانتقال بيحصل والعملية شغالة. */
    /** An engine the test holds: it stops halfway until the test lets go, so the hand-over happens mid-pass. */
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
            release.await(10, TimeUnit.SECONDS)
            beat()
            progress(100)
            output.writeBytes(byteArrayOf(1, 2, 3, 4))
            return null
        }
    }

    /** شاشة في الاختبار: بتسجل اللي وصلها. / A screen in the test: it records what reached it. */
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
        raw = File.createTempFile("rec", ".m4a").also { it.writeBytes(ByteArray(64)) }
    }

    @After fun tearDown() {
        engine.release.countDown()
        DenoiseRuntime.resetForTest()
    }

    @Test fun aRebuiltScreenGetsTheResultOfThePassItStarted() {
        val oldScreen = Screen()
        DenoiseRuntime.attach("old", oldScreen)

        assertEquals("the pass starts on the request", DenoiseOutcome.STARTED, DenoiseRuntime.run(ctx, raw))
        assertTrue("the pass reached its first step", engine.started.await(10, TimeUnit.SECONDS))
        assertTrue("the old screen was told it is running", oldScreen.progress.contains(0))

        // إعادة الشاشة في نص التنقية: الجديدة بتاخد المكان، والقديمة بتسيبه بعديها زي ما بيحصل في التدوير.
        // The screen is rebuilt mid-pass: the new one takes the place, and the old one lets go after it,
        // the way a rotation really happens.
        val newScreen = Screen()
        DenoiseRuntime.attach("new", newScreen)
        DenoiseRuntime.detach("old")

        val running = newScreen.attached.lastOrNull()
        assertNotNull("the new screen was handed the running pass", running)
        assertTrue("it was told the pass is running", running!!.running)
        assertEquals("and which recording it is on", raw.absolutePath, running.rawPath)

        engine.release.countDown()
        assertTrue("the new screen got the finished answer", newScreen.done.await(10, TimeUnit.SECONDS))
        assertNotNull("with the cleaned file", newScreen.clean)
        assertTrue("the cleaned file is there", newScreen.clean!!.exists())
        assertFalse("the old screen was not told about the end", oldScreen.finishedSeen)

        val after = DenoiseRuntime.state.value
        assertFalse("the state is not running any more", after.running)
        assertEquals("the state carries the cleaned file", newScreen.clean!!.absolutePath, after.cleanPath)
    }

    @Test fun theOldScreensDestroyDoesNotTakeTheNewScreensAnswers() {
        val oldScreen = Screen()
        val newScreen = Screen()
        DenoiseRuntime.attach("old", oldScreen)
        // في التدوير، onCreate بتاعة الجديدة بتسبق onDestroy بتاعة القديمة.
        // On a rotation the new screen's onCreate runs before the old screen's onDestroy.
        DenoiseRuntime.attach("new", newScreen)
        DenoiseRuntime.detach("old")

        assertEquals(DenoiseOutcome.STARTED, DenoiseRuntime.run(ctx, raw))
        assertTrue("the pass started", engine.started.await(10, TimeUnit.SECONDS))
        engine.release.countDown()
        assertTrue("the new screen still got the answer", newScreen.done.await(10, TimeUnit.SECONDS))
        assertTrue("the old screen was told nothing", oldScreen.progress.isEmpty() && !oldScreen.finishedSeen)
    }

    @Test fun aScreenThatOpensAfterThePassFinishedIsToldOnce() {
        val first = Screen()
        DenoiseRuntime.attach("first", first)
        DenoiseRuntime.run(ctx, raw)
        assertTrue("the pass started", engine.started.await(10, TimeUnit.SECONDS))
        engine.release.countDown()
        assertTrue("the first screen got the answer", first.done.await(10, TimeUnit.SECONDS))

        // الشاشة اللي تفتح بعد كده بتاخد الخبر مرة واحدة، واللي بعدها مابتاخدهوش تاني.
        //
        // الخبر بيوصلها في onAttach ومعاه finished، مش في onDone: الشاشة اللي بتفتح بعد ما العملية
        // خلصت مابتحضرش لحظة الخلاص، فالحالة اللي بتاخدها لحظة الفتح هي اللي بتقولها — وده اللي
        // RecorderActivity بيعمل عليه (onAttach بيقرا finished ويقول السطر ويرسم القايمة من جديد).
        // وonDone بتتبعت للشاشة الماسكة المكان في لحظة الخلاص بس، فمابتناداش هنا تاني: لو اتنادت
        // كان السطر بيتقال مرتين لنفس الشاشة.
        //
        // A screen that opens after that is told once, and the one after it is not told again.
        //
        // The news reaches it in onAttach with finished set, not in onDone: a screen that opens after
        // the pass ended was not there at the moment it ended, so the state it is handed on open is
        // what tells it — which is what RecorderActivity reads (onAttach checks finished, says the
        // line and redraws the list). onDone goes to the screen holding the place at the moment the
        // pass ends only, so it is not called here again: calling it would say the line twice on the
        // same screen.
        val second = Screen()
        DenoiseRuntime.attach("second", second)
        val news = second.attached.lastOrNull()
        assertNotNull("the news reached the screen that found it unsaid", news)
        assertTrue("and it is the finished news", news!!.finished)
        assertEquals("about the recording that was cleaned", raw.absolutePath, news.rawPath)
        assertNotNull("with the cleaned file", news.cleanPath)
        assertFalse("and not through onDone, which the pass already sent to the screen that was open", second.finishedSeen)

        val third = Screen()
        DenoiseRuntime.attach("third", third)
        assertFalse("the news is not repeated for every screen", third.attached.last().finished)
        assertFalse("and nothing is running", third.attached.last().running)
    }

    @Test fun onePassAtATimeAndNoSilentDuplicate() {
        val screen = Screen()
        DenoiseRuntime.attach("screen", screen)
        assertEquals(DenoiseOutcome.STARTED, DenoiseRuntime.run(ctx, raw))
        assertTrue("the pass started", engine.started.await(10, TimeUnit.SECONDS))

        // نفس التسجيل تاني: إجابة واضحة، مش عملية تانية ولا سكوت.
        // The same recording again: a clear answer, not a second pass and not silence.
        assertEquals(DenoiseOutcome.DUPLICATE, DenoiseRuntime.run(ctx, raw))
        engine.release.countDown()
        assertTrue(screen.done.await(10, TimeUnit.SECONDS))
    }
}
