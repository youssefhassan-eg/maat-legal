package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.record.DenoisePass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * تنقية الصوت ما بتكتبش صوت خام في الكاش.
 *
 * The denoise pass writes no raw audio into the cache.
 *
 * كان المسار بيفك التسجيل في ملف PCM (٨٦ ميجا لتسجيل ربع ساعة) وبيعيد كتابة الناتج في ملف تاني
 * بنفس الحجم، يعني ١٧٢٫٨ ميجا في الكاش في أقل من ربع ساعة. دلوقتي التنقية بتقرا من التسجيل وتكتب في
 * الملف المضغوط على طول.
 *
 * The path used to decode the recording into a PCM file (86 MB for fifteen minutes) and write the
 * result to a second file of the same size: 172.8 MB of cache in one pass. Now the pass reads from
 * the recording and writes into the compressed file directly.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DenoiseStorageTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** التنقية بتخلص بإجابة، ومفيش ملف صوت خام بيكبر في الكاش — لا ٨٦ ميجا دخل ولا ٨٦ ميجا خرج. */
    /** The pass ends with an answer and no raw audio file grows in the cache, neither the 86 MB in nor the 86 MB out. */
    @Test fun aPassLeavesNoRawAudioFileInTheCache() {
        val before = ctx.cacheDir.listFiles().orEmpty().map { it.name }.toSet()
        val junk = File(ctx.cacheDir, "denoise_junk.m4a").apply { writeBytes(ByteArray(4096) { it.toByte() }) }
        val pass = DenoisePass(ctx)
        val done = CountDownLatch(1)
        pass.run(junk, 0f, { }, { done.countDown() })
        assertTrue("the pass must end with an answer", done.await(30, TimeUnit.SECONDS))
        val after = ctx.cacheDir.listFiles().orEmpty().map { it.name }.toSet()
        assertTrue("no raw PCM in the cache: $after", after.none { it.endsWith(".pcm") })
        assertEquals("the pass leaves nothing behind in the cache", before + junk.name, after)
        assertNotNull("a junk file cannot be decoded, and the pass says so", pass.lastError)
    }

    /**
     * وحراسة للمستقبل: مفيش سطر في مسار الصوت بيرجّع ملف PCM على القرص. التسجيل الخام اللي على الجهاز
     * هو التسجيل نفسه (m4a)، وده مش بيتلمس.
     *
     * And a guard for the future: no line in the audio path brings a PCM file back to disk. The raw
     * recording on the device is the m4a itself, and that one is never touched.
     */
    @Test fun noCodeWritesRawPcmToDiskAnyMore() {
        val dir = listOf(File("src/main/java/com/maat/legal/record"), File("app/src/main/java/com/maat/legal/record"))
            .first { it.isDirectory }
        val offenders = dir.listFiles().orEmpty()
            .filter { it.name.endsWith(".kt") }
            .filter { it.readText().contains(".pcm") }
            .map { it.name }
        assertTrue("a raw PCM file is back in the denoise path: $offenders", offenders.isEmpty())
    }
}
