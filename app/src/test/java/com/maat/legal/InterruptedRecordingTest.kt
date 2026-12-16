package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.record.RecordingStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * تسجيل اتقطع (التطبيق اتقفل أو العملية اتقتلت وهو بيسجل): الصوت موجود في ملف "_tmp"، ولازم ما يتمسحش
 * قبل ما يتعرض على المستخدم مرة واحدة، والافتراضي إنه يتحفظ لو محدش اختار.
 *
 * An interrupted recording (the app was closed or the process killed while recording): the audio sits
 * in a "_tmp" file, it must not be deleted before the user is shown it once, and the default is to
 * keep it when nobody chose.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class InterruptedRecordingTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val startedAt = 1_700_000_000_000L

    private fun tmpFile(): File {
        val f = RecordingStore.newFile(ctx, startedAt)
        f.writeBytes(ByteArray(2048))
        // عشر ثوانٍ من الصوت: آخر كتابة بعد البدء بعشرة ثوانٍ.
        // Ten seconds of audio: the last write is ten seconds after the start.
        f.setLastModified(startedAt + 10_000L)
        return f
    }

    @Test fun anInterruptedFileIsShownWithItsLength() {
        val f = tmpFile()
        val shown = RecordingStore.interrupted(ctx)

        assertEquals(1, shown.size)
        assertEquals(10, shown[0].seconds)
        assertNotNull(RecordingStore.startedAtOf(f))
    }

    @Test fun anUnofferedFileIsNeverPruned() {
        tmpFile()
        val removed = RecordingStore.pruneOrphans(ctx, now = startedAt + 10L * 60L * 60L * 1000L)

        assertEquals(0, removed)
        assertEquals(1, RecordingStore.interrupted(ctx).size)
    }

    @Test fun anOfferedFileNobodyChoseIsKeptNotDeleted() {
        tmpFile()
        val f = RecordingStore.interrupted(ctx)[0].file
        RecordingStore.markOffered(f)

        val removed = RecordingStore.pruneOrphans(ctx, now = startedAt + 10L * 60L * 60L * 1000L)

        assertEquals(0, removed)
        val saved = RecordingStore.list(ctx)
        assertEquals(1, saved.size)
        assertEquals(10, saved[0].seconds)
    }

    @Test fun theFourthInterruptedFileDeletesTheOldest() {
        val files = (0 until 4).map { i ->
            val f = RecordingStore.newFile(ctx, startedAt + i * 1000L)
            f.writeBytes(ByteArray(2048))
            f.setLastModified(startedAt + i * 1000L + 10_000L)
            f
        }

        val removed = RecordingStore.pruneOrphans(ctx, now = startedAt + 10L * 60L * 60L * 1000L)

        assertEquals(1, removed)
        assertFalse("الأقدم اتمسح / the oldest is gone", files[0].exists())
        assertTrue(
            "التلاتة الأحدث فضلوا / the newest three stay",
            files.drop(1).all { it.exists() }
        )
        assertEquals(3, RecordingStore.interrupted(ctx).size)
    }

    @Test fun anInterruptedFileOlderThanTheRetentionIsDeleted() {
        val f = tmpFile()

        val removed = RecordingStore.pruneOrphans(ctx, now = startedAt + RecordingStore.KEEP_MS + 60_000L)

        assertEquals(1, removed)
        assertFalse(
            "تسجيل من شهر مش هيفيد حد / a month-old recording helps nobody",
            f.exists()
        )
    }

    @Test fun keepingItPutsItInTheList() {
        val f = tmpFile()
        val kept = RecordingStore.keepInterrupted(f, 10)

        assertNotNull(kept)
        val done = kept!!
        assertFalse(done.name.endsWith("_tmp.m4a"))
        // الملف بيتحوّل لاسمه النهائي على القرص، ورَنَّر بطيء ممكن يتأخر في ظهوره في listFiles()،
        // فبنستنى ظهوره بمهلة محدودة بدل قراءة فورية واحدة. لو ما ظهرش، الفشل بيقول كده بالنص.
        // The file is renamed to its final name on disk, and a slow runner can lag behind in seeing
        // it in listFiles(), so it is awaited with a bounded timeout instead of read once. When it
        // never shows up, the failure says exactly that.
        await("التسجيل المحفوظ ما ظهرش في القايمة خلال ٥ ثواني: ${done.name}") {
            RecordingStore.list(ctx).any { it.file.name == done.name }
        }
        assertEquals(1, RecordingStore.list(ctx).size)
        assertTrue(RecordingStore.interrupted(ctx).isEmpty())
    }

    /**
     * بينتظر شرط بمهلة محدودة وخطوات قصيرة، والفشل بيقول الشرط اللي ما اتحققش.
     * Waits for a condition with a bounded timeout in short steps; the failure names the condition.
     */
    private fun await(what: String, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!cond() && System.currentTimeMillis() < end) Thread.sleep(50)
        assertTrue(what, cond())
    }

    @Test fun discardingItRemovesItAndItsMarker() {
        val f = tmpFile()
        RecordingStore.markOffered(f)
        RecordingStore.discardInterrupted(f)

        assertFalse(f.exists())
        assertFalse(File(f.parentFile, f.name + ".offered").exists())
        assertTrue(RecordingStore.list(ctx).isEmpty())
        assertNull(RecordingStore.startedAtOf(File(f.parentFile, "not_ours.m4a")))
    }
}
