package com.maat.legal.calls

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import com.maat.legal.R

/**
 * نغمتين قصيرتين للمكالمة: واحدة لما حد يدخل وواحدة لما حد يخرج. كل واحدة بتتقال مع الإعلان
 * بالكلام، مش بدله، وبتشتغل على نفس مسار صوت المكالمة (USAGE_VOICE_COMMUNICATION) بمستوى واطي،
 * عشان تسمع من غير ما تغطي الكلام ولا تزعّق في ودن حد.
 *
 * Two short tones for the call: one when somebody comes in and one when somebody leaves. Each plays
 * with the spoken announcement, not instead of it, and both go out on the call's own audio path
 * (USAGE_VOICE_COMMUNICATION) at a low level, so they are heard without covering speech or blaring
 * in somebody's ear.
 */
object CallSounds {

    /** تشغيل نغمة الدخول. / Plays the join tone. */
    fun playJoin(context: Context) = play(context, R.raw.maat_join)

    /** تشغيل نغمة الخروج. / Plays the leave tone. */
    fun playLeave(context: Context) = play(context, R.raw.maat_leave)

    /**
     * التشغيل نفسه: MediaPlayer قصير بيتقفل لوحده لما يخلص، وأي فشل بيتساب من غير ما يرمي، عشان
     * نغمة مش حاسمة ماتوقعش مكالمة.
     *
     * The play itself: a short MediaPlayer that releases itself when it ends, and any failure is left
     * alone without throwing, so a tone that does not matter never takes a call down.
     */
    private fun play(context: Context, sound: Int) {
        val recorder = hook
        if (recorder != null) {
            recorder(sound)
            return
        }
        try {
            val player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            player.setDataSource(context, Uri.parse("android.resource://" + context.packageName + "/" + sound))
            player.setVolume(VOLUME, VOLUME)
            player.setOnCompletionListener { done ->
                try {
                    done.release()
                } catch (e: Throwable) {
                    // تحرير المشغل بعد ما النغمة تخلص: لو كان متحرر خلاص مفيش حاجة تتحرر.
                    // Releasing the player after the tone ends: already released means nothing left to release.
                }
            }
            player.prepare()
            player.start()
        } catch (e: Throwable) {
            // تشغيل نغمة: لو الجهاز رفضها، المكالمة نفسها بيكمل من غير صوت.
            // Playing a tone: if the device refuses it, the call itself goes on without sound.
        }
    }

    /** للتستات: بدل ما تشغّل صوت حقيقي، بتسجّل إن النغمة اتنادت. / For tests: records the tone instead of playing it. */
    internal var hook: ((Int) -> Unit)? = null

    /** مستوى النغمة: مسموعة من غير ما تغطي الكلام. / The tone's level: audible without covering speech. */
    private const val VOLUME = 0.5f
}
