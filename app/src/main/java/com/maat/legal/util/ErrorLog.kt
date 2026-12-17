package com.maat.legal.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.maat.legal.lessons.SubmissionService
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A small log of what went wrong inside the app, kept on the device and sent
 * only when the teacher asks for it.
 *
 * It never carries the student's name, email, notes or the text of anything
 * they wrote: only the area of the app, the error type and message, the app
 * version and the device model.
 */
object ErrorLog {

    /** عنوان التواصل اللي المستخدم بيبعت عليه سجل الأخطاء؛ عنوان ظاهر مش دور. */
    fun contactEmail(c: android.content.Context): String =c.getString(com.maat.legal.R.string.contact_email)
    const val COLLECTION = "errorReports"

    private const val FILE_NAME = "error_log.txt"
    private const val MAX_LINES = 60
    private const val MAX_MESSAGE = 400
    private const val MAX_PER_DAY = 20

    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE_NAME)

    /** Catches an uncaught crash, writes it down, then lets Android finish the job as usual.*/
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(app, previous))
    }
    private class Handler(
        private val context: Context,
        private val previous: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            try {
                recordCrash(context, t, e)
            } catch (ignored: Throwable) {
                // السجل نفسه مايوقعش التطبيق: لو الكتابة فشلت، الانهيار بيكمل طريقه عادي.
                // The log never brings the app down: if the write fails, the crash goes on as usual.
            }
            previous?.uncaughtException(t, e)
        }
    }

    private const val TRACE_FILE = "crash_trace.txt"
    private const val MAX_TRACE_CHARS = 6000

    /**
     * Writes the full stack trace of the last crash to its own file, then adds one line to the log
     * that carries the exception type and the top frames, so even the one-line log says where.
     * Plain file writes only: nothing here can depend on Firebase or the network.
     */
    fun recordCrash(context: Context, thread: Thread, e: Throwable) {
        val trace = try { Log.getStackTraceString(e) } catch (x: Throwable) { e.toString() }
        try {
            val head = stamp.format(Date()) + " | thread " + thread.name + " | " +versionName(context) + "\n"
            File(context.applicationContext.filesDir, TRACE_FILE).writeText((head +trace).take(MAX_TRACE_CHARS))
        } catch (x: Throwable) {
            // كتابة أثر الانهيار: فشلها مابيمنعش السطر المختصر اللي بعده.
            // Writing the crash trace: its failure does not stop the one-line entry that follows.
        }
        try {
            var root: Throwable = e
            while (root.cause != null && root.cause !== root) root = root.cause!!
            val frames = root.stackTrace.take(4).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber }
            val line = stamp.format(Date()) + " | crash | " + e.javaClass.simpleName + ": " +(e.message ?: "").replace('\n', ' ').take(120) +
                " | root " + root.javaClass.simpleName + ": " + (root.message ?:"").replace('\n', ' ').take(120) + " | " + frames
            val f = file(context)
            val kept = if (f.exists()) f.readLines().takeLast(MAX_LINES - 1) else emptyList()
            f.writeText((kept + line).joinToString("\n"))
        } catch (x: Throwable) {
            // سطر السجل: فشله مقصود السكوت عنه، السجل مايوقعش التطبيق.
            // The log line: silence is deliberate, the log never brings the app down.
        }
    }

    fun lastCrashTrace(context: Context): String = try {
        val f = File(context.applicationContext.filesDir, TRACE_FILE)
        if (f.exists()) f.readText() else ""
    } catch (x: Throwable) { "" }

    /** One line per problem. Never throws: a broken log must not break the app. */
    fun record(context: Context, area: String, t: Throwable) {
        try {
            val line = stamp.format(Date()) + " | " + area + " | " +
                t.javaClass.simpleName + ": " + (t.message ?: "").replace('\n', ' ').take(MAX_MESSAGE)
            val f = file(context)
            val kept = if (f.exists()) f.readLines().takeLast(MAX_LINES - 1) else emptyList()
            f.writeText((kept + line).joinToString("\n"))
            Log.w("MaatErrorLog", line)
        } catch (e: Throwable) {
            Log.w("MaatErrorLog", "could not write the error log", e)
        }
    }

    /**
     * سطر معلومات مش خطأ، بيتكتب مرة واحدة عند بدء التطبيق، وبيتخطى لو آخر سطر في نفس القسم
     * بيقول نفس الكلام، عشان السجل ميتملاش بنفس السطر كل مرة.
     */
    fun note(context: Context, area: String, text: String) {
        try {
            val body = text.replace('\n', ' ').take(MAX_MESSAGE)
            val f = file(context)
            val kept = if (f.exists()) f.readLines().filter { it.isNotBlank() } else emptyList()
            val prefix = " | " + area + " | "
            val same = kept.lastOrNull { it.contains(prefix) }?.substringAfter(prefix) == body
            if (same) return
            val line = stamp.format(Date()) + prefix + body
            f.writeText((kept.takeLast(MAX_LINES - 1) + line).joinToString("\n"))
            Log.i("MaatErrorLog", line)
        } catch (e: Throwable) {
            Log.w("MaatErrorLog", "could not write the note", e)
        }
    }

    fun recent(context: Context): List<String> = try {
        val f = file(context)
        if (!f.exists()) emptyList() else f.readLines().filter { it.isNotBlank() }.takeLast(MAX_LINES)
    } catch (e: Throwable) {
        emptyList()
    }

    /** The text the teacher reads, and the text that goes into the email draft. */
    fun reportText(context: Context): String {
        val lines = recent(context)
        if (lines.isEmpty()) return ""
        return buildString {
            append("سجل أخطاء ماعت\n")
            append("النسخة: ").append(versionName(context)).append(" (").append(versionCode(context)).append(")\n")
            append("الجهاز: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            append("، أندرويد ").append(Build.VERSION.RELEASE).append("\n\n")
            lines.forEach { append(it).append('\n') }
            val trace = lastCrashTrace(context)
            if (trace.isNotBlank()) append("\nآخر انهيار:\n").append(trace).append('\n')
        }
    }

    fun clear(context: Context) {
        try {
            file(context).delete()
            File(context.applicationContext.filesDir, TRACE_FILE).delete()
        } catch (e: Throwable) {
            // السجل مايوقعش التطبيق، وأي فشل في كتابته بيتساب.
            // The log never brings the app down; a failed write is left alone.
        }
    }
    /**
     * Sends the log to the teacher's mailbox through the phone's own mail app.
     * Nothing is sent until the teacher presses send there.
     */
    fun mailIntent(context: Context): Intent {
        val text = reportText(context)
        return Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:" + Uri.encode(contactEmail(context)))
            putExtra(Intent.EXTRA_SUBJECT, "سجل أخطاء ماعت - " + versionName(context))
            putExtra(Intent.EXTRA_TEXT, if (text.isBlank()) "لا توجد أخطاء مسجلة." else text)
        }
    }

    /** Fields of one report. No name, no email, no note text. */
    fun fields(context: Context, area: String, message: String): Map<String, Any> = mapOf(
        "area" to area,
        "message" to message.take(MAX_MESSAGE),
        "versionCode" to versionCode(context),
        "versionName" to versionName(context),
        "device" to (Build.MANUFACTURER + " " + Build.MODEL),
        "android" to Build.VERSION.RELEASE,
        "uid" to (SubmissionService.backend.currentUser()?.uid ?: "")
    )

    /** At most [MAX_PER_DAY] uploads a day per device, so a loop of errors cannot fill the quota. */
    fun canUpload(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences("maat_error_upload", Context.MODE_PRIVATE)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val storedDay = prefs.getString("day", "")
        val count = if (storedDay == today) prefs.getInt("count", 0) else 0
        return count < MAX_PER_DAY
    }

    private fun countUpload(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences("maat_error_upload", Context.MODE_PRIVATE)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val storedDay = prefs.getString("day", "")
        val count = if (storedDay == today) prefs.getInt("count", 0) else 0
        prefs.edit().putString("day", today).putInt("count", count + 1).apply()
    }

    /** Uploads one report to Firestore. Silent when it fails; the local log stays. */
    fun upload(context: Context, area: String, message: String, done: (Result<Unit>) -> Unit) {
        if (!canUpload(context)) {
            done(Result.failure(IllegalStateException("LIMIT")))
            return
        }
        try {
            SubmissionService.backend.submitErrorReport(fields(context, area, message)) { r ->
                if (r.isSuccess) countUpload(context)
                done(r)
            }
        } catch (e: Throwable) {
            done(Result.failure(e))
        }
    }

    private fun versionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (e: Throwable) {
        ""
    }

    private fun versionCode(context: Context): Int = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
    } catch (e: Throwable) {
        0
    }
}
