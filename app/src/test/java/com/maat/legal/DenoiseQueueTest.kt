package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.record.DenoiseEngine
import com.maat.legal.record.DenoiseJob
import com.maat.legal.record.DenoiseOutcome
import com.maat.legal.record.DenoisePass
import com.maat.legal.record.DenoiseQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * تسجيل تاني بيوصل والتنقية شغالة على الأول: بيستنى دوره وبيتنقّى لوحده، ومحدش بيرجع بصمت.
 *
 * A second recording arrives while the first is still being cleaned: it waits its turn and is then
 * cleaned by itself, and nothing comes back silently.
 *
 * كان النداء التاني بيرجع من غير ما يعمل حاجة، فالتسجيل التاني ما كانش بيتنقّى خالص ومحدش كان بيقول
 * للمستخدم حاجة.
 *
 * The second request used to come back without doing anything, so the second recording was never
 * cleaned and the user was never told.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DenoiseQueueTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /**
     * محرك بطيء: بيسجّل التسجيل اللي وصله، وبيقفل الباب لحد ما الاختبار يفتحه. ده اللي بيخلي
     * «التنقية شغالة» حالة حقيقية في الاختبار مش لحظة عابرة.
     *
     * A slow engine: it records which recording reached it and holds the door until the test opens it.
     * That is what makes "a pass is running" a real state in the test and not a passing moment.
     */
    private class SlowEngine(private val gate: CountDownLatch) : DenoiseEngine {
        val cleaned = CopyOnWriteArrayList<File>()
        val entered = CountDownLatch(1)

        override fun process(
            raw: File,
            target: File,
            attenuationLimitDb: Float,
            progress: (Int) -> Unit,
            beat: () -> Unit
        ): String? {
            cleaned.add(raw)
            entered.countDown()
            progress(0)
            gate.await(20, TimeUnit.SECONDS)
            progress(100)
            target.writeBytes(byteArrayOf(1, 2, 3))
            return null
        }
    }

    private fun recording(name: String): File =
        File(File(ctx.cacheDir, "denoise-queue-test").apply { mkdirs() }, name).apply { writeBytes(ByteArray(32)) }

    /**
     * الحالة اللي الدكتور طلبها بالنص: تسجيل تاني أثناء التنقية. لازم يستنى دوره، وبعدين يتنقّى فعلًا،
     * ومحدش يتقال له إنه خلص قبل ما يجي دوره.
     *
     * The case the doctor asked for by name: a second recording while cleaning is running. It must
     * wait its turn, then really be cleaned, and nothing may be reported finished before its turn.
     */
    @Test fun aSecondRecordingWhileTheFirstIsCleaningWaitsItsTurnAndIsThenCleaned() {
        val gate = CountDownLatch(1)
        val engine = SlowEngine(gate)
        val pass = DenoisePass(ctx, engine)
        val first = recording("rec_1000_600.m4a")
        val second = recording("rec_2000_600.m4a")
        val firstDone = CountDownLatch(1)
        val secondDone = CountDownLatch(1)
        var firstResult: File? = null
        var secondResult: File? = null
        // هل الطابور بيقول «شغال» في اللحظة اللي بيسلّم فيها آخر إجابة؟ المفروض لأ.
        // Whether the queue says "running" at the instant it hands over the last answer. It must not.
        val runningWhenSecondAnswered = AtomicBoolean(false)

        assertEquals(
            "the first request starts",
            DenoiseOutcome.STARTED,
            pass.run(first, 0f, { }, { f -> firstResult = f; firstDone.countDown() })
        )
        assertTrue("the first pass really started", engine.entered.await(10, TimeUnit.SECONDS))
        assertEquals(
            "the second recording waits its turn instead of coming back silently",
            DenoiseOutcome.QUEUED,
            pass.run(second, 0f, { }, { f ->
                secondResult = f
                runningWhenSecondAnswered.set(pass.isRunning())
                secondDone.countDown()
            })
        )
        assertEquals("nothing is reported finished before the first one ends", 1L, secondDone.count)

        gate.countDown()
        assertTrue("the first recording is answered", firstDone.await(20, TimeUnit.SECONDS))
        assertTrue("the second recording is cleaned after it, by itself", secondDone.await(20, TimeUnit.SECONDS))
        assertEquals(
            "both recordings were cleaned, in the order they were asked for",
            listOf(first.name, second.name),
            engine.cleaned.map { it.name }
        )
        assertNotNull("the first recording has a cleaned copy", firstResult)
        assertNotNull("the second recording has a cleaned copy", secondResult)
        assertEquals(
            "the cleaned copy belongs to the second recording",
            File(first.parentFile, "rec_2000_600_clean.m4a"),
            secondResult
        )
        assertFalse(
            "the pass is idle at the instant it answers the last recording",
            runningWhenSecondAnswered.get()
        )
        assertFalse("the pass is idle again", pass.isRunning())
    }

    /** طلبين لنفس التسجيل ما بيعملوش شغل مكرر: واحد بيتنقّى والتاني بيترفض صراحةً. */
    /** Two requests for the same recording do not do the work twice: one runs and the other is told so. */
    @Test fun theSameRecordingIsNeverQueuedTwice() {
        val queue = DenoiseQueue()
        val a = DenoiseJob(recording("rec_3000_600.m4a"), 0f, { }, { })
        assertEquals(DenoiseOutcome.STARTED, queue.submit(a).outcome)
        assertEquals(
            "the same file while it waits is a duplicate, not a second job",
            DenoiseOutcome.DUPLICATE,
            queue.submit(DenoiseJob(a.raw, 0f, { }, { })).outcome
        )
        assertEquals("the worker takes the recording", a, queue.next(queue.generation))
        assertEquals(
            "and it is still a duplicate while it is being cleaned",
            DenoiseOutcome.DUPLICATE,
            queue.submit(DenoiseJob(a.raw, 0f, { }, { })).outcome
        )
        assertNull(queue.next(queue.generation))
        assertFalse(queue.isRunning())
    }

    /**
     * الـworker اللي بيتساب (علّق أكتر من الدقيقة) لازم يسلّم كل اللي مستني إجابة، وإلا الطابور كله
     * كان هيسكت للأبد — نفس العطل اللي بنصلحه بس بشكل أوسع.
     *
     * A worker that is given up on (silent for over a minute) must hand back every recording that is
     * waiting for an answer, or the whole queue would go quiet forever: the same fault, only wider.
     */
    @Test fun everyRecordingInTheQueueIsAnsweredWhenTheWorkerIsGivenUpOn() {
        val queue = DenoiseQueue()
        queue.submit(DenoiseJob(recording("rec_4000_600.m4a"), 0f, { }, { }))
        queue.submit(DenoiseJob(recording("rec_5000_600.m4a"), 0f, { }, { }))
        queue.submit(DenoiseJob(recording("rec_6000_600.m4a"), 0f, { }, { }))
        val generation = queue.generation
        assertEquals("one running and two waiting are all owed an answer", 3, queue.abandon(generation).size)
        assertFalse(queue.isRunning())
        assertNull("the stuck worker is given no more work", queue.next(generation))
        assertEquals(
            "a new request opens a new worker",
            DenoiseOutcome.STARTED,
            queue.submit(DenoiseJob(recording("rec_7000_600.m4a"), 0f, { }, { })).outcome
        )
    }

    /**
     * الطلب اللي بيوصل بعد ما العملية خلصت بالظبط وقبل ما الـworker ياخد اللي بعده: بيتحط في الطابور
     * مش بيترفض كإنه «شغال بالفعل».
     *
     * A request that lands just after the pass answered and before the worker takes the next job is
     * queued, not turned away as "already being cleaned".
     */
    @Test fun aRequestRightAfterTheAnswerIsQueuedNotCalledADuplicate() {
        val queue = DenoiseQueue()
        val a = DenoiseJob(recording("rec_9000_600.m4a"), 0f, { }, { })
        queue.submit(a)
        assertEquals("the worker takes it", a, queue.next(queue.generation))
        assertEquals(
            "while it is being cleaned it is a duplicate",
            DenoiseOutcome.DUPLICATE,
            queue.submit(DenoiseJob(a.raw, 0f, { }, { })).outcome
        )
        queue.finished(a)
        assertEquals(
            "after it is answered the same recording can be asked for again",
            DenoiseOutcome.QUEUED,
            queue.submit(DenoiseJob(a.raw, 0f, { }, { })).outcome
        )
        assertEquals("and the worker still takes it", a.raw, queue.next(queue.generation)?.raw)
    }

    /** الإجابة بتيجي مرة واحدة بس، حتى لو الـworker المتعلّق وصل لآخره بعد ما اتساب. */
    /** The answer comes exactly once, even when the stuck worker reaches its own end after being given up on. */
    @Test fun aRequestIsAnsweredExactlyOnce() {
        val answers = AtomicInteger(0)
        val job = DenoiseJob(recording("rec_8000_600.m4a"), 0f, { }, { answers.incrementAndGet() })
        job.complete(null)
        job.complete(File(ctx.cacheDir, "rec_8000_600_clean.m4a"))
        assertEquals("one request, one answer", 1, answers.get())
    }
}
