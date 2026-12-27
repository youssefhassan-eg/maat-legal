package com.maat.legal.lawyer.sessions

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.maat.legal.R
import com.maat.legal.data.Db
import com.maat.legal.ui.SessionActivity

/**
 * تنبيه الجلسة على الجهاز: منبّه من نظام أندرويد بيتظبط على وقت الجلسة ناقص المدة اللي المحامي
 * اختارها، ومستقبل بسيط بيطلع الإشعار. مفيش إنترنت ومفيش سيرفر، والمنبّه بيتعاد ظبطه بعد إعادة
 * تشغيل الموبايل من الجلسات المحفوظة.
 *
 * The session reminder on the device: an Android alarm set to the session's time minus the lead the
 * lawyer chose, and a small receiver that raises the notification. No internet and no server, and the
 * alarm is set again after a phone restart from the saved sessions.
 *
 * لو إذن المنبهات الدقيقة مش متاح، بنستخدم تنبيه النظام العادي: ممكن يتأخر دقايق، ومابيمنعش الجلسة
 * إنها تتحفظ. الأهم إن الجلسة موجودة ومكتوبة، والتنبيه بيفضل أحسن من مفيش.
 *
 * When the exact-alarm permission is not available, the normal system alarm is used: it can arrive a
 * few minutes late and it never stops the session from being saved. What matters is that the session
 * is written down, and a reminder that is a little late beats none.
 */
object SessionReminders {

    /** قناة إشعارات الجلسات، منفصلة عن قناة المكالمات والتحديثات. / The sessions channel, apart from calls and updates. */
    const val CHANNEL = "maat_sessions_v1"

    const val EXTRA_ID = "sessionId"
    const val EXTRA_CLIENT = "clientName"
    const val EXTRA_COURT = "court"
    const val EXTRA_DAY = "day"
    const val EXTRA_TIME = "time"

