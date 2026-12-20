package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.record.DenoiseEngine
import com.maat.legal.record.DenoiseOutcome
import com.maat.legal.record.DenoisePass
import com.maat.legal.record.RecordingStore
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * حارس: طلب التنقية بيرجع قبل ما الشغل يخلص، والشغل بيتعمل على خيط تاني.
 *
 * الشاشة بتنادي `DenoisePass.run` من خيط الواجهة، ولو النداء ده استنى التنقية يخلص كان التطبيق هيتجمّد
 * لتسجيل ربع ساعة. الحارس بيثبت **ترتيب الأحداث** مش زمن: المحرك بيمسك العملية مفتوحة على latch،
 * والتست بيتأكد إن النداء رجع والتنقية لسه ماخلصتش، وبعدها بس بيستنى إشارة دخول المحرك — فالترتيب
 * نفسه هو الدليل، ومفيش رقم زمني بيتأثر بضغط الـCI.
 *
 * A guard: asking for a cleaning returns before the work finishes, and the work runs on another thread.
 *
 * The screen calls `DenoisePass.run` on the UI thread, and if that call waited for the cleaning to
 * finish the app would freeze for a fifteen-minute recording. The guard proves the **order of events**,
 * not a duration: the engine holds the work open on a latch, the test checks that the call returned
 * while the cleaning had not finished, and only then waits for the engine's entry signal - the order is
 * the evidence, and no time figure is exposed to CI load.
 */
@RunWith(RobolectricTestRunner::class)
// targetSdk في البيان ٣٦، وأقصى إصدار بيدعمه الروبوليكتريك اللي عندنا ٣٥، فالتست بيثبّت ٣٤ زي باقي
// تستات الريبو.
// The manifest targetSdk is 36 and the Robolectric we ship supports up to 35, so the test pins 34 like
// the rest of the repo.
@Config(sdk = [34])
class DenoiseDoesNotBlockItsCallerTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** المحرك دخل `process` فعلًا. / The engine really entered `process`. */
    private val entered = CountDownLatch(1)

    /** المحرك خلّص (نجح أو فشل). / The engine finished, whether it worked or failed. */
    private val engineDone = CountDownLatch(1)

    /** التطبيق اتقال له إن العملية خلصت. / The app was told the pass finished. */
    private val answered = AtomicBoolean(false)

    /** بيسمح للشغل يخلص، أو بيفكّه لو التست فشل قبل كده. / Lets the work finish, or frees it on failure. */
    private val release = CountDownLatch(1)

    /** **كائن** الخيط اللي الشغل اتنفذ عليه، مش اسمه. / The **object** of the thread the work ran on. */
    private val workThread = AtomicReference<Thread?>(null)

    /** محرك بيمسك العملية مفتوحة لحد ما التست يسمح لها، فمفيش اعتماد على زمن. */
    /** An engine that holds the work open until the test allows it, so nothing depends on timing. */
    private val engine = object : DenoiseEngine {
        override fun process(
            raw: File,
            output: File,
            attenuationLimitDb: Float,
            progress: (Int) -> Unit,
            beat: () -> Unit
        ): String? {
            try {
                // الخيط بيتسجّل قبل الإشارة: أي قارئ بيستنى الإشارة بيلاقي الكائن مكتوب.
                // The thread is recorded before the signal: any reader that waits for the signal finds
                // the object already written.
                workThread.set(Thread.currentThread())
                entered.countDown()
                release.await(60, TimeUnit.SECONDS)
                output.writeBytes(byteArrayOf(1, 2, 3))
                return null
            } finally {
                engineDone.countDown()
            }
        }
    }

    /**
     * بيفك الـlatch في كل الحالات (نجاح أو فشل)، وبيستنى العامل يخلص بمهلة، فمفيش خيط بيفضل شغال بعد
     * التست ومفيش تسريب بين التستات.
     * Releases the latch in every case, success or failure, and waits for the worker to finish with a
     * timeout, so no thread keeps running after the test and nothing leaks into the next one.
     */
    @After fun letItFinish() {
        release.countDown()
        val finished = try {
            engineDone.await(10, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        // العامل بيفضل شغال لو المحرك ما خرجش: بنقولها صريحة بدل ما الخيط يسرّب للتست اللي بعده.
        // The worker is still running when the engine did not come out: say it plainly instead of
        // letting the thread leak into the next test.
        if (!finished) fail("عامل التنقية ماخلصش بعد فك الـlatch / the denoise worker did not finish after the latch was released")
        // join بمهلة: بيضمن إن الخيط خلص فعلًا قبل ما التست يخلص، ومن غير انتظار مفتوح.
        // A timed join: it makes sure the thread really ended before the test does, with no open wait.
        workThread.get()?.let { worker ->
            worker.join(10_000)
            if (worker.isAlive) fail("عامل التنقية لسه شغال / the denoise worker is still alive")
        }
    }

    /**
     * النداء بيرجع، والتنقية لسه ماخلصتش ومفيش إجابة وصلت، والشغل على كائن خيط تاني.
     * The call returns while the cleaning has not finished, no answer has arrived, and the work is on a
     * different Thread object.
     */
    // سقف التنفيذ: لو النداء اتعلّق (أو العامل مارجعش)، التست بيفشل بمهلة بدل ما يعلّق التشغيل كله.
    // Execution ceiling: if the call hangs (or the worker never returns), the test fails on a timeout
    // instead of holding the whole run.
    @Test(timeout = 60_000) fun askingForACleaningReturnsBeforeTheWorkFinishes() {
        val pass = DenoisePass(ctx, engine)
        val raw = File(RecordingStore.dir(ctx).apply { mkdirs() }, "rec_1_1.m4a")
        raw.writeBytes(byteArrayOf(1, 2, 3))
        val callerThread = Thread.currentThread()

        val outcome = pass.run(raw, 0f, {}, { answered.set(true) })

        // كل التأكيدات دي بعد الرجوع من النداء مباشرة، وقبل أي انتظار: ترتيب، مش زمن.
        // Every check here runs right after the call returns and before any wait: order, not duration.
        assertEquals("الطلب بدأ فورًا / the request started at once", DenoiseOutcome.STARTED, outcome)
        assertEquals(
            "النداء رجع والتنقية لسه ماخلصتش / the call returned while the cleaning had not finished",
            1L,
            engineDone.count
        )
        assertFalse("مفيش إجابة وصلت للشاشة عند الرجوع / no answer reached the screen on return", answered.get())

        // إشارة دخول المحرك بتتستنى بعد الرجوع عشان نعرف إن الشغل بدأ أصلًا وعلى أي خيط جرى. **مش** معناها
        // إن العامل بدأ بعد الرجوع: العامل ممكن يبدأ قبل ما `run` ترجع أو بعدها، والاتنين مقبولين. الضمان
        // الوحيد اللي بيتقاس هو إن النداء رجع والتنقية لسه ماخلصتش (فوق)، وإن الشغل على خيط تاني.
        // The engine's entry signal is awaited after the return only to learn that the work started at
        // all and which thread it ran on. It does **not** mean the worker started after the return: the
        // worker may start before `run` returns or after it, and both are fine. The only guarantee
        // measured here is that the call returned while the cleaning had not finished (above), and that
        // the work runs on another thread.
        assertTrue("المحرك دخل الشغل بعد الرجوع / the engine entered the work after the return", entered.await(60, TimeUnit.SECONDS))
        val work = workThread.get()
        assertNotNull("الشغل جرى على خيط / the work ran on a thread", work)
        assertNotSame("الشغل على كائن خيط تاني مش خيط النداء / the work runs on a different Thread object", callerThread, work)
    }
}
