package com.maat.legal.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * صاحب آخر تسجيل اتوقف لأن الشاشة اتعادت. التسجيل نفسه بيتقفل ويتحفظ على الجهاز (ده قرار مقصود:
 * أي إعادة بناء بتسيب الميكروفون، عشان مايفضلش ماسك الميكروفون في الخلفية)، فالمطلوب إن الشاشة الجديدة
 * تقول للمستخدم إن التسجيل اتوقف واتحفظ ومدة إيه، بدل ما ترجع له كلمة «جاهز» كأن مفيش حاجة حصلت.
 *
 * The owner of the last recording that stopped because the screen was rebuilt. The recording itself is
 * closed and saved on the device (a deliberate choice: any rebuild lets go of the microphone so it is
 * never left held in the background), so what is needed is for the new screen to tell the user that
 * the recording stopped and was saved, and how long it was, instead of falling back to a bare "ready"
 * as if nothing had happened.
 */
@HiltViewModel
class RecorderViewModel @Inject constructor(
    private val savedState: SavedStateHandle
) : ViewModel() {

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

    private companion object {
        const val KEY_SECONDS = "rec_interrupted_seconds"
        const val KEY_NAME = "rec_interrupted_name"
    }
}