    /** القناة بتتعمل مرة واحدة، والنداء التاني بيرجع على طول. / The channel is made once. */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val channel = NotificationChannel(
            CHANNEL,
            context.getString(R.string.session_notif_channel),
            NotificationManager.IMPORTANCE_HIGH
        )
        channel.description = context.getString(R.string.session_notif_channel_desc)
        channel.enableVibration(true)
        nm.createNotificationChannel(channel)
    }

    private fun requestCode(id: String): Int = id.hashCode()

    private fun flags(): Int =
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun intentFor(context: Context, session: Session): Intent =
        Intent(context, SessionReminderReceiver::class.java).apply {
            putExtra(EXTRA_ID, session.id)
            putExtra(EXTRA_CLIENT, session.clientName)
            putExtra(EXTRA_COURT, session.court)
            putExtra(EXTRA_DAY, session.day)
            putExtra(EXTRA_TIME, session.time)
        }

    private fun pendingFor(context: Context, session: Session): PendingIntent =
        PendingIntent.getBroadcast(context, requestCode(session.id), intentFor(context, session), flags())

    /**
     * بيظبط التنبيه للجلسة، أو بيلغيه لو الجلسة من غير تنبيه أو وقتها فات. أي فشل هنا بيسيب الجلسة
     * زي ما هي: الحفظ حصل قبل النداء ده.
     *
     * Sets the session's reminder, or cancels it when the session has none or its time has passed. Any
     * failure here leaves the session as it is: saving happened before this call.
     */
    fun schedule(context: Context, session: Session, now: Long = System.currentTimeMillis()): Boolean {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val pending = pendingFor(context, session)
        val at = SessionTimes.millisOf(session)
        if (at == null || session.remindMinutes <= 0) {
            // جلسة من غير تنبيه أو وقتها مش مفهوم: مفيش حاجة تتحط، وده مش فشل.
            // No reminder, or a time that cannot be read: nothing to set, and that is not a failure.
            runCatching { alarm.cancel(pending) }
            return true
        }
        val whenAt = SessionTimes.reminderAt(at, session.remindMinutes)
        if (whenAt <= now) {
            runCatching { alarm.cancel(pending) }
            return true
        }
        val exact = Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()
        return try {
            if (exact) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
            }
            true
        } catch (e: SecurityException) {
            // الإذن اتسحب بين الفحص والنداء: تنبيه النظام الهادي بدل ما الجلسة تفضل بلا تنبيه.
            // The permission was withdrawn between the check and the call: the quiet system alarm
            // instead of a session left with no reminder at all.
            runCatching { alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending) }.isSuccess
        }
    }

    /** بيلغي تنبيه جلسة واحدة، قبل حذفها أو بعد ما تفوت. / Cancels one session's reminder. */
    fun cancel(context: Context, id: String) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, SessionReminderReceiver::class.java)
        runCatching { alarm.cancel(PendingIntent.getBroadcast(context, requestCode(id), intent, flags())) }
    }

    /**
     * بيعيد ظبط تنبيهات كل الجلسات الجاية. بيتنادى بعد إعادة تشغيل الموبايل، وعند فتح الجدول، لأن
     * المنبهات بتضيع مع إعادة التشغيل.
     *
     * Sets every coming session's reminder again. Called after a phone restart and when the table
     * opens, because alarms are lost on a restart.
     */
    fun rescheduleAll(context: Context, now: Long = System.currentTimeMillis()) {
        val sessions = runCatching { Db.sessions(context).sessions() }.getOrElse { return }
        for (session in sessions) {
            if (session.remindMinutes > 0) schedule(context, session, now)
        }
    }

    /** إشعار الجلسة: عنوانه ثابت، ونصه بيقول الجلسة لمين وفين وامتى. / The notification's words. */
    fun notify(
        context: Context,
        id: String,
        client: String,
        court: String,
        day: String,
        time: String
    ) {
        ensureChannel(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, SessionActivity::class.java),
            flags()
        )
        val whenLine = SessionText.dayLine(day) + "، " + SessionText.timeLine(time)
        val body = listOf(whenLine, court, client).filter { it.isNotBlank() }.joinToString("، ")
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle(context.getString(R.string.session_notif_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            manager.notify(id.hashCode(), notification)
        } catch (e: SecurityException) {
            // إذن الإشعارات مش متاح: الجلسة محفوظة، والإشعار بيظهر لما الإذن يتفتح.
            // The notification permission is not available: the session is saved, and the
            // notification appears once the permission is on.
        }
    }
}

/**
 * مستقبل التنبيه: بيقرا بيانات الجلسة من الـIntent نفسه، فمابيفتحش قاعدة البيانات في لحظة التنبيه
 * ومابيتأخرش.
 *
 * The reminder receiver: it reads the session's details from the intent itself, so it never opens the
 * database at the reminder's moment and never runs late.
 */
class SessionReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(SessionReminders.EXTRA_ID) ?: return
        SessionReminders.notify(
            context = context,
            id = id,
            client = intent.getStringExtra(SessionReminders.EXTRA_CLIENT).orEmpty(),
            court = intent.getStringExtra(SessionReminders.EXTRA_COURT).orEmpty(),
            day = intent.getStringExtra(SessionReminders.EXTRA_DAY).orEmpty(),
            time = intent.getStringExtra(SessionReminders.EXTRA_TIME).orEmpty()
        )
    }
}

/**
 * بعد إعادة تشغيل الموبايل: المنبهات كلها بتضيع، فبنقرا الجلسات من الجهاز ونعيد ظبطها. القراءة
 * على خيط تاني لأن قاعدة البيانات مابتتفتحش على خيط الواجهة.
 *
 * After a phone restart: every alarm is gone, so the saved sessions are read and their reminders set
 * again. The read runs on another thread, because the database never opens on the UI thread.
 */
class SessionBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                SessionReminders.rescheduleAll(app)
            } catch (e: Throwable) {
                // إعادة الظبط بتتكرر عند فتح الجدول، فالفشل هنا مش نهاية العالم.
                // Setting them again happens when the table opens, so a failure here is not the end.
            } finally {
                pending.finish()
            }
        }.start()
    }
}
