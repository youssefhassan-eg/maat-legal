package com.maat.legal.record

import android.content.Context
import com.maat.legal.update.UpdateDownloader
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * نموذج تنقية الصوت (DPDFNet2) مش بيتشحن جوه الـAPK: بيتنزّل عند الطلب أول ما المعلم يفتح شاشة
 * التسجيل، ويتحفظ في filesDir. التسجيل نفسه مابيحتاجش النموذج، فلو التنزيل فشل التسجيل بيكمل عادي
 * والتنقية بس هي اللي بتستنى.
 *
 * التنزيل بيمشي على [UpdateDownloader] نفسه اللي بينزّل التحديث: بيكمّل من النص لو النت قطع، وبيتأكد
 * من البصمة قبل ما يسلّم الملف.
 *
 * The denoise model (DPDFNet2) does not ship inside the APK: it is downloaded on demand the first
 * time a teacher opens the recorder screen, and kept in filesDir. Recording never needs the model, so
 * a failed download leaves recording exactly as it was and only the clean pass waits.
 *
 * The download rides on the same [UpdateDownloader] the app update uses: it resumes after a dropped
 * connection and checks the SHA-256 before handing the file over.
 */
object DenoiseModel {

    /** نفس العنوان اللي الـCI كان بينزّل منه الملف، بنفس البصمة. */
    /** The same address CI used to download the file, with the same checksum. */
    const val URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/speech-enhancement-models/dpdfnet2_48khz_hr.onnx"

    /** بصمة الملف اللي الـCI كان بيتحقق منها قبل كل بناء. */
    /** The file's checksum, the one CI verified before every build. */
    const val SHA256 = "0b399f8a58dc4d70d8cd97541f5c39869406145193b957d00a03b66070944928"

    /** حجم الملف بالبايت: فحص سريع عند كل فتح، والبصمة بتتأكد وقت التنزيل. */
    /** The file's size in bytes: the quick check on every open; the checksum was checked at download. */
    const val BYTES = 10_596_848L

    /** اسم الملف على الجهاز. / The file's name on the device. */
    const val NAME = "dpdfnet2_48khz_hr.onnx"

    private val busy = AtomicBoolean(false)

    /**
     * حالة التنزيل في مكان بيعيش أطول من الشاشة. التنزيل نفسه بيكمل لو الشاشة اتعادت، فاللي بيتغير
     * هو مين بيسمع: الشاشة الجديدة بتقرا الحالة دي وبتلاقي التنزيل شغال بنسبته، أو فشل، أو خلص.
     *
     * The download's state, in a place that outlives the screen. The download itself carries on when
     * the screen is rebuilt, so what changes is who is listening: the new screen reads this state and
     * finds the download running with its percentage, or failed, or done.
     */
    data class DownloadState(val running: Boolean = false, val percent: Int = 0, val failed: Boolean = false)

    private val _state = MutableStateFlow(DownloadState())

    /** حالة التنزيل الحالية، وكل تغيير فيها بيوصل لأي حد بيسمع. / The download now, for anyone listening. */
    val state: StateFlow<DownloadState> = _state.asStateFlow()

    /**
     * للاختبارات: بيدل التنزيل الحقيقي ببديل من غير نت، والتست بيشيله بعد ما يخلص.
     * For tests: swaps the real download for a stand-in with no network; the test clears it after.
     */
    @Volatile var downloadOverride: ((Context, (Int) -> Unit, (Boolean) -> Unit) -> Unit)? = null

    /** مكان النموذج على الجهاز. / Where the model lives on the device. */
    fun file(context: Context): File = File(File(context.filesDir, "denoise"), NAME)

    /** الملف موجود وبالحجم الصح، يعني التنقية جاهزة. / Present and the right size: cleaning is ready. */
    fun isReady(context: Context): Boolean {
        val f = file(context)
        return f.isFile && f.length() == BYTES
    }

    /** فيه تنزيل شغال دلوقتي. / A download is running now. */
    fun isDownloading(): Boolean = busy.get()

    /**
     * بيتأكد إن النموذج موجود، ولو مش موجود بينزّله. [onProgress] بتتنادى من ثريد الخلفية بنسبة
     * مئوية، و[onDone] مرة واحدة على نفس الثريد: true لما الملف يبقى جاهز.
     *
     * Makes sure the model is on the device, downloading it when it is not. [onProgress] is called
     * from the worker thread with a percentage, and [onDone] once on the same thread: true when the
     * file is ready.
     */
    fun ensure(context: Context, onProgress: (Int) -> Unit = { }, onDone: (Boolean) -> Unit = { }) {
        val app = context.applicationContext
        if (isReady(app)) {
            // الملف موجود، فأي «فشل» قديم في الحالة ما بقاش صح (مثلًا اتنزّل من بره أو من تشغيل تاني).
            // The file is there, so an old "failed" in the state is no longer true (it arrived some
            // other way, or from an earlier run).
            if (!_state.value.running && _state.value.failed) _state.value = DownloadState()
            onDone(true)
            return
        }
        // تنزيل واحد بس في نفس الوقت: الشاشة ممكن تتفتح تاني والتنزيل لسه شغال.
        // One download at a time: the screen can open again while the download is still running.
        if (!busy.compareAndSet(false, true)) {
            onDone(isReady(app))
            return
        }
        _state.value = DownloadState(running = true, percent = 0, failed = false)
        val progress: (Int) -> Unit = { pct ->
            _state.value = _state.value.copy(running = true, percent = pct, failed = false)
            onProgress(pct)
        }
        val finish: (Boolean) -> Unit = { ok ->
            busy.set(false)
            val ready = ok && isReady(app)
            // النسبة المية معناها «خلص»، فبتتحط لما التنزيل ينجح بس؛ الفشل بيسيبها صفر.
            // A hundred percent means "finished", so it is set only when the download succeeded;
            // a failure leaves it at zero.
            _state.value = DownloadState(running = false, percent = if (ready) 100 else 0, failed = !ready)
            onDone(ready)
        }
        val stub = downloadOverride
        if (stub != null) {
            stub(app, progress, finish)
            return
        }
        UpdateDownloader.download(URL, file(app), SHA256, progress) { r -> finish(r.isSuccess) }
    }

    /** للاختبارات: بيرجّع علامة «فيه تنزيل شغال» والحالة لأولها. / For tests: back to the starting state. */
    fun resetBusyForTest() {
        busy.set(false)
        _state.value = DownloadState()
    }
}
