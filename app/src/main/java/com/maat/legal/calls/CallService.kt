package com.maat.legal.calls

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.maat.legal.R
import com.maat.legal.ui.CallActivity

/**
 * المكالمة الشغالة: خدمة في المقدمة بنوع «مايك»، عشان المكالمة تكمل والشاشة مقفولة أو التطبيق في
 * الخلفية. من غيرها أندرويد بيقطع المايك على أي تطبيق مش في المقدمة، والمكالمة بتفضل شغالة والطرف
 * التاني مش سامع حاجة.
 *
 * The live call: a foreground service with the microphone type, so the call carries on with the
 * screen off or the app in the background. Without it Android cuts the microphone of any app that is
 * not in front, and the call stays up while the other side hears nothing.
 *
 * والإشعار فيه زرار «إنهاء المكالمة» بيقفل المكالمة من غير ما حد يفتح التطبيق، والقارئ الصوتي
 * بيقري عنوانه ونصه والزرار باسمه.
 *
 * The notification carries an "End the call" button that ends the call without opening the app, and
 * the screen reader reads its title, its text and the button by name.
 */
class CallService : Service() {

    private var lock: PowerManager.WakeLock? = null
    private var peer = ""

    /** معرّف المكالمة اللي الإشعار بيفتحها. / The call the notification opens. */
    private var call = ""

    private val handler = Handler(Looper.getMainLooper())

