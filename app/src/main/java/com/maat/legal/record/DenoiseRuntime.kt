package com.maat.legal.record

import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * مالك عملية التنقية، مش الشاشة.
 *
 * [DenoisePass] بيتعمل مرة واحدة في عمر العملية هنا، مش نسخة لكل شاشة. قبل كده كان بيتعمل جوه
 * `RecorderActivity.onCreate`، فإعادة الشاشة (تدوير، رجوع من الخلفية، تغيير حجم الخط) كانت بتسيب
 * العملية شغالة على خيطها لوحدها، والنسخة الجديدة مش شايفة حاجة، وردود النسخة القديمة بتروح على
 * نشاط ميت. دلوقتي العملية ملك هنا، و[state] هو اللي بيوصفها، والشاشة اللي مفتوحة دلوقتي بس هي اللي
 * بتستقبل ردودها.
 *
 * The owner of the denoise pass, not the screen.
 *
 * [DenoisePass] is made once per process here, not one per screen. It used to be made inside
 * `RecorderActivity.onCreate`, so a rebuild (rotation, back from the background, a font-size change)
 * left the pass running on its own thread with the new screen blind to it, and the old screen's
 * answers landing on a dead activity. The pass is owned here now, [state] describes it, and only the
 * screen that is open now receives its answers.
 */
object DenoiseRuntime {

    /** اللي بيوصل للشاشة المفتوحة دلوقتي. / What reaches the screen that is open now. */
    interface Listener {
        /** العملية شغالة على [raw] ووصلت [percent]. بتتنادى من خيط العملية. */
        /** The pass is running on [raw] and reached [percent]. Called from the worker thread. */
        fun onProgress(raw: File, percent: Int)

        /** العملية خلصت: [clean] الملف المنقّى، أو null لو فشلت. بتتنادى من خيط العملية. */
        /** The pass finished: [clean] is the cleaned file, or null when it failed. Called from the worker thread. */
        fun onDone(raw: File, clean: File?)

        /**
         * حالة العملية لحظة ما الشاشة اتفتحت، عشان شاشة جديدة تشوف عملية بدأتها اللي قبلها. بتتنادى
         * على خيط الواجهة، ومابتعلنش من الأول: الرسم بس، والإعلان بيحصل لو العملية كانت خلصت.
         *
         * The pass's state the moment the screen opened, so a new screen sees a pass an earlier one
         * started. Called on the UI thread, and it does not announce anything by itself: it draws,
         * and the announcement happens only when the pass had already finished.
         */
        fun onAttach(state: State)
    }

    /** حالة العملية زي ما أي شاشة محتاجة تعرفها عند الفتح. / The pass's state, as any screen needs it on open. */
    data class State(
        /** العملية شغالة دلوقتي. / The pass is running now. */
        val running: Boolean = false,
        /** المسار اللي بيتنقّى. / The path being cleaned. */
        val rawPath: String = "",
        /** آخر نسبة وصلت، 0..100. / The last percentage reached, 0..100. */
        val percent: Int = 0,
        /** العملية خلصت ونتيجتها لسه مااتقالتش لشاشة. / The pass finished and its result has not been told to a screen yet. */
        val finished: Boolean = false,
        /** الملف المنقّى، أو null لو العملية فشلت. / The cleaned file, or null when the pass failed. */
        val cleanPath: String? = null
    )

    private val _state = MutableStateFlow(State())

    /** حالة العملية، لأي شاشة تقراها. / The pass's state, for any screen to read. */
    val state: StateFlow<State> = _state.asStateFlow()

    private val lock = Any()
    private var pass: DenoisePass? = null

    @Volatile
    private var listener: Listener? = null

    /** الشاشة اللي بتملك الردود دلوقتي، بالهوية مش بالقيمة. / The screen that owns the answers now, by identity. */
    @Volatile
    private var owner: Any? = null

    /** نسخة التنقية الوحيدة في عمر العملية. / The single pass of the process. */
    fun pass(context: Context): DenoisePass = synchronized(lock) {
        pass ?: DenoisePass(context.applicationContext).also { pass = it }
    }

    /** ملف التنقية اللي بيخص [raw]. / The cleaned file that belongs to [raw]. */
    fun cleanFileFor(context: Context, raw: File): File = pass(context).cleanFileFor(raw)

    /**
     * الشاشة الجديدة بتاخد مكان القديمة: الردود بتروح لها من دلوقتي، وبتاخد حالة العملية الشغالة على
     * طول. النداء على خيط الواجهة.
     *
     * The new screen takes the old one's place: the answers go to it from now on, and it is handed the
     * running pass's state at once. Called on the UI thread.
     */
    fun attach(ownerToken: Any, listener: Listener) {
        synchronized(lock) {
            owner = ownerToken
            this.listener = listener
        }
        val now = _state.value
        listener.onAttach(now)
        // خبر الخلاص بيتقال مرة واحدة: أول شاشة تفتح بعد ما العملية تخلص، مش كل شاشة.
        // The finished news is said once: the first screen that opens after the pass ends, not every screen.
        if (now.finished) _state.value = now.copy(finished = false)
    }

    /**
     * الشاشة بتسيب مكانها بس لو لسه هي صاحبة المكان. من غير الشرط ده، onDestroy بتاع الشاشة القديمة
     * (اللي بيحصل بعد onCreate بتاعة الجديدة في التدوير) كان هيشيل ردود الشاشة الجديدة.
     *
     * The screen lets go only when it still owns the place. Without that check the old screen's
     * onDestroy (which runs after the new screen's onCreate on a rotation) would clear the new
     * screen's answers.
     */
    fun detach(ownerToken: Any) {
        synchronized(lock) {
            if (owner === ownerToken) {
                owner = null
                listener = null
            }
        }
    }

    /**
     * بيطلب تنقية [raw]. الردود بتروح للشاشة اللي ماسكة المكان دلوقتي، و[state] بيتحدّث في كل خطوة.
     * لو نفس التسجيل شغال أو مستني، [DenoisePass] بيرجّع الإجابة الصح ومفيش عملية تانية بتبدأ.
     *
     * Asks for [raw] to be cleaned. The answers go to whichever screen owns the place now, and
     * [state] is updated at every step. When the same recording is already running or waiting,
     * [DenoisePass] returns the right answer and no second pass starts.
     */
    fun run(context: Context, raw: File, attenuationDb: Float = DenoisePass.ATTENUATION_LIMIT_DB): DenoiseOutcome {
        val path = raw.absolutePath
        return pass(context).run(
            raw,
            attenuationDb,
            { percent ->
                _state.value = State(running = true, rawPath = path, percent = percent, finished = false)
                listener?.onProgress(raw, percent)
            },
            { clean ->
                _state.value = State(
                    running = false,
                    rawPath = path,
                    percent = 100,
                    finished = true,
                    cleanPath = clean?.absolutePath
                )
                listener?.onDone(raw, clean)
            }
        )
    }

    /**
     * للاختبارات: نسخة تنقية بمحرك بديل، عشان التتابع يتجرّب من غير موديل ولا كوديك.
     * For tests: a pass with a stand-in engine, so the turn-taking is tested with no model and no codec.
     */
    internal fun installForTest(testPass: DenoisePass) {
        synchronized(lock) { pass = testPass }
    }

    /** للاختبارات: نسخة جديدة، حالة أولية، ومفيش شاشة ماسكة. / For tests: a fresh pass, an empty state, no screen. */
    internal fun resetForTest() {
        synchronized(lock) {
            pass = null
            listener = null
            owner = null
            _state.value = State()
        }
    }
}
