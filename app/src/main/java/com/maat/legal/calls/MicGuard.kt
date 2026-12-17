package com.maat.legal.calls

import android.content.Context
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * بيسأل النظام: التطبيق لسه مسموح له يسجّل، ولا أندرويد سكّت المايك؟ بيحصل لما تطبيق تاني ياخد
 * المايك، أو لما النظام يقفل المايك على التطبيق، وساعتها المكالمة بتبقى شغالة والطرف التاني مش
 * سامع حاجة، وده أسوأ من إن المكالمة تفشل من غير ما حد يعرف.
 *
 * It asks the system whether this app is still allowed to record or Android has silenced its
 * microphone. That happens when another app takes the microphone, or the system mutes this app, and
 * the call then looks fine while the other side hears nothing, which is worse than a visible failure.
 */
class MicGuard(context: Context, private val onSilenced: (Boolean) -> Unit) {

    private val audio: AudioManager? =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val handler = Handler(Looper.getMainLooper())

    /**
     * @Volatile لأن النداء بيدخل من الخيط الرئيسي والـcallback ممكن يوصل من غيره؛ من غيره
     * الخيط التاني ممكن يقرا قيمة قديمة ويفضل شايف المتابعة شغالة بعد ما اتقفلت.
     *
     * @Volatile because the calls come from the main thread while the callback can arrive on
     * another one; without it that thread can read a stale value and still believe it is watching
     * after it was stopped.
     */
    @Volatile
    private var watching = false

    private val callback = object : AudioManager.AudioRecordingCallback() {
        // isClientSilenced بدأ في API 29، والـcallback مابيتسجّلش إلا بعد فحص SDK_INT >= 29 في start().
        // isClientSilenced arrived in API 29, and the callback is only registered after the SDK_INT >= 29 check in start().
        @android.annotation.SuppressLint("NewApi")
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            if (!watching) return
            onSilenced(configs.any { it.isClientSilenced })
        }
    }

    /** بيبدأ المتابعة. آمن يتنده أكتر من مرة. / Starts watching. Safe to call twice. */
    fun start() {
        val am = audio ?: return
        if (Build.VERSION.SDK_INT < 29) return
        if (watching) return
        watching = true
        try {
            am.registerAudioRecordingCallback(callback, handler)
        } catch (e: Exception) {
            watching = false
        }
    }

    /** بيوقف المتابعة. آمن يتنده أكتر من مرة. / Stops watching. Safe to call twice. */
    fun stop() {
        val am = audio ?: return
        if (!watching) return
        watching = false
        // أي رسالة متبقية على الـhandler بتتشال، فمفيش نداء بيوصل بعد ما المتابعة اتقفلت.
        // Any message still queued on the handler is dropped, so nothing arrives after the stop.
        handler.removeCallbacksAndMessages(null)
        try {
            am.unregisterAudioRecordingCallback(callback)
        } catch (e: Exception) {
            // إلغاء تسجيل متابعة المايك: لو كان ملغي خلاص مفيش حاجة تلغيها.
            // Unregistering the microphone callback: already unregistered means nothing left to remove.
        }
    }
}
