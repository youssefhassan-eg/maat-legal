package com.maat.legal

import android.content.Context
import android.media.MediaRecorder
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.record.MicCapture
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The recording uses the platform's own noise suppression, echo cancellation and gain control by
 * recording from VOICE_COMMUNICATION, and falls back to the plain microphone when a device refuses
 * that source, so a lecture never fails to record because the processing is missing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AudioProcessingTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() { MicCapture.appContext = ctx }

    private fun file() = File(ctx.cacheDir, "probe.m4a").also { if (it.exists()) it.delete() }

    /**
     * The plain microphone comes first and the call-processing source is never used: that chain is
     * what made lectures sound muffled. Denoise happens on purpose afterwards, on the model.
     */
    @Test fun theUnprocessedMicrophoneIsTriedFirstAndTheCallChainIsNeverUsed() {
        assertEquals(MediaRecorder.AudioSource.UNPROCESSED, MicCapture.SOURCES.first())

org.junit.Assert.assertFalse(MicCapture.SOURCES.contains(MediaRecorder.AudioSource.VOICE_COMMUNICATION))
        assertTrue(MicCapture.SOURCES.contains(MediaRecorder.AudioSource.MIC))
        val cap = MicCapture()
        cap.start(file(), 1000) { }
        assertEquals(MediaRecorder.AudioSource.UNPROCESSED, cap.lastSource)
        cap.release()
    }
    @Test fun aDeviceWithoutTheProcessingStillRecordsFromTheMicrophone() {
        val cap = MicCapture()
        cap.factory = { source ->
            if (source == MediaRecorder.AudioSource.UNPROCESSED || source ==MediaRecorder.AudioSource.DEFAULT)
                throw IllegalArgumentException("unsupported")
            MediaRecorder(ctx)
        }
        cap.start(file(), 1000) { }
        assertEquals(MediaRecorder.AudioSource.MIC, cap.lastSource)
        cap.release()
    }

    @Test fun whenEverySourceIsRefusedStartReportsFailureInsteadOfPretending() {
        val cap = MicCapture()
        cap.factory = { throw IllegalStateException("no audio hardware") }
        val thrown = try { cap.start(file(), 1000) { }; null } catch (e: Throwable) { e }
        assertNotNull("start must throw so the screen can say the recording failed", thrown)
    }
}
