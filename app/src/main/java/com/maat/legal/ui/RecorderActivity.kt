package com.maat.legal.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.viewModels
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.maat.legal.R
import com.maat.legal.record.*
import com.maat.legal.ui.compose.RecItem
import com.maat.legal.ui.compose.RecorderActions
import com.maat.legal.ui.compose.RecorderScreen
import com.maat.legal.ui.compose.RecorderUiState
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.toArabicDigits
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.launch

/**
 * Lecture recorder. Every control is a labelled button and every state is a spoken sentence.
 * Recordings stay on the device. The 15-minute cap counts recorded time only.
 *
 * الشاشة نفسها كومبوز (RecorderScreen)، والنشاط ده بيحمل المسجل والملفات والحوارات ويحدّث الحالة.
 * The screen itself is Compose (RecorderScreen); this activity holds the recorder, the files and the
 * dialogs, and keeps the state the screen draws up to date.
 */
class RecorderActivity : BaseActivity() {

    private lateinit var controller: RecorderController
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var playingFile: File? = null
    private var lastMinuteSpoken = 0
    private var mic: MicCapture? = null
    private var lastSpokenSeconds = 0
    /**
     * نسخة التنقية الوحيدة، اللي [DenoiseRuntime] بيملكها: الشاشة بتستخدمها، ومابتعملهاش هي.
     * The single denoise pass, owned by [DenoiseRuntime]: the screen uses it, it does not make it.
     */
    private lateinit var denoise: DenoisePass

    /**
     * ردود التنقية على الشاشة دي. [DenoiseRuntime] بيبعت للشاشة اللي ماسكة المكان، فإعادة البناء بتنقل
     * الردود للشاشة الجديدة بدل ما تضيع.
     * The denoise answers for this screen. [DenoiseRuntime] sends to whichever screen owns the place,
     * so a rebuild moves the answers to the new screen instead of losing them.
     */
    private val denoiseListener = object : DenoiseRuntime.Listener {
        /**
         * الشاشة اتفتحت وفيها عملية شغالة أو خلصت: الشريط بيرسم من غير إعلان، وخبر الخلاص بيتقال
         * مرة واحدة للشاشة اللي تلاقيه لسه مااتقالش.
         * The screen opened on a pass that is running or finished: the bar is drawn without an
         * announcement, and the finished news is said once to the screen that finds it unsaid.
         */
        override fun onAttach(state: DenoiseRuntime.State) {
            if (state.running) {
                uiState.denoiseVisible = true
                uiState.denoiseIndeterminate = state.percent <= 0
                uiState.denoiseProgress = state.percent
            } else if (state.finished) {
                uiState.denoiseVisible = false
                say(getString(if (state.cleanPath != null) R.string.rec_denoise_done else R.string.rec_denoise_failed))
                renderList()
            }
        }

        override fun onProgress(raw: File, percent: Int) {
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                // أول نداء في كل تسجيل هو صفر: هنا الشريط بيبان والكلام بيتقال، فالتسجيل اللي كان
                // مستني دوره بيعلن عن نفسه لما يبدأ، مش لما يتطلب.
                // The first call of every recording is zero: that is where the bar shows and the
                // words are said, so a recording that was waiting announces itself when it starts,
                // not when it was asked for.
                if (percent == 0) {
                    // الشريط بيبان من غير نسبة لحد ما أول نسبة توصل، عشان يبان إن فيه شغل مش صفر.
                    // Until the first real percentage arrives the bar shows that work is happening, not 0%.
                    uiState.denoiseVisible = true
                    uiState.denoiseIndeterminate = true
                    uiState.denoiseProgress = 0
                    say(getString(R.string.rec_denoise_working))
                } else {
                    uiState.denoiseVisible = true
                    uiState.denoiseIndeterminate = false
                    uiState.denoiseProgress = percent
                }
                if (percent == 50) say(getString(R.string.rec_denoise_half))
            }
        }

