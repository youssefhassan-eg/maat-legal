package com.maat.legal.calls

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityManager

/**
 * رنة المكالمة الجاية: `maat_ring` بتتلف من لحظة وصول الإشعار لحد ما حد يرد أو يرفض أو تخلص مدة
 * الانتظار. بتشتغل بسمة USAGE_NOTIFICATION_RINGTONE، يعني بتتبع وضع الصامت ومستوى صوت الرنين بتاع
 * التليفون زي أي رنة مكالمة، وقناة الإشعار نفسها ساكتة عشان مايبقاش فيه صوتين.
 *
 * The incoming call ring: maat_ring loops from the moment the notification arrives until somebody
 * answers, declines, or the waiting time is over. It plays with USAGE_NOTIFICATION_RINGTONE, so it
 * follows silent mode and the phone's own ring volume like any call, and the notification channel
 * itself is silent so there are never two sounds at once.
 *
 * ولو قارئ الشاشة شغال، الرنة بتتأخر شوية عشان الاسم يتقال الأول: الاسم الأول وبعدين الرنة، مش
 * الاتنين فوق بعض.
 *
 * When a screen reader is on, the ring starts a moment later so the name is read first: the name
 * first, then the ring, instead of both at once.
 */
object IncomingRing {

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var started = false

    /** كل مرة بنوقف بنزوّد الرقم ده، فأي رنة مستنية بتعرف إنها بقت قديمة ومابتشتغلش. */
    /** Every stop bumps this, so any waiting ring knows it is stale and does not start. */
    private var run = 0

    private val timeUp = Runnable { stop() }

    /**
     * بتبدّي الرنة. آمنة لو اتندهت أكتر من مرة: لو شغالة مابتتكررش، ولو لسه مستنية مابيتعملش
     * انتظار تاني.
     *
     * Starts the ring. Safe to call more than once: a ring already playing does not restart, and one
     * already waiting does not wait twice.
     */
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val mine = ++run
        val wait = if (readerOn(app)) READER_DELAY_MS else 0L
        handler.postDelayed({
            if (mine == run && started) play(app)
        }, wait)
    }

    private fun play(context: Context) {
        val recorder = hook
        if (recorder != null) {
            recorder(true)
            CallRingtones.startVibration(context)
            handler.removeCallbacks(timeUp)
            handler.postDelayed(timeUp, RING_MAX_MS)
            return
        }
        try {
            val sound = MediaPlayer()
            sound.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            // الرنة اللي الطالب اختارها، ولو الملف اتشال من التليفون بعد الاختيار بترجع لرنة التطبيق.
            // The ring the student chose, and if that file left the phone after the choice it falls
            // back to the app's own ring.
            sound.setDataSource(context, CallRingtones.uri(context))
            sound.isLooping = true
            sound.prepare()
            sound.start()
            player = sound
            CallRingtones.startVibration(context)
        } catch (e: Throwable) {
            player = null
        }
        // الرنة مابتفضلش شغالة أكتر من مدة الانتظار، حتى لو محدش رد ولا قفل: بعدها المكالمة بتبقى
        // خلصت من ناحية اللي بيرن عليه.
        // The ring never runs past the waiting time, even when nobody answers or ends: after that the
        // call is over as far as the person being rung is concerned.
        handler.removeCallbacks(timeUp)
        handler.postDelayed(timeUp, RING_MAX_MS)
    }

    /** بتوقف أي رنة شغالة أو مستنية. آمنة تتنده أكتر من مرة. / Stops any ring playing or waiting. Idempotent. */
    fun stop() {
        run++
        started = false
        handler.removeCallbacksAndMessages(null)
        // الهزّ بيمشي مع الرنة: وقفت الرنة، وقف الهزّ.
        // The shake goes with the ring: the ring stops, the shake stops.
        CallRingtones.stopVibration()
        val playing = player
        player = null
        val recorder = hook
        if (recorder != null) recorder(false)
        if (playing == null) return
        try {
            playing.stop()
        } catch (e: Throwable) {
            // إيقاف الرنة: لو كانت واقفة خلاص مفيش حاجة تتوقف.
            // Stopping the ring: already stopped means nothing left to stop.
        }
        try {
            playing.release()
        } catch (e: Throwable) {
            // تحرير مشغل الرنة: لو كان متحرر خلاص مفيش حاجة تتحرر.
            // Releasing the ring player: already released means nothing left to release.
        }
    }

    /** شغالة دلوقتي؟ / Is it ringing now? */
    fun isStarted(): Boolean = started

    /** قارئ الشاشة شغال؟ / Is a screen reader on? */
    private fun readerOn(context: Context): Boolean = try {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        manager?.isEnabled == true && manager.isTouchExplorationEnabled
    } catch (e: Throwable) {
        false
    }

    /** للتستات: بدل ما تشغّل صوت حقيقي، بتسجّل بدء الرنة ووقفها. / For tests: records start and stop instead of playing. */
    internal var hook: ((Boolean) -> Unit)? = null

    /** تأخير الرنة لما قارئ الشاشة شغال، عشان الاسم يتقال الأول. / The ring's delay when a reader is on. */
    private const val READER_DELAY_MS = 1_500L

    /** أقصى مدة رنة: نفس مدة انتظار الرنين في المكالمة (٩٥ ثانية). / Longest ring: the call's own ring time. */
    private const val RING_MAX_MS = 95_000L
}
