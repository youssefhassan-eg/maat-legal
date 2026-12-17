package com.maat.legal.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.maat.legal.MainActivity
import com.maat.legal.R
import com.maat.legal.calls.CallPush
import com.maat.legal.calls.DeviceTokens

/**
 * Shows a notification when an update message arrives while the app is open. In the background the system shows it.
 *
 * وبيستقبل المكالمات الجاية كمان: فايربيز بيسمح بخدمة واحدة بس لحدث الرسايل، فالمكالمة بتعدي من هنا
 * وتتحول لإشعار مكالمة، وتوكن الجهاز بيتكتب من جديد لما فايربيز يبدّله.
 *
 * It also receives incoming calls: Firebase allows one service for the messaging event, so a call
 * comes through here and turns into a call notification, and the device token is rewritten when
 * Firebase rotates it.
 */
class UpdateMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        // المكالمة الجاية الأول: لو الرسالة من نوع call بتتحول لإشعار مكالمة وبس، والتحديثات زي ما هي.
        // An incoming call first: a message of type call becomes a call notification and nothing else,
        // and updates keep working exactly as before.
        if (CallPush.handle(this, message.data)) return
        val title = message.notification?.title ?: message.data["title"] ?:getString(R.string.update_dialog_title)
        val body = message.notification?.body ?: message.data["body"] ?: return
        show(this, title, body)
    }

    /** فايربيز بدّل توكن الجهاز: الـWorker لازم يعرف التوكن الجديد. / Firebase rotated the token. */
    override fun onNewToken(token: String) {
        DeviceTokens.onNewToken(this, token)
    }

    companion object {
        const val CHANNEL = "maat_updates"
        fun show(context: Context, title: String, body: String) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.notif_channel_updates), NotificationManager.IMPORTANCE_DEFAULT))
            }
            val openIntent = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_FROM_UPDATE, true)
            val open = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = NotificationCompat.Builder(context, CHANNEL)

.setSmallIcon(R.mipmap.ic_launcher).setContentTitle(title).setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(open).setAutoCancel(true).build()
            nm.notify(7001, n)
        }
    }
}