        override fun onDone(raw: File, clean: File?) {
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                uiState.denoiseVisible = false
                say(getString(if (clean != null) R.string.rec_denoise_done else R.string.rec_denoise_failed))
                renderList()
            }
        }
    }
    /** الحالة اللي الشاشة بترسمها. / The state the screen draws. */
    /**
     * صاحب خبر التسجيل اللي اتقطع بإعادة الشاشة، والتسجيلات اللي مستنية ملف التنقية. الاتنين بيعيشوا
     * أطول من الشاشة، فإعادة البناء ما بتضيّعش استنى ولا خبر.
     *
     * Owner of the news that a rebuild interrupted a recording, and of the recordings waiting on the
     * denoise file. Both outlive the screen, so a rebuild loses neither a wait nor a piece of news.
     */
    private val vm: RecorderViewModel by viewModels()

    internal lateinit var uiState: RecorderUiState

    /** الأفعال اللي الشاشة بتطلبها. / The actions the screen asks for. */
    internal lateinit var actions: RecorderActions

    /** The meter runs faster than the minute ticker: it reads the recorder's peak level. */
    private val meterTick = object : Runnable {
        override fun run() {
            if (controller.state != RecState.RECORDING) return
            uiState.level = peakLevel()
            uiState.counter = clock(controller.elapsedSeconds())
            val secs = controller.elapsedSeconds()
            if (secs > 0 && secs % 30 == 0 && secs != lastSpokenSeconds) {
                lastSpokenSeconds = secs
                uiState.counterTalkback = getString(R.string.rec_time, timeWords(secs))
            }
            main.postDelayed(this, 120)
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (controller.state == RecState.RECORDING) {
                updateTime()
                val m = controller.elapsedSeconds() / 60
                if (m > lastMinuteSpoken) { lastMinuteSpoken = m; say(getString(R.string.rec_minute_mark, m.toArabicDigits())) }
                if (controller.elapsedSeconds() >= controller.maxSeconds) { finishNow(); return }
                main.postDelayed(this, 1000)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Hiding the button is not enough: the screen checks the role itself.
        if (!isTeacherAccount()) {
            android.widget.Toast.makeText(this, R.string.rec_teacher_only, android.widget.Toast.LENGTH_LONG).show()
            finish()
            return
        }
        MicCapture.appContext = applicationContext
        // نسخة التنقية الوحيدة في عمر العملية، مش نسخة لكل شاشة.
        // The single denoise pass of the process, not one per screen.
        denoise = DenoiseRuntime.pass(applicationContext)
        // Clear out in-progress files left by an interrupted recording, so they cannot pile up.
        try { RecordingStore.pruneOrphans(this) } catch (e: Throwable) { com.maat.legal.util.ErrorLog.record(this, "rec_prune", e) }
        val capture = MicCapture().also { mic = it }
        controller = factory?.invoke(this) ?: RecorderController(
            capture, { RecordingStore.newFile(this, it) }, { f, t, s -> RecordingStore.finalize(f, t, s) })

        // «تسجيل المحاضرات» مكتوبة في الشريط فوق، فمش بتتكرر هنا تاني.
        // The bar above already says "lecture recording", so it is not repeated here.
        // الحالة بتتعمل مرة واحدة وتعيش في الـViewModel، فإعادة الشاشة بتاخدها زي ما هي.
        // The state is made once and lives in the ViewModel, so a rebuilt screen takes it as it is.
        uiState = vm.uiOrCreate {
            RecorderUiState(
                retentionLine = getString(R.string.rec_retention),
                savedHeading = getString(R.string.rec_saved_heading),
                interruptedTitle = getString(R.string.rec_interrupted_title),
                interruptedPlayLabel = getString(R.string.rec_interrupted_play),
                interruptedDiscardLabel = getString(R.string.rec_interrupted_discard),
                noneLine = getString(R.string.rec_none),
                startLabel = getString(R.string.rec_start),
                pauseLabel = getString(R.string.rec_pause),
                resumeLabel = getString(R.string.rec_resume),
                finishLabel = getString(R.string.rec_finish)
            )
        }
        // العداد بيبدأ من صفر معروض، مش فاضي.
        // The counter starts at zero, not blank.
        uiState.counter = clock(0)
        uiState.timeLine = getString(R.string.rec_time, timeWords(0))
        actions = Actions()
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { RecorderScreen(uiState, actions) }
        // الشاشة بتاخد مكانها عند ردود التنقية: عملية بدأتها الشاشة اللي قبلها بتوصل هنا.
        // The screen takes its place on the denoise answers: a pass an earlier screen started arrives here.
        DenoiseRuntime.attach(this, denoiseListener)

        controller.onAutoStop = { runOnUiThread {
            main.removeCallbacks(ticker); main.removeCallbacks(meterTick)
            applyState(true); renderList()
        } }
        applyState(false)
        renderList()
        showInterrupted()
        // لو الشاشة اتعادت وهي بتسجل: التسجيل اتحفظ، والشاشة بتقول ده مرة واحدة بدل ما ترجع «جاهز».
        // If the screen was rebuilt while recording: the recording was saved, and the screen says so
        // once instead of falling back to "ready".
        val interrupted = vm.interruptedSeconds
        if (interrupted != null) {
            uiState.status = getString(R.string.rec_state_saved, timeWords(interrupted))
            vm.clearInterrupted()
        }
        // الملف مش جوه الـAPK ومابيتنزّلش لوحده: الشاشة بتعرض حجمه وزر تنزيل، والضغط هو الموافقة.
        // والحالة بتتقري من مكان بيعيش أطول من الشاشة، فالشاشة اللي بتتبني في نص التنزيل بتلاقي
        // التنزيل شغال، والزر ما بيرجعش.
        // The file is not inside the APK and never downloads on its own: the screen shows its size
        // and a download button, and pressing it is the consent. The state is read from a place that
        // outlives the screen, so a screen built in the middle of a download finds it running and the
        // button does not come back.
        watchModel()
    }

    /**
     * بيسمع لحالة التنزيل طول ما الشاشة ظاهرة، زي شاشة الإعدادات. أول قراءة بتحصل مع أول ظهور، فهي
     * اللي بترجّع الشاشة لحالتها بعد إعادة البناء: شغال بنسبته، ولا فشل، ولا جاهز. ولما الشاشة تغيب
     * الجمع بيقف، ولما ترجع بتقرا آخر حالة من الأول.
     *
     * Listens to the download for as long as the screen is visible, the way the settings screen does.
     * The first read lands with the first appearance, and that is what puts a rebuilt screen back where
     * it was: running with its percentage, or failed, or ready. Collection stops while the screen is
     * away and reads the latest state again when it comes back.
     */
    private fun watchModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                DenoiseModel.state.collect { renderModel(it) }
            }
        }
    }

    /**
     * آخر حالة ملف التنزيل اللي الشاشة شافتها. «جاهز» بتتقال لما التنزيل يخلص بس، مش كل مرة تتفتح
     * الشاشة والملف موجود أصلًا.
     *
     * The last denoise-file state this screen saw. "Ready" is said when the download finishes, not every
     * time the screen opens with the file already there.
     */
    private var lastModelState: DenoiseModel.DownloadState? = null

    /**
     * بيرسم حالة الملف: شغال (مفيش زر، ونسبة)، ولا فشل (الزر راجع)، ولا جاهز (والتسجيلات اللي كانت
     * مستنية بتتنقّى لوحدها).
     *
     * Draws the file's state: running (no button, and a percentage), failed (the button is back), or
     * ready (and the recordings that were waiting are cleaned by themselves).
     */
    private fun renderModel(s: DenoiseModel.DownloadState) {
        val previous = lastModelState
        lastModelState = s
        if (s.running) {
            uiState.modelOfferLine = ""
            uiState.modelDownloadLabel = null
            uiState.modelLine = getString(R.string.rec_model_download_started, modelSizeWords())
            uiState.modelProgressLine = getString(R.string.rec_model_downloading, s.percent.toArabicDigits())
            return
        }
        uiState.modelProgressLine = ""
        if (DenoiseModel.isReady(this)) {
            val justFinished = previous?.running == true || previous?.failed == true
            uiState.modelLine = if (justFinished) getString(R.string.rec_model_ready) else ""
            uiState.modelOfferLine = ""
            uiState.modelDownloadLabel = null
            // تسجيل كان مستني الملف بيتنقّى دلوقتي، من غير ما المستخدم يطلب تاني.
            // A recording that was waiting on the file is cleaned now, without asking again.
            vm.takeWaitingForModel().forEach { startDenoise(it) }
            return
        }
        // اللي مستني الملف لسه مستني، والسطر بيقوله حتى لو الشاشة اتعادت.
        // What was waiting on the file is still waiting, and the line says so even after a rebuild.
        uiState.modelLine = when {
            s.failed -> getString(R.string.rec_model_failed)
            vm.waitingForModel().isNotEmpty() -> getString(R.string.rec_model_needed)
            else -> ""
        }
        offerModel()
    }

    private fun isTeacherAccount(): Boolean = try {
        com.maat.legal.lessons.Accounts.isTeacher(
            this, com.maat.legal.lessons.SubmissionService.backend.currentUser()?.email
        )
    } catch (e: Throwable) {
        false
    }

    /**
     * تسجيل اتقطع: بيتعرض مرة واحدة بمدة وتاريخ بالكلام، وبيتعلّم إنه اتعرض قبل أي حاجة تانية، عشان
     * التنضيف مايلمسوش قبل ما المستخدم يشوفه.
     *
     * An interrupted recording: shown once with its length and date in words, and marked as shown
     * before anything else, so the cleanup never touches it before the user has seen it.
     */
    private fun showInterrupted() {
        val waiting = RecordingStore.interrupted(this).firstOrNull() ?: return
        interrupted = waiting
        RecordingStore.markOffered(waiting.file)
        val day = java.text.DateFormat
            .getDateInstance(java.text.DateFormat.LONG, java.util.Locale("ar", "EG"))
            .format(java.util.Date(waiting.startedAt))
        uiState.interruptedLine = getString(R.string.rec_interrupted_line, timeWords(waiting.seconds), day)
    }

    /** تشغيل التسجيل اللي اتقطع عشان المستخدم يعرف هو إيه قبل ما يقرر. / Plays it so the user knows what it is. */
    private fun playInterrupted() {
        val f = interrupted?.file ?: return
        if (playingFile == f) { stopPlayback(); renderList(); return }
        stopPlayback()
        try {
            val p = MediaPlayer()
            p.setDataSource(f.absolutePath)
            p.prepare()
            p.setOnCompletionListener { stopPlayback(); renderList() }
            p.start()
            player = p; playingFile = f
        } catch (e: Throwable) {
            com.maat.legal.util.ErrorLog.record(this, "rec_interrupted_play", e)
            say(getString(R.string.rec_play_failed))
        }
    }

    /** مسح التسجيل اللي اتقطع: بيسأل الأول، وبعدين بيمسح. / Deletes it: asks first, then deletes. */
    private fun askDiscardInterrupted() {
        val waiting = interrupted ?: return
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setMessage(getString(R.string.rec_interrupted_ask))
            .setNegativeButton(getString(R.string.rec_interrupted_cancel)) { d, _ -> d.dismiss() }
            .setPositiveButton(getString(R.string.rec_interrupted_delete)) { _, _ ->
                RecordingStore.discardInterrupted(waiting.file)
                interrupted = null
                uiState.interruptedLine = ""
                say(getString(R.string.rec_interrupted_discarded))
                renderList()
            }
            .show()
    }

    /**
     * قفل الشاشة من غير اختيار = حفظ، مش مسح: الصوت أهم من المساحة.
     * Closing the screen without choosing keeps it, it does not delete: the audio matters more.
     */
    private fun keepInterruptedIfWaiting() {
        val waiting = interrupted ?: return
        RecordingStore.keepInterrupted(waiting.file, waiting.seconds)
        interrupted = null
        uiState.interruptedLine = ""
        renderList()
    }

    /** «٠٠:٠٧» — minutes and seconds, from the one time formatter the app uses. */
    private fun clock(total: Int): String = com.maat.legal.util.TimeText.clock(total)

    private fun timeWords(total: Int): String = com.maat.legal.util.TimeText.words(this, total)
    private fun say(s: String) { uiState.status = s }

    /** The recorder's own peak level, when the production capture is in use. */
    private fun peakLevel(): Int = mic?.maxAmplitude() ?: 0

    private fun updateTime() { uiState.timeLine = getString(R.string.rec_time, timeWords(controller.elapsedSeconds())) }

    private fun applyState(announce: Boolean) {
        val st = controller.state
        uiState.showStart = st == RecState.IDLE || st == RecState.STOPPED
        uiState.showPause = st == RecState.RECORDING
        uiState.showResume = st == RecState.PAUSED
        uiState.showFinish = st == RecState.RECORDING || st == RecState.PAUSED
        if (st == RecState.RECORDING) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        updateTime()
        if (!announce) {
            uiState.status = getString(R.string.rec_state_idle)
            return
        }
        val t = timeWords(controller.elapsedSeconds())
        uiState.status = when (st) {
            RecState.RECORDING -> getString(R.string.rec_state_recording)
            RecState.PAUSED -> getString(R.string.rec_state_paused, t)
            RecState.STOPPED -> if (controller.failed) getString(R.string.rec_state_failed)
                else getString(if (controller.hitLimit) R.string.rec_state_limit else R.string.rec_state_saved, t)
            RecState.IDLE -> if (controller.failed) getString(R.string.rec_state_failed) else getString(R.string.rec_state_idle)
        }
    }

    private fun onStartPressed() {
        stopPlayback()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=PackageManager.PERMISSION_GRANTED && !skipPermission) {
            say(getString(R.string.rec_need_permission))
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
            return
        }
        beginRecording()
    }

    private fun beginRecording() {
        lastMinuteSpoken = 0
        controller.start()
        applyState(true)
        if (controller.state == RecState.RECORDING) {
            // The recording keeps going with the screen off: the service holds the app in the
            // foreground and a wake lock, so the system does not reclaim it mid-lecture.
            RecordingService.start(this)
            // الشاشة بتتقفل على اتجاهها طول التسجيل، فالتدوير ما يقفلش الجلسة من تحت إيد المستخدم.
            // The screen holds its orientation while recording, so a rotation cannot end the session.
            try { requestedOrientation =android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LOCKED } catch (e: Throwable) {
                // قفل اتجاه الشاشة أثناء التسجيل تحسين عرض؛ فشله مش عطل.
                // Locking the orientation while recording is a nicety; failing is not a fault.
            }
            main.postDelayed(ticker, 1000)
            main.post(meterTick)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_MIC) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) beginRecording()
        else {
            say(getString(R.string.rec_permission_denied))
            // الرفض النهائي: مفيش نافذة إذن تانية، فالحل إعدادات التطبيق.
            // Permanent refusal: no permission window is left, so app settings is the way.
            if (com.maat.legal.util.MicPermission.permanentlyDenied(this)) {
                com.maat.legal.util.MicPermission.askForSettings(this)
            }
        }
    }

    private fun finishNow() {
        main.removeCallbacks(ticker)
        main.removeCallbacks(meterTick)
        val saved = controller.finish()
        RecordingService.stop(this)
        try { requestedOrientation =android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } catch (e: Throwable) {
            // إرجاع اتجاه الشاشة تحسين عرض؛ فشله مش عطل.
            // Restoring the orientation is a nicety; failing is not a fault.
        }
        applyState(true)
        renderList()
        if (saved != null) startDenoise(saved)
    }

    /**
     * بيعرض ملف تنقية الصوت: حجمه، وإن التنزيل على أي شبكة، وزر تنزيله. مفيش تنزيل قبل ما المستخدم
     * يضغط، والضغط نفسه هو الموافقة: مفيش تأكيد تاني لبيانات الموبايل ولا شرط واي فاي.
     *
     * Offers the denoise file: its size, that it downloads on any network, and the button that does
     * it. Nothing downloads before the user presses it, and the press itself is the consent: there is
     * no second confirmation for mobile data and no Wi-Fi condition.
     */
    private fun offerModel() {
        uiState.modelOfferLine = getString(R.string.rec_model_offer, modelSizeWords())
        uiState.modelDownloadLabel = getString(R.string.rec_model_download_btn)
    }

    /**
     * بينزّل ملف تنقية الصوت بعد ما المستخدم يضغط الزر. الإعلان مرة واحدة في الأول ومرة في الآخر،
     * والنسبة بتتكتب في سطر لوحدها من غير إعلان: التسجيل مابيتقطعش، والتركيز مابيتسحبش من المكان اللي
     * المستخدم فيه.
     *
     * Downloads the denoise file once the user presses the button. One announcement at the start and
     * one at the end, with the percentage on a quiet line of its own: a recording is never cut, and
     * focus is never pulled away from where the user is.
     */
    private fun downloadDenoiseModel() {
        if (DenoiseModel.isReady(this)) {
            renderModel(DenoiseModel.state.value)
            return
        }
        // الزر بيتشال وهو شغال، فمفيش ضغط تاني. ولو اتضغط بأي حال (شاشة اتعادت في نص التنزيل) بنقول
        // إن التنزيل شغال بدل ما نخرج من غير كلام.
        // The button goes away while it runs, so it cannot be pressed twice. And if it is pressed
        // anyway (a screen rebuilt in the middle of the download) we say the download is running
        // instead of coming back without a word.
        if (DenoiseModel.isDownloading()) {
            say(getString(R.string.rec_model_download_started, modelSizeWords()))
            return
        }
        DenoiseModel.ensure(this)
    }

    /** «١٠٫٦» — حجم الملف بالميجابايت العادية، من البايت اللي في [DenoiseModel.BYTES].
     *  The file's size in plain megabytes, from the byte count in [DenoiseModel.BYTES]. */
    private fun modelSizeWords(): String {
        val mb = DenoiseModel.BYTES / 1_000_000.0
        val whole = Math.floor(mb).toInt()
        val tenth = Math.round((mb - whole) * 10).toInt()
        return whole.toArabicDigits() + "٫" + tenth.toArabicDigits()
    }

    /**
     * The denoise pass runs on its own thread and speaks only twice: when it starts and when it
     * ends, plus one line at the halfway point. The raw file is never touched, so nothing here can
     * lose a recording.
     *
     * ولو فيه تسجيل تاني شغال، الطلب بيرجع بحالة بتتقال: إما «في الطابور» أو «شغال عليه بالفعل».
     *
     * When another recording is being cleaned, the request comes back with an answer that is said
     * aloud: either "in the queue" or "already being cleaned".
     */
    private fun startDenoise(raw: File) {
        if (!DenoiseModel.isReady(this)) {
            // الملف مش على الجهاز: بنعرضه بالحجم والزر، والتنقية بتبدأ لوحدها لما المستخدم ينزّله.
            // والاستنى بيتحفظ في الـViewModel عشان إعادة الشاشة ما تضيّعوش.
            // The file is not on the device: it is offered with its size and button, and the pass
            // starts by itself once the user downloads it. The wait is kept in the ViewModel so a
            // rebuilt screen does not lose it.
            vm.waitForModel(raw)
            uiState.modelLine = getString(R.string.rec_model_needed)
            offerModel()
            return
        }
        // الردود بتروح للشاشة اللي ماسكة المكان في DenoiseRuntime، فإعادة البناء بتنقلها بدل ما تضيع.
        // The answers go to whichever screen owns the place in DenoiseRuntime, so a rebuild moves
        // them instead of losing them.
        val outcome = DenoiseRuntime.run(this, raw)
        // كل طلب بياخد رد. التسجيل التاني ما بيرجعش بصمت خلاص.
        // Every request gets an answer. A second recording never comes back silently any more.
        when (outcome) {
            DenoiseOutcome.QUEUED -> say(getString(R.string.rec_denoise_queued))
            DenoiseOutcome.DUPLICATE -> say(getString(R.string.rec_denoise_already))
            DenoiseOutcome.STARTED -> Unit
        }
    }

    /** The copy that should play: the denoised one when it exists, otherwise the original. */
    private fun activeFile(raw: File): File = denoise.cleanFileFor(raw).let { if (it.exists()) it else raw }

    private fun whenWords(ms: Long): String {
        val c = Calendar.getInstance().also { it.timeInMillis = ms }
        return getString(R.string.rec_when,
            (c.get(Calendar.DAY_OF_MONTH)).toArabicDigits(), (c.get(Calendar.MONTH) + 1).toArabicDigits(), (c.get(Calendar.YEAR)).toArabicDigits(),
            (c.get(Calendar.HOUR_OF_DAY)).toArabicDigits(), (if (c.get(Calendar.MINUTE) < 10)
"٠" else "") + (c.get(Calendar.MINUTE)).toArabicDigits())
    }

    /** الأرقام اللي بتربط صف الشاشة بالملف اللي وراه. / The numbers tying a row on screen to its file. */
    private var listedFiles: List<SavedRecording> = emptyList()

    /** التسجيل اللي اتقطع ومعروض دلوقتي، أو null. / The interrupted recording on screen now, or null. */
    private var interrupted: InterruptedRecording? = null

    /**
     * The saved recordings, one group each: the number, date and length once as a title line, then
     * the actions under it. Play is the one gold button; denoise, restore and publish are quieter;
     * delete is the quietest. Every action says one word, so the screen reader does not read a long
     * sentence for each row.
     */
    private fun renderList() {
        val isTeacher = com.maat.legal.lessons.Accounts.isTeacher(
            this, com.maat.legal.lessons.SubmissionService.backend.currentUser()?.email
        )
        val items = RecordingStore.list(this)
        listedFiles = items
        val rows = ArrayList<RecItem>(items.size)
        items.forEachIndexed { i, r ->
            val title = getString(R.string.rec_item, (items.size - i).toArabicDigits(), whenWords(r.startedAt), timeWords(r.seconds))
            val active = activeFile(r.file)
            val playing = playingFile == active
            val publishedId = if (isTeacher) com.maat.legal.lessons.RecordingPublishLog.lectureIdFor(this, r.file.name) else null
            rows.add(
                RecItem(
                    index = i,
                    title = title,
                    playLabel = if (playing) getString(R.string.rec_stop_play, title) else getString(R.string.rec_act_play),
                    cleanLabel = if (active != r.file) getString(R.string.rec_act_undo) else getString(R.string.rec_act_clean),
                    undo = active != r.file,
                    publishLabel = when {
                        !isTeacher -> null
                        publishedId != null -> null
                        else -> getString(R.string.rec_act_publish)
                    },
                    publishedLabel = if (isTeacher && publishedId != null) getString(R.string.rec_act_published) else null,
                    // اسم الحذف مع عنوان التسجيل، عشان قارئ الشاشة يقول المستخدم بيحذف إيه.
                    // The delete label carries the title so the screen reader says what is being deleted.
                    deleteLabel = getString(R.string.rec_delete, title)
                )
            )
        }
        uiState.items = rows
    }

    private fun togglePlay(index: Int) {
        val r = listedFiles.getOrNull(index) ?: return
        val f = activeFile(r.file)
        val label = getString(R.string.rec_item, (listedFiles.size - index).toArabicDigits(), whenWords(r.startedAt), timeWords(r.seconds))
        if (playingFile == f) { stopPlayback(); say(getString(R.string.rec_play_stopped)); renderList(); return }
        stopPlayback()
        try {
            val p = MediaPlayer()
            p.setDataSource(f.absolutePath)
            p.prepare()
            p.setOnCompletionListener { stopPlayback(); say(getString(R.string.rec_play_done)); renderList() }
            p.start()
            player = p; playingFile = f
            say(getString(R.string.rec_playing, label))
            renderList()
        } catch (e: Throwable) { stopPlayback(); say(getString(R.string.rec_play_failed)) }
    }

    private fun stopPlayback() {
        try { player?.stop() } catch (e: Throwable) {
            // إيقاف المشغل: لو كان مقفول خلاص مفيش حاجة تتوقف.
            // Stopping the player: already stopped means nothing left to stop.
        }
        try { player?.release() } catch (e: Throwable) {
            // تحرير المشغل: لو كان متحرر خلاص مفيش حاجة تتحرر.
            // Releasing the player: already released means nothing left to release.
        }
        player = null; playingFile = null
    }

    private fun confirmDelete(index: Int) {
        val r = listedFiles.getOrNull(index) ?: return
        val label = getString(R.string.rec_item, (listedFiles.size - index).toArabicDigits(), whenWords(r.startedAt), timeWords(r.seconds))
        val f = r.file
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.rec_delete_ask, label))
            .setPositiveButton(R.string.rec_delete_yes) { _, _ ->
                if (playingFile == activeFile(f)) stopPlayback()
                denoise.cleanFileFor(f).delete()
                f.delete(); say(getString(R.string.rec_deleted)); renderList()
            }
            .setNegativeButton(R.string.rec_delete_no, null)
            .show()
    }

    private fun cleanNow(index: Int) {
        val r = listedFiles.getOrNull(index) ?: return
        startDenoise(r.file)
    }

    private fun undoClean(index: Int) {
        val r = listedFiles.getOrNull(index) ?: return
        if (playingFile == activeFile(r.file)) stopPlayback()
        denoise.cleanFileFor(r.file).delete()
        say(getString(R.string.rec_denoise_undone))
        renderList()
    }

    /**
     * Publishing: the title is edited first, then one button sends it.
     * The audio goes up in chunks; the count is spoken while it happens.
     */
    private fun publishDialog(index: Int) {
        val r = listedFiles.getOrNull(index) ?: return
        val recording = r.copy(file = activeFile(r.file))
        val label = getString(R.string.rec_item, (listedFiles.size - index).toArabicDigits(), whenWords(r.startedAt), timeWords(r.seconds))
        stopPlayback()
        val dp = resources.displayMetrics.density
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (8 * dp).toInt(), (20 * dp).toInt(), 0)
        }
        val field = android.widget.EditText(this).apply {
            tag = "pub_title_field"
            hint = getString(R.string.pub_hint)
            contentDescription = getString(R.string.pub_title_label)
            setText(getString(R.string.pub_default_title, (RecordingStore.list(this@RecorderActivity).size).toArabicDigits()))
            minHeight = (56 * dp).toInt()
            setBackgroundResource(R.drawable.bg_search_field)
            setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        box.addView(field, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Ready-made titles: one tap fills the field, the teacher only adds the subject.
        box.addView(TextView(this).apply {
            setTextAppearance(R.style.Maat_Caption)
            text = getString(R.string.pub_templates_hint)
            setPadding(0, (8 * dp).toInt(), 0, (4 * dp).toInt())
        }, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val templates = listOf(
            R.string.pub_template_lecture to "pub_template_lecture",
            R.string.pub_template_review to "pub_template_review",
            R.string.pub_template_practical to "pub_template_practical",
            R.string.pub_template_exam to "pub_template_exam"
        )
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        templates.forEach { (res, tag) ->
            val chip = android.widget.Button(this).apply {
                setTextAppearance(R.style.Maat_Body)
                text = getString(res)
                contentDescription = getString(R.string.pub_template_desc, getString(res))
                isAllCaps = false
                minHeight = (48 * dp).toInt()
                this.tag = tag
                setOnClickListener {
                    field.setText(getString(res))
                    field.setSelection(field.text.length)
                    AccessibilityHelper.focusFor(field)
                }
            }
            row.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        box.addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val sizeLine = TextView(this).apply {
            setTextAppearance(R.style.Maat_Body)
            text = getString(R.string.pub_size_note, sizeWords(recording.file.length()))
            isFocusable = true
            minHeight = (56 * dp).toInt()
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        box.addView(sizeLine, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.pub_dialog_title)
            .setView(box)
            .setPositiveButton(R.string.pub_confirm, null)
            .setNegativeButton(R.string.pub_cancel, null)
            .create()
        dialog.setOnShowListener {
            AccessibilityHelper.focusFor(field)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = field.text.toString().trim()
                if (title.isEmpty()) {
                    field.error = getString(R.string.pub_need_title)
                    say(getString(R.string.pub_need_title))
                    AccessibilityHelper.focusFor(field)
                    return@setOnClickListener
                }
                dialog.dismiss()
                publish(recording, title)
            }
        }
        dialog.show()
    }

    private fun publish(r: SavedRecording, title: String) {
        // Checked again here: the screen can be reached only by a teacher, but the
        // upload itself is the thing that must never happen from another account.
        if (!isTeacherAccount()) {
            say(getString(R.string.rec_teacher_only))
            return
        }
        say(getString(R.string.pub_progress, (0).toArabicDigits(), (1).toArabicDigits()))
        Thread {
            // الملف بيتقرا وقت الرفع قطعة قطعة، مش كله في الذاكرة مرة واحدة.
            // The file is read during the upload chunk by chunk, not all in memory at once.
            if (!r.file.exists()) {
                runOnUiThread { say(getString(R.string.pub_failed, getString(R.string.lec_no_cloud))) }
                return@Thread
            }
            com.maat.legal.lessons.LecturePublisher.publishFile(
                applicationContext, com.maat.legal.lessons.SubmissionService.backend,
                title, r.file, r.seconds,
                onProgress = { done, total ->
                    runOnUiThread { say(getString(R.string.pub_progress, done.toArabicDigits(), total.toArabicDigits())) }
                },
                recordingKey = r.file.name,
                done = { result ->
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (result.isSuccess) say(getString(R.string.pub_done))
                        else {
                            if (result.exceptionOrNull()?.message ==com.maat.legal.lessons.LecturePublisher.ALREADY_PUBLISHED) {
                                say(getString(R.string.pub_already))
                                renderList()
                                return@runOnUiThread
                            }
                            if (result.exceptionOrNull()?.message ==com.maat.legal.lessons.LecturePublisher.NOT_TEACHER) {
                                say(getString(R.string.rec_teacher_only))
                                return@runOnUiThread
                            }
                            val code = result.exceptionOrNull()?.let { com.maat.legal.lessons.failureCode(it) }.orEmpty()
                            say(
                                getString(
                                    R.string.pub_failed,
                                    if (code == "RESOURCE_EXHAUSTED") getString(R.string.lec_quota)
                                    else if (code == "NO_CLOUD") getString(R.string.lec_no_cloud)
                                    else code
                                )
                            )
                        }
                    }
                }
            )
        }.start()
    }

    private fun sizeWords(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        val rounded = Math.round(mb * 10.0) / 10.0
        val shown = if (rounded >= 10 || rounded == Math.floor(rounded)) (rounded.toInt()).toArabicDigits()
        else (rounded.toInt()).toArabicDigits() + "٫" + (Math.round((rounded -Math.floor(rounded)) * 10).toInt()).toArabicDigits()
        return getString(R.string.lec_size_mb, shown)
    }

    /** الأفعال اللي الشاشة بتنادي عليها. / The actions the screen calls. */
    private inner class Actions : RecorderActions {
        override fun onStart() = onStartPressed()
        override fun onPause() {
            if (controller.pause()) { main.removeCallbacks(ticker); main.removeCallbacks(meterTick); applyState(true) }
        }
        override fun onResume() {
            if (controller.resume()) { main.post(ticker); main.post(meterTick); applyState(true) }
        }
        override fun onFinish() = finishNow()
        override fun onPlayInterrupted() = playInterrupted()
        override fun onDiscardInterrupted() = askDiscardInterrupted()
        override fun onPlay(index: Int) = togglePlay(index)
        override fun onClean(index: Int) = cleanNow(index)
        override fun onUndo(index: Int) = undoClean(index)
        override fun onPublish(index: Int) = publishDialog(index)
        override fun onDelete(index: Int) = confirmDelete(index)
        override fun onDownloadModel() = downloadDenoiseModel()
    }

    override fun onStop() {
        super.onStop()
        stopPlayback()
        // الشاشة اتقفلت من غير اختيار: التسجيل بيتحفظ، مش بيتمسح.
        // The screen closed without a choice: the recording is kept, not deleted.
        keepInterruptedIfWaiting()
    }

    override fun onDestroy() {
        // الردود بتسيب الشاشة دي بس لو لسه هي صاحبة المكان: في التدوير، onDestroy بتاعت الشاشة القديمة
        // بيحصل بعد onCreate بتاعة الجديدة، فمن غير الشرط ده كانت هتشيل ردود الشاشة الجديدة.
        // The answers let go of this screen only when it still owns the place: on a rotation the old
        // screen's onDestroy runs after the new screen's onCreate, so without the check it would
        // clear the new screen's answers.
        DenoiseRuntime.detach(this)
        main.removeCallbacks(ticker)
        main.removeCallbacks(meterTick)
        // Save what was recorded and let go of the microphone on ANY destroy, not only when the
        // screen is finishing. A rotation used to leave a live MediaRecorder behind: the mic stayed
        // open, the meter kept ticking, and the file was left as an unlisted "_tmp" for good.
        // The guard matters: a non-teacher account leaves this screen before the controller exists.
        if (this::controller.isInitialized &&
            (controller.state == RecState.RECORDING || controller.state == RecState.PAUSED)
        ) {
            // نفس مسار زر الإيقاف بالظبط: الملف بيتقفل، الخدمة بتوقف، والتنقية بتبدأ.
            // Exactly the stop button's path: the file closes, the service stops, denoise starts.
            val seconds = controller.elapsedSeconds()
            val saved = controller.finish()
            // إعادة بناء الشاشة (مش خروج): المدة بتتحفظ عشان الشاشة الجديدة تقول اللي حصل.
            // A screen rebuild (not leaving): the length is kept so the new screen can say what happened.
            if (isChangingConfigurations) vm.recordInterrupted(seconds, saved?.name)
            RecordingService.stop(this)
            if (saved != null) startDenoise(saved)
        }
        stopPlayback()
        super.onDestroy()
    }

    companion object {
        private const val REQ_MIC = 71
        /** Tests supply a controller with a fake microphone. */
        @Volatile var factory: ((android.content.Context) -> RecorderController)? = null
        @Volatile var skipPermission = false
    }
}
