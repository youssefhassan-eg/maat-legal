package com.maat.legal.calls

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.maat.legal.R
import com.maat.legal.ui.CallActivity

/**
 * إشعار المكالمة الجاية: قناة عالية الأهمية، وشاشة كاملة على شاشة القفل، وزرارين «رد» و«رفض» في
 * الإشعار نفسه. القارئ الصوتي بيقرا العنوان والاسم والدور، والزرارين بيوصلوا من غير ما حد يفتح
 * التطبيق.
 *
 * The incoming call notification: a high-importance channel, a full-screen intent on the lock screen,
 * and Answer/Decline actions in the notification itself. The screen reader reads the title, the name
 * and the role, and both buttons work without opening the app.
 */
object CallNotifications {

    /** قناة المكالمات الجاية، منفصلة عن قناة التحديثات. / The incoming call channel, apart from updates. */
    const val CHANNEL_INCOMING = "maat_calls_incoming_v2"

    /** القناة القديمة اللي كانت ليها صوت: بتتشال عشان مايفضلش فيها صوت مع رنة التطبيق. */
    /** The old channel that had a sound: removed so it never rings on top of the app's own ring. */
    private const val CHANNEL_OLD = "maat_calls_incoming"

    /** رقم إشعار المكالمة. / The call notification id. */
    const val ID_INCOMING = 7101

    /** أفعال الشاشة اللي بتوصل من الإشعار. / The screen actions that arrive from the notification. */
    const val ACTION_ACCEPT = "com.maat.legal.calls.ACCEPT"
    const val ACTION_DECLINE = "com.maat.legal.calls.DECLINE"

    /** مفاتيح المكالمة في الـIntent. / The call keys in the intent. */
    const val EXTRA_CALL_ID = "callId"
    const val EXTRA_FROM_UID = "fromUid"
    const val EXTRA_CALLER_NAME = "callerName"
    const val EXTRA_CALLER_ROLE = "callerRole"

    /** مكالمة جماعية، وعدد اللي فيها، ومين كان جوه. / A group call, how many are in it, and who was inside. */
    const val EXTRA_GROUP = "group"
    const val EXTRA_COUNT = "count"
    const val EXTRA_WITH_NAME = "withName"

    private const val REQUEST_FULL_SCREEN = 7201
    private const val REQUEST_ACCEPT = 7202
    private const val REQUEST_DECLINE = 7203

    /** القناة بتتعمل مرة، والنداء التاني بيرجع على طول. / The channel is made once. */
    fun ensureChannel(context: Context) {
        if (android.os.Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // قناة قديمة بصوت: بتتشال، وصوت الإشعار كله بقى من رنة التطبيق نفسها.
        // An old channel with a sound: removed, and the whole notification sound is the app's own ring now.
        try {
            if (nm.getNotificationChannel(CHANNEL_OLD) != null) nm.deleteNotificationChannel(CHANNEL_OLD)
        } catch (e: Throwable) {
            // شيل قناة قديمة: لو مش موجودة أصلاً مفيش حاجة تتشال.
            // Removing an old channel: when it is not there, there is nothing to remove.
        }
        if (nm.getNotificationChannel(CHANNEL_INCOMING) != null) return
        val channel = NotificationChannel(
            CHANNEL_INCOMING,
            context.getString(R.string.call_channel_incoming),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.call_channel_incoming_desc)
            // من غير صوت: الرنة بتاعت التطبيق هي الصوت الوحيد، وإلا كان فيه صوتين مع بعض.
            // No sound: the app's ring is the only sound, otherwise there would be two at once.
            setSound(null, null)
            enableVibration(true)
            setShowBadge(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    /** Intent لشاشة المكالمة، بفعل أو من غيره. / An intent to the call screen, with an action or without. */
    fun intentFor(context: Context, invite: CallInvite, action: String?): Intent =
        Intent(context, CallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (action != null) this.action = action
            putExtra(EXTRA_CALL_ID, invite.callId)
            putExtra(EXTRA_FROM_UID, invite.fromUid)
            putExtra(EXTRA_CALLER_NAME, invite.callerName)
            putExtra(EXTRA_CALLER_ROLE, invite.callerRole)
            putExtra(EXTRA_GROUP, invite.group)
            putExtra(EXTRA_COUNT, invite.count)
            putExtra(EXTRA_WITH_NAME, invite.withName)
        }

    private fun pending(context: Context, invite: CallInvite, action: String?, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            intentFor(context, invite, action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /**
     * يعرض الإشعار. `line` هو اللي بيتقري: الاسم والدور. لو الإشعارات مقفولة على الجهاز بيرجع
     * من غير ما يرمي، عشان المكالمة ماتضيعش بصمت في كراش.
     *
     * Shows the notification. `line` is what gets read: the name and the role. When notifications are
     * off on the device it returns without throwing, so a call never turns into a silent crash.
     */
    fun showIncoming(context: Context, invite: CallInvite, line: String) {
        ensureChannel(context)
        val open = pending(context, invite, null, REQUEST_FULL_SCREEN)
        val accept = pending(context, invite, ACTION_ACCEPT, REQUEST_ACCEPT)
        val decline = pending(context, invite, ACTION_DECLINE, REQUEST_DECLINE)
        val notification = NotificationCompat.Builder(context, CHANNEL_INCOMING)
            .setSmallIcon(R.mipmap.ic_launcher)
            // مكالمة جماعية ليها عنوانها، عشان اللي بيتضاف يعرف إن ده مش اتصال عادي.
            // A group call has its own title, so whoever is added knows it is not a plain call.
            .setContentTitle(
                context.getString(
                    if (invite.group) R.string.call_incoming_group_title else R.string.call_incoming_title
                )
            )
            .setContentText(line)
            .setStyle(NotificationCompat.BigTextStyle().bigText(line))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(0, context.getString(R.string.call_accept), accept)
            .addAction(0, context.getString(R.string.call_decline), decline)
            .build()
        try {
            if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                NotificationManagerCompat.from(context).notify(ID_INCOMING, notification)
            }
        } catch (e: SecurityException) {
            // إشعارات مقفولة: الشاشة الكاملة بتفضل تحاول، ومفيش كراش. / Notifications off: no crash.
        }
    }

    /** يشيل إشعار المكالمة لما ترد أو ترفض أو تقفل، ويسكّت الرنة معاه. / Removes the call notification and stops the ring with it. */
    fun cancel(context: Context) {
        IncomingRing.stop()
        try {
            NotificationManagerCompat.from(context).cancel(ID_INCOMING)
        } catch (e: Throwable) {
            // شيل إشعار المكالمة: لو كان متشال خلاص مفيش حاجة تتشال.
            // Removing the call notification: already removed means nothing left to remove.
        }
    }
}
