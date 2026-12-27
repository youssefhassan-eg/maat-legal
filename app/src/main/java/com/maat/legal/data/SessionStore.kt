package com.maat.legal.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.maat.legal.lawyer.sessions.Session
import com.maat.legal.lawyer.sessions.SessionDraft
import java.util.UUID

/**
 * جدول الجلسات على الجهاز: إضافة وتعديل وحذف وقراءة. منفصل عن أرشيف الموكلين عن قصد: ده جدول
 * مواعيد بيتقرا كل مرة الشاشة تفتح، ومكانه مع نفسه أوضح من إنه يتحط وسط دوال الموكلين والقضايا.
 *
 * The session table on the device: add, edit, delete and read. Kept apart from the client archive on
 * purpose: this is a schedule read every time the screen opens, and it sits better on its own than in
 * the middle of the client and case functions.
 *
 * كل حاجة هنا محلية: مفيش مزامنة ولا كتابة على فايرستور.
 * Everything here is local: no sync and nothing written to Firestore.
 */
class SessionStore(base: Context) {

    private val context: Context = base.applicationContext

    // الاتصال بيتاخد من MaatDatabase كل مرة، فتصفير الـsingleton في الاختبارات مابيسيبش مقبض قديم.
    // The connection comes from MaatDatabase every time, so a reset singleton in tests leaves no
    // stale handle behind.
    private val connection: MaatDatabase get() = MaatDatabase.getInstance(context)

    /**
     * كل الجلسات بترتيب التاريخ والوقت. الترتيب اللي بيحط الجاي الأول بيتم في [SessionTimes.ordered]،
     * لأن ده قرار عرض بيتحسب من ساعة الجهاز كل مرة.
     *
     * Every session in day and time order. Putting the coming ones first happens in
     * [SessionTimes.ordered], because that is a display decision computed from the device clock each
     * time.
     */
    fun sessions(): List<Session> {
        val rows = ArrayList<Session>()
        connection.readableDatabase.rawQuery(
            "SELECT id, client_id, client_name, court, day, time, note, remind_minutes, updated_at " +
                "FROM lawyer_sessions ORDER BY day, time",
            null
        ).use { c ->
            while (c.moveToNext()) rows += read(c)
        }
        return rows
    }

    /** جلسة واحدة بمعرّفها، أو null لو اتشالت. / One session by its id, or null once it is gone. */
    fun session(id: String): Session? {
        connection.readableDatabase.rawQuery(
            "SELECT id, client_id, client_name, court, day, time, note, remind_minutes, updated_at " +
                "FROM lawyer_sessions WHERE id = ? LIMIT 1",
            arrayOf(id)
        ).use { c ->
            if (!c.moveToFirst()) return null
            return read(c)
        }
    }

    /**
     * إضافة جلسة من الطلب اللي اتكتب على الشاشة. الموكل والملاحظة اختياريين، والتاريخ والوقت
     * والمحكمة بيتحققوا في الشاشة قبل النداء.
     *
     * Adds a session from the draft written on the screen. The client and the note are optional; the
     * day, the time and the court are checked on the screen before this call.
     */
    fun add(draft: SessionDraft, now: Long = System.currentTimeMillis()): String {
        val id = UUID.randomUUID().toString()
        val db = connection.writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("id", id)
                put("client_id", linkedClientIdIn(db, draft.clientId))
                put("client_name", draft.clientName.trim())
                put("court", draft.court.trim())
                put("day", draft.day.trim())
                put("time", draft.time.trim())
                put("note", draft.note)
                put("remind_minutes", draft.remindMinutes)
                put("created_at", now)
                put("updated_at", now)
            }
            db.insertWithOnConflict("lawyer_sessions", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return id
    }

    /** تعديل جلسة: نفس الخانات، والوقت اللي اتغيّر بيتغيّر معاه التنبيه. / A session edit; a new time brings a new reminder. */
    fun update(id: String, draft: SessionDraft, now: Long = System.currentTimeMillis()): Boolean {
        val db = connection.writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("client_id", linkedClientIdIn(db, draft.clientId))
                put("client_name", draft.clientName.trim())
                put("court", draft.court.trim())
                put("day", draft.day.trim())
                put("time", draft.time.trim())
                put("note", draft.note)
                put("remind_minutes", draft.remindMinutes)
                put("updated_at", now)
            }
            val changed = db.update("lawyer_sessions", values, "id = ?", arrayOf(id)) > 0
            db.setTransactionSuccessful()
            return changed
        } finally {
            db.endTransaction()
        }
    }

    /**
     * معرّف الموكل اللي بيتكتب فعلًا: لو الملف مش في الأرشيف بيتكتب فاضي، والفحص والكتابة في نفس
     * المعاملة، فمفيش فجوة بين قراءة المعرّف وكتابته لو شاشتين بيحفظوا في نفس اللحظة.
     *
     * The client id that is actually written: an id whose file is not in the archive becomes empty,
     * and the check and the write share one transaction, so there is no gap between reading the id
     * and writing it when two screens save at the same moment.
     */
    private fun linkedClientIdIn(db: SQLiteDatabase, clientId: String): String {
        if (clientId.isEmpty()) return ""
        val exists = db.rawQuery(
            "SELECT 1 FROM lawyer_clients WHERE id = ? LIMIT 1",
            arrayOf(clientId)
        ).use { it.moveToFirst() }
        return if (exists) clientId else ""
    }

    fun delete(id: String) {
        connection.writableDatabase.delete("lawyer_sessions", "id = ?", arrayOf(id))
    }

    /** صف واحد من نتيجة الاستعلام. / One row of the query's result. */
    private fun read(c: android.database.Cursor): Session = Session(
        id = c.getString(0),
        clientId = c.getString(1),
        clientName = c.getString(2),
        court = c.getString(3),
        day = c.getString(4),
        time = c.getString(5),
        note = c.getString(6),
        remindMinutes = c.getInt(7),
        updatedAt = c.getLong(8)
    )
}
