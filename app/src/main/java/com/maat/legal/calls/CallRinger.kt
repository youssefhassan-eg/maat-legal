package com.maat.legal.calls

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

/**
 * أصوات الرنين: المتصل بيسمع رنة انتظار زي أي مكالمة، والمستقبل بيسمع رنة التطبيق (`maat_ring`)
 * اللي بتلف لحد ما يرد أو يرفض أو تخلص مدة الانتظار. الصوتين بيقفوا أول ما المكالمة تتوصل أو تتقفل
 * أو تترفض، ومابيفضلوش شغالين في الخلفية.
 *
 * The ringing sounds: the caller hears a ringback like any call, and the callee hears the app's own
 * ring (maat_ring) looping until they answer, decline, or the waiting time is over. Both stop the
 * moment the call connects, ends or is declined, and neither keeps running in the background.
 *
 * رنة المستقبل نفسها في [IncomingRing]، لأنها بتبدأ من الإشعار قبل ما الشاشة تتفتح.
 * The callee's ring itself lives in [IncomingRing], because it starts from the notification before the
 * screen opens.
 */
class CallRinger(context: Context) {

    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var tone: ToneGenerator? = null

    /** كل مرة بنوقف بنزوّد الرقم ده، فأي رنة مستنية بتعرف إنها بقت قديمة ومابتشتغلش. */
    /** Every stop bumps this, so any waiting ring knows it is stale and does not start. */
    private var run = 0

    private val again = object : Runnable {
        override fun run() {
            val generator = tone ?: return
            try {
                generator.startTone(ToneGenerator.TONE_SUP_RINGTONE)
            } catch (e: Throwable) {
                // نغمة الانتظار بتتعاد كل ٣ ثواني؛ لو نغمة واحدة فشلت اللي بعدها بتحاول.
                // The ringback repeats every three seconds; if one tone fails the next one tries again.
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
            // تشغيل النغمة: لو الجهاز رفضها، الرنة الصامتة بتفضل شغالة.
            // Starting the tone: if the device refuses it, the silent ring still runs.
        }
        handler.postDelayed(again, REPEAT_MS)
    }

    /**
     * رنة المستقبل: رنة التطبيق من [IncomingRing]. الشاشة بتناديها كمان لما تتفتح، والنداء التاني
     * مابيعملش حاجة لو الرنة شغالة أصلاً.
     *
     * The callee's ring: the app's ring from [IncomingRing]. The screen calls it too when it opens, and
     * a second call does nothing while the ring is already going.
     */
    fun ring() {
        IncomingRing.start(app)
    }

    /** بيوقف أي صوت شغال أو مستني. آمن يتنده أكتر من مرة. / Stops any sound playing or waiting. */
    fun stop() {
        IncomingRing.stop()
        run++
        handler.removeCallbacksAndMessages(null)
        try {
            tone?.stopTone()
        } catch (e: Throwable) {
            // إيقاف النغمة: لو كانت واقفة خلاص مفيش حاجة تتوقف.
            // Stopping the tone: already stopped means nothing left to stop.
        }
        try {
            tone?.release()
        } catch (e: Throwable) {
            // تحرير النغمة: لو كانت متحررة خلاص مفيش حاجة تتحرر.
            // Releasing the tone: already released means nothing left to release.
        }
        tone = null
    }

    companion object {
        /** كل قد إيه بنعيد نغمة الانتظار، لو الجهاز مابيعيدهاش لوحده. / How often the ringback repeats. */
        private const val REPEAT_MS = 3_000L

        /** مستوى صوت نغمة الانتظار: مسموع من غير ما يزعّق. / The ringback volume: audible, not blaring. */
        private const val VOLUME = 70

    }
}
