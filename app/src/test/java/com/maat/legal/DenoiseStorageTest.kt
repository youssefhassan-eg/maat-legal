package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.record.AudioCodec
import com.maat.legal.record.DenoiseEngine
import com.maat.legal.record.DenoiseOutcome
import com.maat.legal.record.DenoisePass
import com.maat.legal.record.RecordingStore
import com.maat.legal.record.passError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/**
 * تنقية الصوت ما بتكتبش صوت خام في الكاش.
 *
 * The denoise pass writes no raw audio into the cache.
 *
 * كان المسار بيفك التسجيل في ملف PCM (٨٦ ميجا لتسجيل ربع ساعة) وبيعيد كتابة الناتج في ملف تاني
 * بنفس الحجم، يعني ١٧٢٫٨ ميجا في الكاش في عملية واحدة.
 *
 * The path used to decode the recording into a PCM file (86 MB for fifteen minutes) and write the
 * result to a second file of the same size: 172.8 MB of cache in one pass.
 *
 * الكوديك نفسه مش بيشتغل جوه Robolectric، فالاختبار هنا بيشتغل على حاجتين: محرك بديل بيتأكد إن
 * العملية وصلت لشغل الصوت فعلًا والكاش ما اتلمسش وهي شغالة، وفحص على الكود نفسه إن الطريقة القديمة
 * (ملفات PCM في الكاش) ما رجعتش. لو رجعت، الفحص ده هو اللي بيسقط.
 *
 * The codec itself does not run inside Robolectric, so this test covers two things: a stand-in engine
 * that proves the pass really reached the audio work and that the cache was untouched while it ran,
 * and a check on the code itself that the old way (PCM files in the cache) has not come back. If it
 * does come back, that check is what fails.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DenoiseStorageTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** محرك بيسجّل إنه اتنادى، وبيصوّر الكاش وهو جوّه الشغل. */
    /** An engine that records that it was called, and takes a picture of the cache while it works. */
    private class WatchingEngine(private val cache: File) : DenoiseEngine {
        val called = CopyOnWriteArrayList<File>()
        @Volatile var cacheWhileWorking: Set<String> = emptySet()

        override fun process(
            raw: File,
            output: File,
            attenuationLimitDb: Float,
            progress: (Int) -> Unit,
            beat: () -> Unit
        ): String? {
            called.add(raw)
            cacheWhileWorking = cache.listFiles().orEmpty().map { it.name }.toSet()
            progress(0)
            output.writeBytes(byteArrayOf(1, 2, 3))
            progress(100)
            return null
        }
    }

    private fun cacheNames(): Set<String> = ctx.cacheDir.listFiles().orEmpty().map { it.name }.toSet()

    private fun recordingDir(): File = RecordingStore.dir(ctx).apply {
        listFiles()?.forEach { it.delete() }
    }

    /**
     * العملية بتبدأ فعلًا، وشغل الصوت بيتنادى، والكاش ما بيتكتبش فيه حاجة — لا ٨٦ ميجا دخل ولا
     * ٨٦ ميجا خرج — والنسخة المنقّاة بتوصل باسمها النهائي.
     *
     * The pass really starts, the audio work is called, nothing is written into the cache (neither the
     * 86 MB in nor the 86 MB out), and the cleaned copy arrives under its final name.
     */
    @Test fun thePassReachesTheAudioWorkAndLeavesTheCacheUntouched() {
        val before = cacheNames()
        val engine = WatchingEngine(ctx.cacheDir)
        val pass = DenoisePass(ctx, engine)
        val raw = File(recordingDir(), "rec_1000_600.m4a").apply { writeBytes(ByteArray(64)) }
        val done = CountDownLatch(1)
        var result: File? = null

        assertEquals(
            "the pass starts",
            DenoiseOutcome.STARTED,
            pass.run(raw, 0f, { }, { f -> result = f; done.countDown() })
        )
        assertTrue("the pass must end with an answer", done.await(30, TimeUnit.SECONDS))
        assertEquals("the pass really reached the audio work", listOf(raw), engine.called)
        assertNull("the pass did not fail on a missing model: " + pass.lastError, pass.lastError)
        assertEquals("nothing appeared in the cache while the pass ran", before, engine.cacheWhileWorking)
        assertEquals("and nothing is left in the cache afterwards", before, cacheNames())
        assertEquals(
            "the cleaned copy has its final name",
            File(raw.parentFile, "rec_1000_600_clean.m4a"),
            result
        )
        assertTrue("the cleaned copy exists", result?.exists() == true)
        assertTrue(
            "no raw PCM and no half-written copy anywhere",
            recordingDir().listFiles().orEmpty().none { it.name.endsWith(".pcm") || it.name.endsWith(".part") }
        )
    }

    /** عملية كتبت صفر عيّنات فشل، مش ملف فاضي بيتقال عليه «خلصت». */
    /** A pass that wrote no samples is a failure, not an empty file the app calls "done". */
    @Test fun aPassThatWroteNoSamplesIsAFailure() {
        assertEquals("nothing decoded at all", "DECODE_FAILED", passError(0L, 0L))
        assertEquals("decoded, but the model produced nothing", "NO_AUDIO", passError(48_000L, 0L))
        assertNull("decoded and written is a finished pass", passError(48_000L, 48_000L))
    }

    /**
     * وحراسة للمستقبل: مفيش سطر في مسار الصوت بيرجّع ملف PCM أو الكاش. التسجيل الخام اللي على الجهاز
     * هو التسجيل نفسه (m4a)، وده مش بيتلمس.
     *
     * And a guard for the future: no line in the audio path brings a PCM file or the cache back. The
     * raw recording on the device is the m4a itself, and that one is never touched.
     */
    @Test fun nothingInTheAudioPathCanPutRawPcmOnDisk() {
        val dir = listOf(File("src/main/java/com/maat/legal/record"), File("app/src/main/java/com/maat/legal/record"))
            .first { it.isDirectory }
        val offenders = dir.listFiles().orEmpty()
            .filter { it.name.endsWith(".kt") }
            .filter { it.readText().contains(".pcm") || it.readText().contains("cacheDir") }
            .map { it.name }
        assertTrue("a raw PCM file or the cache is back in the denoise path: $offenders", offenders.isEmpty())

        // والأربع دوال اللي كانت بتكتب الملفين الخام ما رجعوش بالاسم كمان.
        // And the four functions that wrote the two raw files are not back by name either.
        val methods = AudioCodec::class.java.methods.map { it.name }.toSet()
        for (gone in listOf("decodeToPcm", "encodePcm", "openPcm", "writePcm", "readFrames")) {
            assertFalse("$gone is back: it wrote raw PCM to the cache", methods.contains(gone))
        }
        val nested = AudioCodec::class.java.declaredClasses.map { it.simpleName }.toSet()
        assertTrue("the streaming reader is gone: $nested", nested.contains("Reader"))
        assertTrue("the streaming writer is gone: $nested", nested.contains("Writer"))
    }
}
