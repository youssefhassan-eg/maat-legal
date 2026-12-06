package com.maat.legal.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.maat.legal.R

/**
 * One local notification when a newer release is published, once for each version code.
 *
 * No server and no background timer: the check runs when the app is opened or when the user taps
 * "check for updates", and nothing is posted when the phone is offline. The notification is written
 * for a screen reader: a short title, and one line saying what tapping does.
 */
object UpdateNotifier {
    private const val CHANNEL_ID = "updates"
    private const val PREFS = "maat_update_notice"

    /** True when this version has already been announced, so it is never announced twice. */
    fun alreadyNotified(c: Context, versionCode: Int): Boolean =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("notified_$versionCode", false)

    /** Tests only: forget what has been announced. */
    fun clearForTests(c: Context) { c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit() }

    fun releasePageUrl(info: ReleaseInfo): String =

"https://github.com/${UpdateChecker.OWNER}/${UpdateChecker.REPO}/releases/tag/${info.tag}"

    /**
     * Posts the notification for [info] unless it was posted before. Returns false when nothing was
     * posted, either because it is not new or because the phone will not show notifications, so the
     * caller can fall back to a dialog.
     */
    fun notifyIfNew(c: Context, info: ReleaseInfo?): Boolean {
        if (info == null) return false
        if (alreadyNotified(c, info.versionCode)) return false
        val manager = c.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (Build.VERSION.SDK_INT >= 33 && !manager.areNotificationsEnabled()) return false
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    c.getString(R.string.update_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = c.getString(R.string.update_channel_desc)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
            val open = Intent(Intent.ACTION_VIEW, Uri.parse(releasePageUrl(info))).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pending = PendingIntent.getActivity(
                c, info.versionCode, open,
                PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
            )
            val n: Notification = NotificationCompat.Builder(c, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(c.getString(R.string.update_notif_title))
                .setContentText(c.getString(R.string.update_notif_text))

.setStyle(NotificationCompat.BigTextStyle().bigText(c.getString(R.string.update_notif_text)))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .build()
            manager.notify(info.versionCode, n)
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("notified_${info.versionCode}", true).apply()
            return true
        } catch (e: Throwable) {
            return false
        }
    }
}
