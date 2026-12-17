package com.maat.legal.record

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.maat.legal.R

/**
 * Keeps a lecture recording alive while the screen is off.
 *
 * A recorder that runs only while its screen is in front is the one defect that silently ruins a
 * lecture: the phone locks, the system reclaims the app, and the file stops. This service runs in
 * the foreground with a microphone type, holds a partial wake lock for the length of the recording,
 * and shows a notification whose tap brings the recording screen back. It starts when recording
 * starts and stops when the recording is saved.
 */
class RecordingService : Service() {

    private var lock: PowerManager.WakeLock? = null

    /**
     * القفل بيتجدد طول ما الخدمة شغالة، لأن مدة التسجيل القصوى بتحسب وقت التسجيل بس،
     * والإيقاف المؤقت ممكن يطول لحد ما قفل ثابت ينتهي والتسجيل يموت في الخلفية.
     * The lock is renewed while the service runs: the recording cap counts recording time only,
     * so a long pause could outlast a fixed lock and let a background recording be killed.
     */
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val renew = object : Runnable {
        override fun run() {
            try { lock?.acquire(RENEW_MS) } catch (e: Throwable) {
                // تجديد قفل التشغيل: لو فشل، القفل القديم لسه شغال لحد ما يجدد في اللفة الجاية.
                // Renewing the wake lock: if it fails, the old lock still holds until the next renew.
            }
            if (running) handler.postDelayed(this, RENEW_MS / 2)
        }
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
        } catch (e: Throwable) {
            // The system refused a foreground service (permission or background limits). The
            // recording itself keeps going in the screen; only the keep-alive is lost.
            com.maat.legal.util.ErrorLog.record(this, "rec_service", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (lock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            lock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "maat:recording")?.apply {
                setReferenceCounted(false)
                try { acquire(RENEW_MS) } catch (e: Throwable) {
                    // قفل التشغيل: لو فشل، التسجيل بيكمل والشاشة مفتوحة.
                    // The wake lock: if it fails, recording goes on while the screen is on.
                }
            }
            handler.removeCallbacks(renew)
            handler.postDelayed(renew, RENEW_MS / 2)
        }
        running = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(renew)
        try { lock?.release() } catch (e: Throwable) {
            // تحرير قفل التشغيل: لو كان متحرر خلاص مفيش حاجة تتحرر.
            // Releasing the wake lock: already released means nothing left to release.
        }
        lock = null
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as?NotificationManager
            manager?.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.rec_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
                    description = getString(R.string.rec_channel_desc)
                    setShowBadge(false)
                }
            )
        }
        val open = Intent(this, com.maat.legal.ui.RecorderActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.rec_notif_title))
            .setContentText(getString(R.string.rec_notif_text))
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val CHANNEL = "recording"
        private const val NOTIFICATION_ID = 4310
        /** كل تجديد بيدّي عشر دقايق، وبيتجدد كل خمسة، فمفيش لحظة القفل فيها منتهي. */
        private const val RENEW_MS = 10L * 60L * 1000L

        @Volatile var running = false; private set

        fun start(c: Context) {
            try { ContextCompat.startForegroundService(c, Intent(c, RecordingService::class.java)) } catch (e: Throwable) {
                com.maat.legal.util.ErrorLog.record(c, "rec_service", e)
            }
        }

        fun stop(c: Context) {
            try { c.stopService(Intent(c, RecordingService::class.java)) } catch (e:Throwable) {
                // إيقاف الخدمة: آمنة لو كانت واقفة أصلاً.
                // Stopping the service: safe when it is not running.
            }
        }
    }
}
