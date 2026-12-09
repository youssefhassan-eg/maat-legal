package com.maat.legal.calls

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/**
 * وضع الصوت وقت المكالمة: وضع الاتصال (MODE_IN_COMMUNICATION) عشان النظام يشغّل إلغاء الصدى
 * ويوجّه الصوت صح، وسماعة الأذن كبداية مع تبديل للسماعة الخارجية، وتركيز الصوت. [release] بيرجّع
 * كل حاجة زي ما كانت، وبيتنده أول ما المكالمة تخلص أو تفشل.
 *
 * The audio mode during a call: communication mode (MODE_IN_COMMUNICATION) so the system runs echo
 * cancellation and routes the sound properly, the earpiece to begin with and a switch to the
 * loudspeaker, and audio focus. [release] puts everything back as it was, and is called the moment
 * the call ends or fails.
 */
class AudioRouter(context: Context) {

    private val audio: AudioManager? =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var savedMode = AudioManager.MODE_NORMAL
    private var savedSpeaker = false
    private var focus: AudioFocusRequest? = null
    private var active = false
    private var users = 0

    /** السماعة الخارجية شغالة؟ / Is the loudspeaker on? */
    var speakerOn: Boolean = false
        private set

    /**
     * بيدخل وضع المكالمة. بيتنده مرة لكل leg، ووضع الصوت بيفضل شغال لحد ما آخر leg يخرج، لأن المايك
     * واحد والسماعة واحدة مهما كان عدد اللي في المكالمة.
     *
     * Enters call mode. It is called once per leg, and the audio mode stays on until the last leg
     * leaves, because there is one microphone and one speaker however many people are in the call.
     */
    @Suppress("DEPRECATION")
    fun begin() {
        val am = audio ?: return
        users++
        if (active) return
        active = true
        savedMode = am.mode
        savedSpeaker = am.isSpeakerphoneOn
        if (Build.VERSION.SDK_INT >= 26) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .build()
            focus = request
            am.requestAudioFocus(request)
        } else {
            am.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        }
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        // سماعة الأذن أول ما المكالمة تبدأ، والمستخدم هو اللي يختار الخارجية.
        // The earpiece when the call starts; the person chooses the loudspeaker.
        am.isSpeakerphoneOn = false
        speakerOn = false
    }

    /** بيبدّل السماعة الخارجية. بيرجّع الحالة الجديدة. / Switches the loudspeaker; returns the new state. */
    @Suppress("DEPRECATION")
    fun setSpeaker(on: Boolean): Boolean {
        val am = audio ?: return false
        if (!active) return false
        am.isSpeakerphoneOn = on
        speakerOn = on
        return on
    }

    /** بيرجّع الوضع الطبيعي والسماعة وتركيز الصوت لما آخر leg يخرج. / Restores everything when the last leg leaves. */
    @Suppress("DEPRECATION")
    fun release() {
        val am = audio ?: return
        if (users > 0) users--
        if (users > 0 || !active) return
        active = false
        am.isSpeakerphoneOn = savedSpeaker
        am.mode = savedMode
        if (Build.VERSION.SDK_INT >= 26) {
            focus?.let { am.abandonAudioFocusRequest(it) }
        } else {
            am.abandonAudioFocus(null)
        }
        focus = null
        speakerOn = false
    }
}
