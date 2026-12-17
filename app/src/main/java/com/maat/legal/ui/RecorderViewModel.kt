package com.maat.legal.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.maat.legal.ui.compose.RecorderUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * صاحب حاجتين الشاشة بتضيّعهم لوحدها لما تتعاد: خبر التسجيل اللي اتقطع بإعادة البناء، والتسجيلات اللي
 * مستنية ملف التنقية.
 *
 * التسجيل نفسه بيتقفل ويتحفظ على الجهاز (ده قرار مقصود: أي إعادة بناء بتسيب الميكروفون، عشان مايفضلش
 * ماسك الميكروفون في الخلفية)، فالمطلوب إن الشاشة الجديدة تقول للمستخدم إن التسجيل اتوقف واتحفظ ومدة
 * إيه، بدل ما ترجع له كلمة «جاهز» كأن مفيش حاجة حصلت. ونفس الحكاية في التسجيل اللي طلب تنقية والملف
 * لسه بيتنزّل: الاستنى بيتحفظ هنا، فالتنقية بتبدأ لوحدها بعد التنزيل حتى لو الشاشة اتعادت في النص.
 *
 * The owner of the two things a screen loses when it is rebuilt: the news that a recording was cut
 * short by the rebuild, and the recordings waiting on the denoise file.
 *
 * The recording itself is closed and saved on the device (a deliberate choice: any rebuild lets go of
 * the microphone so it is never left held in the background), so what is needed is for the new screen
 * to tell the user that the recording stopped and was saved, and how long it was, instead of falling
 * back to a bare "ready" as if nothing had happened. The same goes for a recording that asked to be
 * cleaned while the file was still downloading: the wait is kept here, so cleaning starts by itself
 * after the download even when the screen was rebuilt in the middle of it.
 */
@HiltViewModel
class RecorderViewModel @Inject constructor(
    private val savedState: SavedStateHandle
) : ViewModel() {

    private val _ui = MutableStateFlow<RecorderUiState?>(null)

    /**
     * حالة الشاشة اللي بترسم، مملوكة هنا مش للشاشة: إعادة البناء بتاخد نفس الحالة بدل ما تعمل واحدة
     * جديدة فاضية، فسطر التنزيل والعداد وسطر الحالة ما بيرجعوش فاضيين لما الشاشة تتعاد.
     *
     * The screen's drawing state, owned here rather than by the screen: a rebuild takes the same
     * state instead of making a new empty one, so the download line, the counter and the status line
     * do not come back blank when the screen is rebuilt.
     */
    val ui: StateFlow<RecorderUiState?> = _ui.asStateFlow()

    /**
     * الحالة الموجودة، أو واحدة جديدة بتتعمل مرة واحدة بس لو مفيش. اللي بيتنادى من الخيط الرئيسي.
     * The state there is, or a new one made once when there is none. Called from the main thread.
     */
    fun uiOrCreate(create: () -> RecorderUiState): RecorderUiState =
        _ui.value ?: create().also { _ui.value = it }

    /** مدة التسجيل اللي اتقطع، أو null لو مفيش. / The length of the interrupted recording, or null. */
    val interruptedSeconds: Int?
        get() = savedState[KEY_SECONDS]

    /** اسم الملف اللي اتحفظ، لو عرفناه. / The name of the saved file, when it is known. */
    val interruptedName: String?
        get() = savedState[KEY_NAME]

    /** بيتسجل لما الشاشة تتعاد وهي بتسجل. / Recorded when the screen is rebuilt while recording. */
    fun recordInterrupted(seconds: Int, name: String?) {
        savedState[KEY_SECONDS] = seconds
        savedState[KEY_NAME] = name
    }

    /** بعد ما الشاشة تقول للمستخدم مرة واحدة، الخبر بيتمسح. / Once the screen has said it, the news is cleared. */
    fun clearInterrupted() {
        savedState.remove<Int>(KEY_SECONDS)
        savedState.remove<String>(KEY_NAME)
    }

    /**
     * التسجيلات اللي طلبت تنقية والملف لسه مش على الجهاز، بترتيب الطلب. المسارات محفوظة في الحالة
     * المحفوظة، فهي بتعدّي إعادة الشاشة وموت العملية زي خبر التسجيل المقطوع.
     *
     * The recordings that asked to be cleaned while the file is not on the device yet, in the order
     * they were asked for. The paths live in the saved state, so they survive a rebuild and a process
     * death the same way the interrupted recording's news does.
     */
    fun waitingForModel(): List<File> = paths().map { File(it) }

    /** تسجيل مستني الملف: بيتضاف مرة واحدة، ولو اتطلب تاني ما بيتكررش. */
    /** A recording waiting on the file: added once, and asking again does not duplicate it. */
    fun waitForModel(raw: File) {
        val now = paths().toMutableList()
        if (!now.contains(raw.absolutePath)) {
            now.add(raw.absolutePath)
            savedState[KEY_WAITING] = ArrayList(now)
        }
    }

    /** كل اللي كان مستني الملف، والاستنى بيتفضّى عشان ما يبدأش مرتين. */
    /** Everything that was waiting on the file, and the wait is emptied so nothing starts twice. */
    fun takeWaitingForModel(): List<File> {
        val all = waitingForModel()
        savedState.remove<ArrayList<String>>(KEY_WAITING)
        return all
    }

    private fun paths(): List<String> = savedState.get<ArrayList<String>>(KEY_WAITING) ?: emptyList()

    private companion object {
        const val KEY_SECONDS = "rec_interrupted_seconds"
        const val KEY_NAME = "rec_interrupted_name"
        const val KEY_WAITING = "rec_waiting_for_model"
    }
}
