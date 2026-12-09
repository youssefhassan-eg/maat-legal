package com.maat.legal.calls

import android.content.Context
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityManager

/**
 * أصوات الرنين: المتصل بيسمع رنة انتظار زي أي مكالمة، والمستقبل بيسمع رنة الموبايل نفسها. الصوتين
 * بيقفوا أول ما المكالمة تتوصل أو تتقفل أو تترفض، ومابيفضلوش شغالين في الخلفية.
 *
 * The ringing sounds: the caller hears a ringback like any call, and the callee hears the phone's own
 * ringtone. Both stop the moment the call connects, ends or is declined, and neither keeps running
 * in the background.
 *
 * ولو قارئ الشاشة شغال، رنة المستقبل بتتأخر شوية عشان ما تقطعش الاسم وهو بيتقال: الاسم الأول وبعدين
 * الرنة، مش الاتنين فوق بعض.
 *
 * When the screen reader is on, the callee's ring starts a moment later so it does not cut across the
 * name being read out: the name first, then the ring, instead of both at once.
 */
class CallRinger(context: Context) {

    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var tone: ToneGenerator? = null
    private var ringtone: Ringtone? = null

    /** كل مرة بنوقف بنزوّد الرقم ده، فأي رنة مستنية بتعرف إنها بقت قديمة ومابتشتغلش. */
    /** Every stop bumps this, so any waiting ring knows it is stale and does not start. */
    private var run = 0

    private val again = object : Runnable {
        override fun run() {
            val generator = tone ?: return
            try {
                generator.startTone(ToneGenerator.TONE_SUP_RINGTONE)
            } catch (e: Throwable) {
            }
            handler.postDelayed(this, REPEAT_MS)
        }
    }

    /** رنة المتصل وهو بيرن: نغمة انتظار. / The caller's ringback while it rings. */
    fun ringback() {
        stop()
        run++
        try {
            tone = ToneGenerator(AudioManager.STREAM_MUSIC, VOLUME)
        } catch (e: Throwable) {
            tone = null
            return
        }
        try {
            tone?.startTone(ToneGenerator.TONE_SUP_RINGTONE)
        } catch (e: Throwable) {
        }
        handler.postDelayed(again, REPEAT_MS)
    }

    /** رنة المستقبل: رنة الموبايل. / The callee's ring: the phone's ringtone. */
    fun ring() {
        stop()
        if (readerOn()) {
            // الاسم بيتقال الأول، والرنة بعده: مش الاتنين فوق بعض.
            // The name is said first and the ring follows, instead of both at once.
            val mine = ++run
            handler.postDelayed({
                if (mine == run) startRingtone()
            }, READER_DELAY_MS)
        } else {
            run++
            startRingtone()
        }
    }

    /** رنة الموبايل نفسها، أو نغمة انتظار لو الجهاز مالوش رنة. / The phone's own ringtone, or a tone when it has none. */
    private fun startRingtone() {
        val played = try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val sound = RingtoneManager.getRingtone(app, uri)
            if (sound == null) {
                false
            } else {
                if (Build.VERSION.SDK_INT >= 28) sound.isLooping = true
                sound.play()
                ringtone = sound
                true
            }
        } catch (e: Throwable) {
            false
        }
        if (!played) fallbackTone()
    }

    /** بيوقف أي صوت شغال أو مستني. آمن يتنده أكتر من مرة. / Stops any sound playing or waiting. */
    fun stop() {
        run++
        handler.removeCallbacksAndMessages(null)
        try {
            tone?.stopTone()
        } catch (e: Throwable) {
        }
        try {
            tone?.release()
        } catch (e: Throwable) {
        }
        tone = null
        try {
            ringtone?.stop()
        } catch (e: Throwable) {
        }
        ringtone = null
    }

    /** مفيش رنة موبايل على الجهاز: نغمة انتظار بدالها بدل ما الرنين يبقى ساكت. */
    /** No ringtone on the device: a ringback instead, so the ringing is never silent. */
    private fun fallbackTone() {
        try {
            tone = ToneGenerator(AudioManager.STREAM_MUSIC, VOLUME)
        } catch (e: Throwable) {
            tone = null
            return
        }
        try {
            tone?.startTone(ToneGenerator.TONE_SUP_RINGTONE)
        } catch (e: Throwable) {
        }
        handler.postDelayed(again, REPEAT_MS)
    }

    /** قارئ الشاشة شغال؟ / Is a screen reader on? */
    private fun readerOn(): Boolean = try {
        val manager = app.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        manager?.isEnabled == true && manager.isTouchExplorationEnabled
    } catch (e: Throwable) {
        false
    }

    companion object {
        /** كل قد إيه بنعيد نغمة الانتظار، لو الجهاز مابيعيدهاش لوحده. / How often the ringback repeats. */
        private const val REPEAT_MS = 3_000L

        /** مستوى صوت نغمة الانتظار: مسموع من غير ما يزعّق. / The ringback volume: audible, not blaring. */
        private const val VOLUME = 70

        /** تأخير الرنة لما قارئ الشاشة شغال، عشان الاسم يتقال الأول. / The ring's delay when a reader is on. */
        private const val READER_DELAY_MS = 1_500L
    }
}
