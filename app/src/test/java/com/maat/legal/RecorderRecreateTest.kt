package com.maat.legal

import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.record.DenoiseModel
import com.maat.legal.record.RecorderController
import com.maat.legal.record.RecordingStore
import com.maat.legal.ui.RecorderActivity
import com.maat.legal.ui.RecorderViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * إعادة بناء الشاشة في نص انتظار ملف التنقية: التسجيل اللي مستني ما يضيعش، والزر ما يرجعش في نص
 * التنزيل، والضغط ما يبقاش ساكت.
 *
 * Rebuilding the screen while the denoise file is being waited on: the recording that is waiting is not
 * lost, the button does not come back in the middle of the download, and a press is never silent.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class RecorderRecreateTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val teacher = SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")
    private var clock = 1_000_000L
    private val cap = FakeCapture()

    /** تنزيل محبوس بإيد الاختبار: بيسجّل إنه بدأ، وبيفضل شغال لحد ما الاختبار يخلّصه. */
    /** A download held by the test: it records that it started and stays running until the test ends it. */
    private class HeldDownload {
        var progress: ((Int) -> Unit)? = null
        var done: ((Boolean) -> Unit)? = null
        val started = CountDownLatch(1)
        /** كام مرة التنزيل اتطلب فعلًا. / How many times a download was really asked for. */
        var calls = 0

        fun install() {
            DenoiseModel.downloadOverride = { _, p, d ->
                calls++
                progress = p
                done = d
                started.countDown()
            }
        }

        /** بيخلّص التنزيل: بيكتب الملف بالحجم الصح (لو نجح) وبينادي الإجابة. */
        /** Ends the download: writes the file at the right size (when it succeeded) and answers. */
        fun finish(ok: Boolean = true) {
            if (ok) {
                val f = DenoiseModel.file(ctx())
                f.parentFile?.mkdirs()
                RandomAccessFile(f, "rw").use { it.setLength(DenoiseModel.BYTES) }
            }
            done?.invoke(ok)
        }

        private fun ctx(): Context = ApplicationProvider.getApplicationContext()
    }

    @Before fun setUp() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
        SubmissionService.backend = LectureFake(teacher)
        RecordingStore.dir(c).listFiles()?.forEach { it.delete() }
        DenoiseModel.file(c).delete()
        DenoiseModel.downloadOverride = null
        DenoiseModel.resetBusyForTest()
        RecorderActivity.skipPermission = true
        RecorderActivity.factory = { activity ->
            RecorderController(
                cap,
                { RecordingStore.newFile(activity, it) },
                { f, t, s -> RecordingStore.finalize(f, t, s) },
                { clock }
            )
        }
    }

    @After fun tearDown() {
        DenoiseModel.downloadOverride = null
        DenoiseModel.resetBusyForTest()
        DenoiseModel.file(ctx).delete()
        RecorderActivity.factory = null
        RecorderActivity.skipPermission = false
        SubmissionService.backend = FirebaseSubmissionBackend()
        RecordingStore.dir(ctx).listFiles()?.forEach { it.delete() }
    }

    /**
     * بيسيب الحلقة الرئيسية تشتغل لحد ما سطر الحالة يقول حاجة عن التنقية، وبيرجّع آخر سطر.
     *
     * Lets the main loop run until the status line says something about cleaning, and returns the line.
     */
    private fun waitForDenoiseLine(a: RecorderActivity, seconds: Int = 15): String {
        val deadline = System.currentTimeMillis() + seconds * 1000L
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (a.uiState.status.contains("تنقية")) return a.uiState.status
            Thread.sleep(50)
        }
        return a.uiState.status
    }

    /**
     * تسجيل طلب تنقية والملف لسه مش على الجهاز، والتنزيل اشتغل، وبعدين الشاشة اتعادت: الاستنى بيفضل،
     * والتنقية بتبدأ لوحدها بعد التنزيل.
     *
     * A recording asked to be cleaned while the file is not on the device, the download started, and
     * then the screen was rebuilt: the wait stays, and cleaning starts by itself after the download.
     */
    @Test fun aRecordingWaitingOnTheFileIsStillWaitingAfterTheScreenIsRebuilt() {
        val download = HeldDownload()
        download.install()
        val controller = Robolectric.buildActivity(RecorderActivity::class.java).setup()
        val first = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        first.actions.onStart()
        clock += 60_000
        first.actions.onFinish()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull("the download is offered for a recording that needs it", first.uiState.modelDownloadLabel)
        assertTrue(
            "and the screen says the recording is waiting: " + first.uiState.modelLine,
            first.uiState.modelLine.contains("محتاجة الملف")
        )

        // المستخدم ضغط التنزيل، وبعدها الشاشة اتعادت والتنزيل لسه شغال والتسجيل لسه مستني.
        // The user pressed download, then the screen was rebuilt while the download and the wait
        // were both still going.
        first.actions.onDownloadModel()
        assertTrue("the download started", download.started.await(5, TimeUnit.SECONDS))
        controller.recreate()
        val second = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        assertNull("the button is not back mid-download", second.uiState.modelDownloadLabel)
        assertTrue(
            "the rebuilt screen says the download is running: " + second.uiState.modelProgressLine,
            second.uiState.modelProgressLine.contains("بنزّل")
        )

        download.finish()
        val said = waitForDenoiseLine(second)
        assertTrue("cleaning starts by itself after the download: $said", said.contains("تنقية"))
    }

    /**
     * الشاشة اتعادت والتنزيل شغال: الزر ما بيرجعش، والسطر بيقول إن التنزيل شغال، والضغط عليه ما بيبقاش
     * ساكت.
     *
     * The screen was rebuilt while the download runs: the button does not come back, the line says the
     * download is running, and pressing it is no longer silent.
     */
    @Test fun theDownloadButtonDoesNotComeBackWhenTheScreenIsRebuiltMidDownload() {
        val download = HeldDownload()
        download.install()
        val controller = Robolectric.buildActivity(RecorderActivity::class.java).setup()
        val first = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        assertNotNull("the download is offered first", first.uiState.modelDownloadLabel)
        first.actions.onDownloadModel()
        assertTrue("the download started", download.started.await(5, TimeUnit.SECONDS))
        shadowOf(Looper.getMainLooper()).idle()
        assertNull("the button goes away while the download runs", first.uiState.modelDownloadLabel)
        assertTrue("and the percentage has a line of its own", first.uiState.modelProgressLine.isNotEmpty())

        controller.recreate()
        val second = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        assertNull("the button does not come back mid-download", second.uiState.modelDownloadLabel)
        assertTrue(
            "the rebuilt screen says the download is running: " + second.uiState.modelProgressLine,
            second.uiState.modelProgressLine.contains("بنزّل")
        )
        second.actions.onDownloadModel()
        assertTrue(
            "pressing it while the download runs says so instead of doing nothing: " + second.uiState.status,
            second.uiState.status.contains("بنزّل ملف تنقية الصوت")
        )
        assertEquals("one download only", 1, download.calls)
    }

    /**
     * موت العملية: الحالة المحفوظة بتتفك في ViewModel جديد، فالاستنى بيفضل زي خبر التسجيل المقطوع.
     *
     * A process death: the saved state is read back into a new ViewModel, so the wait stays, the same
     * way the interrupted recording's news does.
     */
    @Test fun theWaitingRecordingSurvivesTheProcessBeingKilled() {
        val handle = SavedStateHandle()
        RecorderViewModel(handle).waitForModel(File("/tmp/rec_1_60.m4a"))
        RecorderViewModel(handle).waitForModel(File("/tmp/rec_1_60.m4a"))

        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        val restored = RecorderViewModel(restoredHandle)

        assertEquals(
            "the same recording is not queued twice",
            listOf("/tmp/rec_1_60.m4a"),
            restored.waitingForModel().map { it.absolutePath }
        )
        assertEquals(1, restored.takeWaitingForModel().size)
        assertTrue("and the wait is emptied so nothing starts twice", restored.waitingForModel().isEmpty())
    }
}
