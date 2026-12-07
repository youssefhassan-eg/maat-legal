package com.maat.legal.update

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.maat.legal.BuildConfig
import com.maat.legal.lessons.failureCode
import java.io.File

/**
 * حالة التحديث في مكان بيعيش أطول من الشاشة.
 *
 * العيب اللي كان: حالة التنزيل كانت في حقول الشاشة، فلما حد يغيّر الخط أو الثيم الشاشة بتتعاد،
 * التنزيل بيكمل في الخلفية والواجهة الجديدة بتنساه — المستخدم مش شايف نسبة ولا نتيجة.
 * دلوقتي الحالة هنا، والشاشة بتتفرّج عليها: أي شاشة جديدة بتلاقي التنزيل شغال وتعرض نسبته.
 *
 * The update state, kept somewhere that outlives the screen.
 *
 * The defect it fixes: the download state lived in the screen's fields, so a font or theme change
 * recreated the screen, the download kept running in the background and the new screen forgot it —
 * no progress and no result. The state lives here now and the screen watches it, so a new screen
 * finds the download running and shows its progress.
 */
object UpdateCenter {

    /** الحالات اللي الشاشة بتترجمها لكلام. / The stages the screen turns into words. */
    sealed class Stage {
        object Idle : Stage()
        object Checking : Stage()
        object NoUpdate : Stage()
        data class Available(val info: ReleaseInfo) : Stage()
        data class Downloading(val percent: Int) : Stage()
        data class Downloaded(val versionCode: Int, val file: File) : Stage()
        data class Failed(val code: String, val duringDownload: Boolean) : Stage()
    }

    /** الاختبارات بتحطّ هنا؛ الإنتاج بيسيبه null. / Tests replace these; production leaves them null. */
    @Volatile var downloaderOverride: ((String, File, String, (Int) -> Unit, (Result<File>) -> Unit) -> Unit)? = null

    @Volatile
    var stage: Stage = Stage.Idle
        private set

    /**
     * التثبيت بيتعمل مرة واحدة لكل تنزيل: الشاشة اللي بتشوف الملف الجاهز بتفتح المثبّت، وأي شاشة
     * بتتعاد بعدها مش هتفتحه تاني من نفسها.
     *
     * The install runs once per download: the screen that sees the finished file opens the installer,
     * and a screen recreated afterwards does not open it again on its own.
     */
    @Volatile
    var installHandled: Boolean = false
        private set

    fun markInstallHandled() { installHandled = true }

    private val main = Handler(Looper.getMainLooper())
    private var listener: ((Stage) -> Unit)? = null

    /**
     * الشاشة بتتابع من هنا. الحالة الحالية بتوصل فورًا (الشاشة بتنادي في onCreate، يعني على الخيط
     * الرئيسي)، والتحديثات اللي جاية من الخلفية بتتبعت على الخيط الرئيسي.
     *
     * The screen watches from here. The current stage arrives at once (the screen calls this in
     * onCreate, so on the main thread), and later changes come from the background and are posted to
     * the main thread.
     */
    fun observe(onStage: (Stage) -> Unit) {
        listener = onStage
        onStage(stage)
    }

    fun stopObserving() {
        listener = null
    }

    /**
     * بيسيب الحالة لأولها من غير ما يقطع متابعة الشاشة: الحالة الجديدة بتوصل للمستمع المسجل
     * بالفعل. قبل كده كان بيمسح المستمع، فأي شاشة سجلت في onCreate قبل reset() كانت بتفضل من غير
     * ولا تحديث واحد. الاختبارات بتناديها قبل كل اختبار.
     *
     * Back to the start without cutting the screen's watch: the new stage reaches whoever is already
     * listening. It used to clear the listener, so a screen that registered in onCreate before
     * reset() never got a single update. Tests call it before each test.
     */
    fun reset() {
        installHandled = false
        publish(Stage.Idle)
    }

    /** فحص التحديث. لو فيه نسخة أحدث بقت متاحة، ولو لأ الحالة بتقول «أنت على آخر نسخة». */
    /** Checks for an update: a newer release becomes available, otherwise the stage says up to date. */
    fun check() {
        if (stage is Stage.Checking || stage is Stage.Downloading) return
        publish(Stage.Checking)
        UpdateChecker.fetchLatest { r ->
            publish(
                r.fold(
                    { info ->
                        if (UpdateChecker.isNewer(info, BuildConfig.VERSION_CODE)) Stage.Available(info!!)
                        else Stage.NoUpdate
                    },
                    { e -> Stage.Failed(failureCode(e), false) }
                )
            )
        }
    }

    /**
     * بينزّل الـAPK في الكاش. النسبة بتتحدّث هنا، والملف الجاهز بيفضل في [Stage.Downloaded] حتى لو
     * الشاشة اللي بدأت التنزيل راحت.
     *
     * Downloads the APK into the cache. Progress is updated here, and the finished file stays in
     * [Stage.Downloaded] even when the screen that started the download is gone.
     */
    fun download(context: Context, info: ReleaseInfo) {
        if (stage is Stage.Downloading) return
        val app = context.applicationContext
        val dest = File(app.cacheDir, "updates/maat-${info.versionCode}.apk")
        // Keep only the installer about to be downloaded; older ones used to pile up in the cache.
        dest.parentFile?.listFiles()?.forEach { old -> if (old.name != dest.name) old.delete() }
        installHandled = false
        publish(Stage.Downloading(0))
        val run = downloaderOverride
            ?: { url, file, sha, onProgress, done -> UpdateDownloader.download(url, file, sha, onProgress, done) }
        run(info.apkUrl, dest, info.sha256, { pct -> publish(Stage.Downloading(pct.coerceIn(0, 100))) }, { r ->
            publish(
                r.fold(
                    { file -> Stage.Downloaded(info.versionCode, file) },
                    { e -> Stage.Failed(failureCode(e), true) }
                )
            )
        })
    }

    private fun publish(s: Stage) {
        stage = s
        val l = listener ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) l(s) else main.post { listener?.invoke(s) }
    }
}