    /**
     * القفل بيتجدد طول ما الخدمة شغالة، بنفس طريقة خدمة التسجيل: القفل الثابت ممكن يخلص في مكالمة
     * طويلة، وساعتها النظام يقتل العملية في نص المكالمة.
     *
     * The lock is renewed while the service runs, the same way the recording service does it: a fixed
     * lock can run out during a long call, and the system then kills the process mid-call.
     */
    private val renew = object : Runnable {
        override fun run() {
            try {
                lock?.acquire(RENEW_MS)
            } catch (e: Throwable) {
                // تجديد قفل التشغيل: لو فشل، القفل القديم لسه شغال لحد اللفة الجاية.
                // Renewing the wake lock: if it fails, the old lock still holds until the next renew.
            }
            if (running) handler.postDelayed(this, RENEW_MS / 2L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_END) {
            // الزرار في الإشعار: المكالمة بتتقفل من غير ما الشاشة تفتح.
            // The notification button: the call ends without the screen opening.
            try {
                endRequest?.invoke()
            } catch (e: Throwable) {
                // قفل المكالمة من زرار الإشعار: لو فشل، الشاشة لسه بتقفلها.
                // Ending the call from the notification button: if it fails, the screen still ends it.
            }
            return START_NOT_STICKY
        }
        peer = intent?.getStringExtra(EXTRA_PEER).orEmpty()
        call = intent?.getStringExtra(EXTRA_CALL).orEmpty()
        val notification = try {
            build()
        } catch (e: Throwable) {
            null
        }
        if (notification == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Throwable) {
            // النظام رفض الخدمة (إذن أو حدود خلفية): المكالمة نفسها شغالة في الشاشة، اللي بيضيع هو
            // إنها تفضل شغالة والشاشة مقفولة.
            // The system refused the service (a permission or background limit): the call itself is
            // still up in the screen, what is lost is it surviving with the screen off.
            com.maat.legal.util.ErrorLog.record(this, "call_service", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (lock == null) {
            val power = getSystemService(Context.POWER_SERVICE) as? PowerManager
            lock = power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "maat:call")?.apply {
                setReferenceCounted(false)
                try {
                    acquire(RENEW_MS)
                } catch (e: Throwable) {
                    // قفل التشغيل: لو فشل، المكالمة بيكمل والشاشة مفتوحة.
                    // The wake lock: if it fails, the call goes on while the screen is on.
                }
            }
            handler.removeCallbacks(renew)
            handler.postDelayed(renew, RENEW_MS / 2L)
        }
        running = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(renew)
        try {
            lock?.release()
        } catch (e: Throwable) {
            // تحرير قفل التشغيل: لو كان متحرر خلاص مفيش حاجة تتحرر.
            // Releasing the wake lock: already released means nothing left to release.
        }
        lock = null
        super.onDestroy()
    }

    /** الإشعار: عنوانه اسم الطرف التاني، ونصه بيقول إن المكالمة شغالة، وزرار بيقفلها. */
    /** The notification: the other side's name as the title, a line saying the call is up, and an end button. */
    private fun build(): Notification {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    getString(R.string.call_service_channel),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.call_service_channel_desc)
                    setShowBadge(false)
                }
            )
        }
        // الإشعار بيفتح شاشة المكالمة بمعرّفها، فاللي بيدوس عليه بيرجع للمكالمة الشغالة نفسها
        // بدل شاشة مكالمة بايظة.
        // The notification opens the call screen with the call's id, so tapping it goes back to the
        // live call itself instead of a screen for a call that is not there.
        val open = Intent(this, CallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(CallNotifications.EXTRA_CALL_ID, call)
        }
        val openPending = PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val endIntent = Intent(this, CallService::class.java).apply { action = ACTION_END }
        val endPending = PendingIntent.getService(
            this,
            REQUEST_END,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val who = peer.ifBlank { getString(R.string.call_someone) }
        val line = getString(R.string.call_service_text)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.call_service_title, who))
            .setContentText(line)
            .setStyle(NotificationCompat.BigTextStyle().bigText(line))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .addAction(0, getString(R.string.call_service_end), endPending)
            .build()
    }

    companion object {
        /** قناة المكالمة الشغالة، منفصلة عن قناة المكالمة الجاية. / The live call channel, apart from the incoming one. */
        private const val CHANNEL = "maat_calls_active"

        /** رقم إشعار المكالمة الشغالة. / The live call notification id. */
        private const val NOTIFICATION_ID = 7102

        private const val REQUEST_OPEN = 7301
        private const val REQUEST_END = 7302

        /** كل تجديد بيدّي عشر دقايق، وبيتجدد كل خمسة. / Each renewal lasts ten minutes, renewed every five. */
        private const val RENEW_MS = 10L * 60L * 1000L

        /** فعل زرار «إنهاء المكالمة» في الإشعار. / The notification's end button action. */
        const val ACTION_END = "com.maat.legal.calls.END_FROM_NOTIFICATION"

        private const val EXTRA_PEER = "peer"

        /** معرّف المكالمة في الـIntent. / The call's id in the intent. */
        private const val EXTRA_CALL = "callId"

        /**
         * اللي بيتنده لما زرار الإشعار يتداس. الشاشة بتحطه طول المكالمة وبتشيله لما تقفل، فمفيش
         * مكالمة بتتقفل بعد ما تكون خلصت.
         *
         * Called when the notification's button is pressed. The screen sets it for the length of the
         * call and clears it when the call is over, so nothing ends a call that already ended.
         */
        @Volatile
        var endRequest: (() -> Unit)? = null

        @Volatile
        var running = false
            private set

        /** بتشغّل الخدمة على المكالمة اللي شغالة. / Starts the service for the live call. */
        fun start(c: Context, callId: String, peer: String) {
            try {
                ContextCompat.startForegroundService(
                    c,
                    Intent(c, CallService::class.java)
                        .putExtra(EXTRA_PEER, peer)
                        .putExtra(EXTRA_CALL, callId)
                )
            } catch (e: Throwable) {
                com.maat.legal.util.ErrorLog.record(c, "call_service_start", e)
            }
        }

        /** بتوقف الخدمة. آمنة لو كانت واقفة. / Stops the service. Safe when it is not running. */
        fun stop(c: Context) {
            try {
                c.stopService(Intent(c, CallService::class.java))
            } catch (e: Throwable) {
                // إيقاف خدمة المكالمة: آمنة لو كانت واقفة أصلاً.
                // Stopping the call service: safe when it is not running.
            }
        }
    }
}
