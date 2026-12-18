package com.maat.legal.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.maat.legal.lawyer.CaseFile
import com.maat.legal.lawyer.CaseRow
import com.maat.legal.lawyer.ClientCodes
import com.maat.legal.lawyer.ClientFile
import com.maat.legal.lawyer.ClientRow
import com.maat.legal.lawyer.deadlines.CivilDates
import com.maat.legal.lawyer.sessions.Session
import com.maat.legal.lawyer.sessions.SessionTimes
import com.maat.legal.util.ArabicTextNormalizer
import java.util.UUID

/**
 * أرشيف المحامي: الموكلين وقضاياهم ونوتاتهم، على الجهاز بس.
 *
 * The lawyer's archive: clients, their cases and their notes, on the device only.
 *
 * كل حاجة هنا محلية عن قصد: مفيش مزامنة ولا كتابة على فايرستور، وده قرار ١٣ ديسمبر ٢٠٢٦ — بيانات
 * الموكلين الحقيقية مابتطلعش من التليفون، وأي مزامنة بعد كده محتاجة قرار منفصل وتصميم عزل حسابات.
 *
 * Everything here is local on purpose: no sync and nothing written to Firestore, which is the
 * decision of 13 December 2026 — real client data does not leave the phone, and any later sync
 * needs its own decision and an account-isolation design.
 *
 * الكود ليبل بحث مش مفتاح وصول، والتفرّد بيتحقق هنا جوه مساحة المحامي.
 *
 * The code is a search label, not an access key, and uniqueness is checked here inside the lawyer's
 * space.
 */
class LawyerStore(base: Context) {

    private val context: Context = base.applicationContext

    // الاتصال بيتاخد من MaatDatabase كل مرة، فتصفير الـsingleton في الاختبارات مابيسيبش مقبض قديم.
    // The connection comes from MaatDatabase every time, so a reset singleton in tests leaves no
    // stale handle behind.
    private val connection: MaatDatabase get() = MaatDatabase.getInstance(context)

    // ---------------------------------------------------------------- الموكلين / clients

