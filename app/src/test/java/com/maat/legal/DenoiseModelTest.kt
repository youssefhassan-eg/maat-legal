package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.record.DenoiseModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.RandomAccessFile

/**
 * النموذج مش جوه الـAPK: بيتنزّل عند الطلب في filesDir، والحجم هو اللي بيقول جاهز ولا لأ.
 *
 * The model is not inside the APK: it downloads on demand into filesDir, and its size is what says
 * whether it is ready.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DenoiseModelTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @After fun tearDown() {
        DenoiseModel.file(ctx).delete()
        DenoiseModel.resetBusyForTest()
    }

    @Test fun nothingIsReadyBeforeTheDownload() {
        DenoiseModel.file(ctx).delete()
        assertFalse("with no file there is nothing to clean with", DenoiseModel.isReady(ctx))
        assertFalse(DenoiseModel.isDownloading())
    }

    @Test fun aShortFileIsNotTheModel() {
        val f = DenoiseModel.file(ctx)
        f.parentFile?.mkdirs()
        f.writeBytes(ByteArray(1024))
        assertFalse("a short file is not the model", DenoiseModel.isReady(ctx))
    }

    @Test fun theFullSizeFileIsReady() {
        val f = DenoiseModel.file(ctx)
        f.parentFile?.mkdirs()
        RandomAccessFile(f, "rw").use { it.setLength(DenoiseModel.BYTES) }
        assertTrue("the exact size is what marks it downloaded", DenoiseModel.isReady(ctx))
    }

    @Test fun theModelLivesInTheAppFilesDirectory() {
        val f = DenoiseModel.file(ctx)
        assertTrue("the model must sit under filesDir: " + f.path, f.path.startsWith(ctx.filesDir.path))
        assertEquals("dpdfnet2_48khz_hr.onnx", f.name)
    }

    @Test fun theDownloadIsPinnedToHttpsAndAChecksum() {
        assertTrue("https only", DenoiseModel.URL.startsWith("https://"))
        assertEquals("a full sha-256", 64, DenoiseModel.SHA256.length)
        assertTrue("the size is the file's real size", DenoiseModel.BYTES > 10_000_000L)
    }
}