    /**
     * الموكلين، أو اللي بيلاقي [query]. البحث بالاسم زي ما المحامي كتبه أو بالكود، والاتنين
     * بيتقارنوا بعد التطبيع العربي، فاختلاف الهمزة أو التاء المربوطة مش بيمنع اللقاء.
     *
     * The clients, or the ones [query] finds. The search works by the name as the lawyer wrote it or
     * by the code, and both sides are compared after Arabic normalisation, so a different hamza or
     * ta marbuta does not stop a match.
     */
    fun search(query: String): List<ClientRow> {
        val q = ArabicTextNormalizer.normalize(query).replace(" ", "")
        val rows = ArrayList<ClientRow>()
        val sql = StringBuilder(
            "SELECT c.id, c.name, c.code, c.phone, c.updated_at, " +
                "(SELECT COUNT(*) FROM lawyer_cases k WHERE k.client_id = c.id) AS cases " +
                "FROM lawyer_clients c "
        )
        val args = ArrayList<String>()
        if (q.isNotEmpty()) {
            // البحث بالاسم أو الكود أو رقم القضية: رقم القضية بيوصل لصاحبها، فالمحامي اللي معاه
            // الرقم بيفتح الملف من غير ما يفتكر الاسم.
            // Search by name, code or case number: a case number reaches its owner, so a lawyer
            // holding the number opens the file without remembering the name.
            sql.append(
                "WHERE c.name_search LIKE ? OR c.code_search LIKE ? OR EXISTS (" +
                    "SELECT 1 FROM lawyer_cases k2 WHERE k2.client_id = c.id " +
                    "AND (REPLACE(k2.case_number, ' ', '') LIKE ? OR REPLACE(k2.case_number, ' ', '') LIKE ?)) "
            )
            args += "%$q%"
            args += "%$q%"
            args += "%${westernDigits(query)}%"
            args += "%${arabicDigits(query)}%"
        }
        sql.append("ORDER BY c.updated_at DESC")
        connection.readableDatabase.rawQuery(sql.toString(), args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                rows += ClientRow(
                    id = c.getString(0),
                    name = c.getString(1),
                    code = c.getString(2),
                    phone = c.getString(3),
                    caseCount = c.getInt(5),
                    updatedAt = c.getLong(4)
                )
            }
        }
        return rows
    }

    fun client(id: String): ClientFile? {
        connection.readableDatabase.rawQuery(
            "SELECT id, name, code, phone, note, updated_at FROM lawyer_clients WHERE id = ? LIMIT 1",
            arrayOf(id)
        ).use { c ->
            if (!c.moveToFirst()) return null
            return ClientFile(
                id = c.getString(0),
                name = c.getString(1),
                code = c.getString(2),
                phone = c.getString(3),
                note = c.getString(4),
                updatedAt = c.getLong(5)
            )
        }
    }

    /** الأكواد المطبوعة كلها، عشان التوليد ما يوقعش على كود موجود. / Every normalised code, so generation never lands on a used one. */
    fun takenCodes(exceptId: String? = null): Set<String> {
        val codes = HashSet<String>()
        val sql = if (exceptId == null) {
            "SELECT code_search FROM lawyer_clients"
        } else {
            "SELECT code_search FROM lawyer_clients WHERE id <> ?"
        }
        val args = if (exceptId == null) null else arrayOf(exceptId)
        connection.readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) codes += c.getString(0)
        }
        return codes
    }

    /**
     * بيضيف موكل بكود متولّد لوحده. بيرجّع المعرّف، أو null لو الكود اتكرر — والتكرار هنا شبكة أمان
     * بس، لأن الأرقام الستة بتتولد من غير تكرار.
     *
     * Adds a client with a generated code. Returns the id, or null when the code is already used —
     * and the duplicate check here is only a safety net, because the six digits never repeat.
     */
    fun addClient(name: String, fatherName: String, phone: String, now: Long = System.currentTimeMillis()): String? {
        val code = ClientCodes.generate(name, fatherName, takenCodes())
        return insertClient(name = name, code = code, phone = phone, now = now)
    }

    /** بيضيف موكل بكود جاهز (لما المحامي يغيّر الكود بنفسه). / Adds a client with a given code, when the lawyer changes it. */
    fun insertClient(name: String, code: String, phone: String, now: Long = System.currentTimeMillis()): String? {
        val id = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id)
            put("name", name.trim())
            put("name_search", searchKey(name))
            put("code", code.trim())
            put("code_search", ClientCodes.normalise(code))
            put("phone", phone.trim())
            put("note", "")
            put("created_at", now)
            put("updated_at", now)
        }
        val row = connection.writableDatabase.insertWithOnConflict(
            "lawyer_clients", null, values, SQLiteDatabase.CONFLICT_IGNORE
        )
        return if (row == -1L) null else id
    }

    fun updateClientName(id: String, name: String, phone: String, now: Long = System.currentTimeMillis()): Boolean =
        update(id, ContentValues().apply {
            put("name", name.trim())
            put("name_search", searchKey(name))
            put("phone", phone.trim())
            put("updated_at", now)
        })

    /**
     * نوتة المحامي على الموكل. بتتكتب لوحدها مع كل تعديل، فمفيش زرار حفظ ومفيش نص بيضيع.
     *
     * The lawyer's note on the client. It is written on its own with every edit, so there is no save
     * button and no text gets lost.
     */
    fun updateClientNote(id: String, note: String, now: Long = System.currentTimeMillis()): Boolean =
        update(id, ContentValues().apply {
            put("note", note)
            put("updated_at", now)
        })

    fun deleteClient(id: String) {
        connection.writableDatabase.delete("lawyer_clients", "id = ?", arrayOf(id))
    }

    private fun update(id: String, values: ContentValues): Boolean =
        connection.writableDatabase.update("lawyer_clients", values, "id = ?", arrayOf(id)) > 0

    // ---------------------------------------------------------------- القضايا / cases

    fun cases(clientId: String): List<CaseRow> {
        val rows = ArrayList<CaseRow>()
        connection.readableDatabase.rawQuery(
            "SELECT id, client_id, title, case_type, court, case_number, updated_at FROM lawyer_cases " +
                "WHERE client_id = ? ORDER BY updated_at DESC",
            arrayOf(clientId)
        ).use { c ->
            while (c.moveToNext()) {
                rows += CaseRow(
                    id = c.getString(0),
                    clientId = c.getString(1),
                    title = c.getString(2),
                    caseType = c.getString(3),
                    court = c.getString(4),
                    number = c.getString(5),
                    updatedAt = c.getLong(6)
                )
            }
        }
        return rows
    }

    fun caseFile(id: String): CaseFile? {
        connection.readableDatabase.rawQuery(
            "SELECT id, client_id, title, case_type, court, case_number, description, note, updated_at " +
                "FROM lawyer_cases WHERE id = ? LIMIT 1",
            arrayOf(id)
        ).use { c ->
            if (!c.moveToFirst()) return null
            return CaseFile(
                id = c.getString(0),
                clientId = c.getString(1),
                title = c.getString(2),
                caseType = c.getString(3),
                court = c.getString(4),
                number = c.getString(5),
                description = c.getString(6),
                note = c.getString(7),
                updatedAt = c.getLong(8)
            )
        }
    }

    fun addCase(
        clientId: String,
        title: String,
        caseType: String,
        court: String,
        number: String,
        now: Long = System.currentTimeMillis()
    ): String {
        val id = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id)
            put("client_id", clientId)
            put("title", title.trim())
            put("case_type", caseType.trim())
            put("court", court.trim())
            put("case_number", number.trim())
            put("description", "")
            put("note", "")
            put("created_at", now)
            put("updated_at", now)
        }
        connection.writableDatabase.insertWithOnConflict("lawyer_cases", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        return id
    }

    /**
     * تعديل قضية: العنوان والمحكمة والرقم، ومعاهم شرح القضية وخانة الملاحظات. كلهم بيتحفظوا في نفس
     * السطر، والشاشة بتكتب اللي اتغير بس.
     *
     * A case edit: the title, the court and the number, with the case description and the notes
     * field. They all live on the same row, and the screen writes only what changed.
     */
    fun updateCase(
        id: String,
        title: String,
        caseType: String,
        court: String,
        number: String,
        description: String,
        note: String,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val values = ContentValues().apply {
            put("title", title.trim())
            put("case_type", caseType.trim())
            put("court", court.trim())
            put("case_number", number.trim())
            put("description", description)
            put("note", note)
            put("updated_at", now)
        }
        return connection.writableDatabase.update("lawyer_cases", values, "id = ?", arrayOf(id)) > 0
    }

    fun deleteCase(id: String) {
        connection.writableDatabase.delete("lawyer_cases", "id = ?", arrayOf(id))
    }

    // ---------------------------------------------------------------- العطلات / holidays

    /**
     * العطلات المستوردة، أرقام أيام. الشاشة بتقارن بيها آخر يوم بس، والعطلة في وسط المدة مابتغيرش
     * حاجة.
     *
     * The imported holidays as day numbers. The screen compares the last day only; a holiday in the
     * middle of a period changes nothing.
     */
    fun holidays(): Set<Long> {
        val days = HashSet<Long>()
        connection.readableDatabase.rawQuery("SELECT day FROM lawyer_holidays", null).use { c ->
            while (c.moveToNext()) CivilDates.parseIso(c.getString(0))?.let { days += it }
        }
        return days
    }

    /**
     * استيراد قائمة عطلات: كل سطر تاريخ «٢٠٢٦-٠١-٠٧» واسم اختياري بعده بفاصلة. السطور اللي مش
     * مفهومة بتترجع في العدد التاني عشان الشاشة تقول للمحامي كام سطر اتقرا وكام اتساب.
     *
     * Importing a holiday list: every line is a "2026-01-07" date and an optional name after a comma.
     * Lines that cannot be read come back in the second count, so the screen can say how many were
     * read and how many were skipped.
     */
    fun importHolidays(lines: List<String>): Pair<Int, Int> {
        val db = connection.writableDatabase
        var counts = 0 to 0
        db.beginTransaction()
        try {
            counts = importHolidayLines(db, lines)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return counts
    }

    /**
     * السطر الواحد: تعليق أو فاضي بيتجاهل، وتاريخ مش مفهوم بيتعد ويتحسب في اللي اتساب، وتاريخ
     * مفهوم بيتكتب أو بيستبدل اللي قبله في نفس اليوم.
     *
     * One line: a comment or an empty line is ignored, a date that cannot be read is counted as
     * skipped, and a readable date is written or replaces an earlier one on the same day.
     */
    private fun importHolidayLines(db: SQLiteDatabase, lines: List<String>): Pair<Int, Int> {
        var added = 0
        var skipped = 0
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(",", limit = 2)
            val day = CivilDates.parseIso(parts[0])
            if (day == null) {
                skipped += 1
            } else {
                val values = ContentValues().apply {
                    put("day", CivilDates.iso(day))
                    put("name", parts.getOrNull(1)?.trim().orEmpty())
                }
                db.insertWithOnConflict("lawyer_holidays", null, values, SQLiteDatabase.CONFLICT_REPLACE)
                added += 1
            }
        }
        return added to skipped
    }

    fun clearHolidays() {
        connection.writableDatabase.delete("lawyer_holidays", null, null)
    }

    // ---------------------------------------------------------------- الجلسات / sessions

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
            while (c.moveToNext()) {
                rows += Session(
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
            return Session(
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
    }

    /**
     * إضافة جلسة. الموكل والملاحظة اختياريين، والتاريخ والوقت والمحكمة بيتحققوا في الشاشة قبل النداء.
     *
     * Adds a session. The client and the note are optional; the day, the time and the court are
     * checked on the screen before this call.
     */
    fun addSession(
        clientName: String,
        court: String,
        day: String,
        time: String,
        note: String,
        remindMinutes: Int,
        now: Long = System.currentTimeMillis()
    ): String {
        val id = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id)
            put("client_id", "")
            put("client_name", clientName.trim())
            put("court", court.trim())
            put("day", day.trim())
            put("time", time.trim())
            put("note", note)
            put("remind_minutes", remindMinutes)
            put("created_at", now)
            put("updated_at", now)
        }
        connection.writableDatabase.insertWithOnConflict(
            "lawyer_sessions", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
        return id
    }

    /** تعديل جلسة: نفس الخانات، والوقت اللي اتغيّر بيتغيّر معاه التنبيه. / A session edit; a new time brings a new reminder. */
    fun updateSession(
        id: String,
        clientName: String,
        court: String,
        day: String,
        time: String,
        note: String,
        remindMinutes: Int,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val values = ContentValues().apply {
            put("client_name", clientName.trim())
            put("court", court.trim())
            put("day", day.trim())
            put("time", time.trim())
            put("note", note)
            put("remind_minutes", remindMinutes)
            put("updated_at", now)
        }
        return connection.writableDatabase.update("lawyer_sessions", values, "id = ?", arrayOf(id)) > 0
    }

    fun deleteSession(id: String) {
        connection.writableDatabase.delete("lawyer_sessions", "id = ?", arrayOf(id))
    }

    /**
     * رقم القضية بيتكتب بالعربي وباللاتيني، والاتنين لازم يلاقوا بعض: بنقارن بالشكلين، والمسافات
     * بتتشال من المخزَّن في الاستعلام نفسه.
     *
     * A case number is typed in Arabic and in Western digits, and both have to meet: the search
     * compares against both forms, and the stored value has its spaces stripped in the query itself.
     */
    private fun westernDigits(text: String): String =
        SessionTimes.westernDigits(text).replace(" ", "")

    /** نفس الرقم بالأرقام العربية. / The same number in Arabic-Indic digits. */
    private fun arabicDigits(text: String): String {
        val western = SessionTimes.westernDigits(text).replace(" ", "")
        val out = StringBuilder(western.length)
        for (ch in western) out.append(if (ch in '0'..'9') '٠' + (ch - '0') else ch)
        return out.toString()
    }

    /** مفتاح البحث: تطبيع عربي وبلا مسافات، زي ما البحث بيقارن. / The search key: Arabic normalisation, no spaces, as the search compares. */
    private fun searchKey(text: String): String =
        ArabicTextNormalizer.normalize(text).replace(" ", "")
}
