package com.maat.legal.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.JsonReader
import android.util.Log
import com.maat.legal.model.CassationRuling
import com.maat.legal.model.CassationSummary
import com.maat.legal.util.ArabicTextNormalizer
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

/**
 * أحكام محكمة النقض: استيراد مرة واحدة من الأصل المضغوط، وبحث في النص ورقم الطعن والتصنيف.
 *
 * الاستيراد بيقرا الـJSON وهو مضغوط ويستورد حكم حكم بـ[JsonReader]، مش بيفك الملف كله في الذاكرة:
 * ١٧ ميجا JSONObject معناها عشرات الميجا من الـheap على تليفون ضعيف.
 *
 * The Cassation rulings: a one-time import from the gzipped asset, and search over the text, the
 * appeal number and the classification. The import streams the gzipped JSON one ruling at a time
 * with [JsonReader] instead of loading it whole: a 17 MB JSONObject is tens of MB of heap on a
 * low-end phone.
 */
class CassationRulingsStore(base: Context) {

    private val context: Context = base.applicationContext
    private val prefs = PreferencesManager(context)
    private val db: MaatDatabase get() = MaatDatabase.getInstance(context)

    /**
     * تقدّم الاستيراد لشاشة السوابق، لو كانت مفتوحة وقت الاستيراد. البث من الاستيراد نفسه.
     * Import progress for the case-law screen when it is open during the import. Fed by the import.
     */
    @Volatile var progressListener: ((done: Int, total: Int) -> Unit)? = null

    /** استيراد شغال دلوقتي؛ الشاشة بتعرض التقدّم بناءً عليه مش على «مستورد ولا لأ» بس. */
    /** An import is running now; the screen shows progress from this, not from "imported or not". */
    @Volatile var importRunning: Boolean = false
        private set

    /**
     * هل الشاشة تبدأ الاستيراد أول ما تتفتح؟ في التطبيق أيوه. الاختبارات اللي بتصوّر الشاشة
     * بتقفله وتزرع اللي محتاجاه في القاعدة بنفسها، فاختبار رسم مايفشلش عشان الداتا.
     * Whether the screen starts the import the first time it opens: yes in the app. Screenshot tests
     * turn it off and seed the rows they need themselves, so a render test never fails over data.
     */
    @Volatile var autoImportOnOpen: Boolean = true

    /** هل الأحكام مستوردة وكاملة؟ العدد بيتقرا من الجدول، مش من العلم لوحده. */
    /** Are the rulings imported and complete? The count comes from the table, not the flag alone. */
    fun isImported(): Boolean = prefs.cassationImported && count() >= EXPECTED_COUNT

    fun count(): Int = try {
        db.readableDatabase.rawQuery("SELECT COUNT(*) FROM cassation_rulings", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    } catch (e: Exception) {
        0
    }

    /**
     * بيستورد لو الجدول مش كامل. بيرجع عدد الأحكام اللي اتستوردت في الاستدعاء ده (صفر لو كان جاهز).
     * Imports when the table is not complete. Returns how many were imported now (0 when it was ready).
     */
    fun importIfNeeded(): Int = synchronized(LOCK) {
        val database = db.writableDatabase
        if (prefs.cassationImported && countIn(database) >= EXPECTED_COUNT) return 0
        importRunning = true
        try {
            val imported = importFromAsset(database)
            prefs.cassationImported = imported >= EXPECTED_COUNT
            return imported
        } finally {
            importRunning = false
        }
    }

    private fun countIn(database: SQLiteDatabase): Int =
        database.rawQuery("SELECT COUNT(*) FROM cassation_rulings", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }

    private fun importFromAsset(database: SQLiteDatabase): Int {
        database.beginTransaction()
        try {
            database.delete("cassation_rulings", null, null)
            // الفهرس بيتعمل فاضي قبل الاستيراد، والأحكام بتتكتب فيه وهي بتتستورد.
            // The index is created empty before the import, and each ruling goes into it as it lands.
            val fts = createIndex(database)
            val declared = context.assets.open(ASSET).use { raw ->
                GZIPInputStream(raw, BUFFER).use { gz -> streamRulings(database, gz, fts) }
            }
            database.setTransactionSuccessful()
            prefs.cassationFts = fts
            val imported = countIn(database)
            report(imported, maxOf(declared, imported))
            return imported
        } finally {
            database.endTransaction()
        }
    }

    /**
     * بيقرا جسم الملف وهو مضغوط ويدخل كل حكم؛ بيرجع العدد اللي الملف بيعلنه في `count`.
     * Reads the gzipped body and stores every ruling; returns the count the file declares.
     */
    private fun streamRulings(database: SQLiteDatabase, input: java.io.InputStream, fts: Boolean): Int {
        var declared = EXPECTED_COUNT
        InputStreamReader(input, Charsets.UTF_8).use { reader ->
            val json = JsonReader(reader)
            json.beginObject()
            while (json.hasNext()) {
                when (json.nextName()) {
                    "count" -> declared = json.nextInt()
                    "rulings" -> readAllRulings(database, json, declared, fts)
                    else -> json.skipValue()
                }
            }
            json.endObject()
        }
        return declared
    }

    /** مصفوفة الأحكام: إدخال حكم حكم، وتقدّم كل خمسين عشان الشاشة ماتفضلش واقفة على صفر. */
    /** The rulings array: one insert per ruling, with progress every fifty so the screen never sits at zero. */
    private fun readAllRulings(database: SQLiteDatabase, json: JsonReader, declared: Int, fts: Boolean) {
        var done = 0
        json.beginArray()
        while (json.hasNext()) {
            val ruling = readRuling(json)
            val id = insert(database, ruling)
            if (fts) index(database, id, ruling.text)
            done++
            if (done % PROGRESS_EVERY == 0) report(done, declared)
        }
        json.endArray()
    }

    /**
     * FTS4، مش FTS5: نسخة SQLite اللي جوه أندرويد بتتبني بـSQLITE_ENABLE_FTS3 وFTS4 بس،
     * ومفيش FTS5 فيها (external/sqlite/dist/Android.bp في AOSP). الـFTS5 محتاج مكتبة SQLite
     * خاصة بتيجي مع التطبيق، وده ميجابايتات زيادة في الـAPK مالهاش لازمة.
     * FTS4, not FTS5: the SQLite inside Android is built with SQLITE_ENABLE_FTS3 and FTS4 only and
     * has no FTS5 (AOSP external/sqlite/dist/Android.bp). FTS5 would need a bundled SQLite, which
     * is megabytes in the APK for no gain.
     *
     * الفهرس من غير محتوى (`content=''`): بيخزّن الكلمات بس، والنص الحرفي متخزن مرة واحدة في
     * الجدول. والنص اللي بيتفهرس مطبَّع (ة/ه، الهمزات، التشكيل) عشان البحث يلاقي الكلمة زي ما
     * المستخدم بيكتبها، والنص المعروض يفضل حرفي زي المصدر.
     * The index holds no content (`content=''`): words only, with the verbatim text stored once in
     * the table. What is indexed is the normalised text (ة/ه, hamzas, diacritics) so a search finds
     * the word as the person writes it, while the text on screen stays exactly as the source has it.
     */
    private fun createIndex(database: SQLiteDatabase): Boolean = try {
        database.execSQL("DROP TABLE IF EXISTS cassation_fts")
        database.execSQL(
            "CREATE VIRTUAL TABLE cassation_fts USING fts4(" +
                "search_text, content='', tokenize=unicode61 \"remove_diacritics=2\")"
        )
        true
    } catch (e: Exception) {
        Log.w(TAG, "FTS4 is not available on this device; search falls back to text matching", e)
        false
    }

    /** بيكتب كلمات حكم في الفهرس، والنص مطبَّع بنفس دالة البحث. / Indexes one ruling's words. */
    private fun index(database: SQLiteDatabase, id: Long, text: String) {
        database.execSQL(
            "INSERT INTO cassation_fts(docid, search_text) VALUES(?, ?)",
            arrayOf<Any>(id, ArabicTextNormalizer.normalize(text))
        )
    }

    private fun report(done: Int, total: Int) {
        progressListener?.invoke(done, total)
    }

    private fun insert(database: SQLiteDatabase, r: CassationRuling): Long {
        val values = ContentValues()
        values.put("source_id", r.sourceId)
        values.put("appeal_number", r.appealNumber)
        values.put("judicial_year", r.judicialYear)
        values.put("issue_date", r.issueDate)
        values.put("classification", r.classifications.joinToString(" · "))
        values.put("title", r.title)
        values.put("text", r.text)
        values.put("source_url", r.sourceUrl)
        if (r.jointGroup == null) values.putNull("joint_group") else values.put("joint_group", r.jointGroup)
        return database.insertWithOnConflict("cassation_rulings", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** بيقرا حكم واحد من الـJSON؛ النصوص زي ما هي، ومفيش أي تعديل. / One ruling, verbatim. */
    private fun readRuling(json: JsonReader): CassationRuling {
        var sourceId = ""
        var appealNumber = ""
        var judicialYear = ""
        var issueDate = ""
        val classifications = ArrayList<String>()
        var title = ""
        var text = ""
        var sourceUrl = ""
        var jointGroup: String? = null
        json.beginObject()
        while (json.hasNext()) {
            when (json.nextName()) {
                "source_id" -> sourceId = json.nextString()
                "appeal_number" -> appealNumber = json.nextString()
                "judicial_year" -> judicialYear = json.nextString()
                "issue_date" -> issueDate = json.nextString()
                "classification" -> {
                    json.beginArray()
                    while (json.hasNext()) classifications.add(json.nextString())
                    json.endArray()
                }
                "title" -> title = json.nextString()
                "text" -> text = json.nextString()
                "source_url" -> sourceUrl = json.nextString()
                "joint_judgment_group" -> jointGroup = if (json.peek() == android.util.JsonToken.NULL) { json.nextNull(); null } else json.nextString()
                else -> json.skipValue()
            }
        }
        json.endObject()
        return CassationRuling(0, sourceId, appealNumber, judicialYear, issueDate, classifications, title, text, sourceUrl, jointGroup)
    }

    // ------------------------------------------------------------------ البحث / search

    /**
     * البحث: رقم الطعن، السنة، التصنيف، وكلمة في النص، كلهم في خانة واحدة. الفاضي بيرجع الأحدث.
     * Search: appeal number, year, classification and a word in the text, all in one box. A blank
     * query returns the newest first.
     */
    fun search(query: String, limit: Int = BROWSE_LIMIT): List<CassationSummary> {
        val text = query.trim()
        val database = db.readableDatabase
        if (text.isEmpty()) {
            return select(database, "", emptyList(), limit)
        }
        val digits = ArabicTextNormalizer.digitsOnly(text)
        val words = TOKEN.findAll(ArabicTextNormalizer.normalize(text)).map { it.value }.toList()
        // الأعمدة المخزّنة حرفية (تصنيف وعنوان)، فالمقارنة بتتم بنص المستخدم زي ما كتبه. النص نفسه
        // بيتقارن في الفهرس المطبَّع، والفهرس هو اللي بيغطي اختلاف ة/ه والهمزات.
        // The stored columns are verbatim (classification and title), so they are compared with the
        // person's own text. The ruling text is compared through the normalised index, which is what
        // covers ة/ه and hamza differences.
        val like = "%" + text + "%"
        val where = StringBuilder("(")
        val args = ArrayList<String>()
        var first = true
        fun add(clause: String, vararg values: String) {
            if (!first) where.append(" OR ")
            where.append(clause)
            values.forEach { args.add(it) }
            first = false
        }
        if (digits.isNotEmpty()) {
            add("r.appeal_number = ?", digits)
            add("r.judicial_year = ?", digits)
        }
        add("r.classification LIKE ?", like)
        add("r.title LIKE ?", like)
        if (words.isNotEmpty()) {
            if (prefs.cassationFts && ftsReady(database)) {
                add("r.id IN (SELECT docid FROM cassation_fts WHERE cassation_fts MATCH ?)", matchQuery(words))
            } else {
                add("r.text LIKE ?", like)
            }
        }
        where.append(")")
        // الحد بيتضاف مرة واحدة جوه select؛ لما اتضاف هنا كمان بقى فيه باراميتر زيادة عن عدد
        // علامات الاستفهام وSQLite رفض الاستعلام.
        // The limit is added once, inside select; adding it here too left one argument more than
        // there were placeholders, and SQLite refused the statement.
        return select(database, where.toString(), args, limit)
    }

    /** كل الأحكام الأحدث الأول، من غير نص. / Every ruling, newest first, without the text. */
    fun newest(limit: Int = BROWSE_LIMIT): List<CassationSummary> =
        select(db.readableDatabase, "", emptyList(), limit)

    private fun select(database: SQLiteDatabase, where: String, args: List<String>, limit: Int): List<CassationSummary> {
        val sql = StringBuilder("SELECT r.id, r.appeal_number, r.judicial_year, r.issue_date, " +
            "r.classification, r.title, r.source_url, r.joint_group FROM cassation_rulings r")
        if (where.isNotEmpty()) sql.append(" WHERE ").append(where)
        // الأحدث الأول: السنة القضائية، وبعدها رقم الطعن، وبعدها التاريخ.
        // Newest first: the judicial year, then the appeal number, then the date.
        sql.append(" ORDER BY CAST(r.judicial_year AS INTEGER) DESC, CAST(r.appeal_number AS INTEGER) DESC, r.issue_date DESC")
        sql.append(" LIMIT ?")
        val out = ArrayList<CassationSummary>()
        database.rawQuery(sql.toString(), (args + limit.toString()).toTypedArray()).use { c ->
            while (c.moveToNext()) {
                out.add(
                    CassationSummary(
                        id = c.getLong(0),
                        appealNumber = c.getString(1),
                        judicialYear = c.getString(2),
                        issueDate = c.getString(3),
                        classifications = splitClassifications(c.getString(4)),
                        title = c.getString(5),
                        sourceUrl = c.getString(6),
                        jointGroup = if (c.isNull(7)) null else c.getString(7)
                    )
                )
            }
        }
        return out
    }

    /** الحكم بنصه الكامل. / One ruling with its full text. */
    fun byId(id: Long): CassationRuling? {
        db.readableDatabase.rawQuery(
            "SELECT id, source_id, appeal_number, judicial_year, issue_date, classification, title, text, source_url, joint_group " +
                "FROM cassation_rulings WHERE id = ?", arrayOf(id.toString())
        ).use { c ->
            if (!c.moveToFirst()) return null
            return CassationRuling(
                id = c.getLong(0),
                sourceId = c.getString(1),
                appealNumber = c.getString(2),
                judicialYear = c.getString(3),
                issueDate = c.getString(4),
                classifications = splitClassifications(c.getString(5)),
                title = c.getString(6),
                text = c.getString(7),
                sourceUrl = c.getString(8),
                jointGroup = if (c.isNull(9)) null else c.getString(9)
            )
        }
    }

    /**
     * الأحكام التانية اللي اتنشرت بنفس النص (حكم مشترك)، عشان الشاشة تقولها بدل ما تدّعي إنها أحكام
     * مختلفة.
     * The other records published with the same text (a joint ruling), so the screen says so instead
     * of presenting them as separate judgments.
     */
    fun siblingsOf(id: Long, group: String): List<CassationSummary> {
        val all = select(db.readableDatabase, "r.joint_group = ?", listOf(group), 50)
        return all.filter { it.id != id }
    }

    private fun ftsReady(database: SQLiteDatabase): Boolean = try {
        database.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='cassation_fts'", null).use { it.moveToFirst() }
    } catch (e: Exception) {
        false
    }

    /**
     * استعلام المطابقة: كل كلمة بين علامتي تنصيص عشان رموز المستخدم ماتتكسرش كصيغة FTS.
     * The match query: every word in quotes so the user's punctuation never breaks the FTS syntax.
     */
    private fun matchQuery(words: List<String>): String =
        words.joinToString(" AND ") { "\"" + it.replace("\"", "") + "\"" }

    private fun splitClassifications(raw: String?): List<String> =
        (raw ?: "").split(" · ").map { it.trim() }.filter { it.isNotEmpty() }

    companion object {
        // الاسم بينتهي بـ.bin مش .gz: أداة دمج الأصول في أندرويد بتفك أي أصل اسمه بينتهي بـ.gz
        // وقت البناء، فكان الملف الخام (١٧ ميجا) هو اللي بيتشحن في الـAPK والاستيراد مابيلاقيش
        // الأصل المضغوط أصلاً. المحتوى نفسه gzip، والتطبيق بيفتحه بـGZIPInputStream.
        // The name ends in .bin, not .gz: Android's asset merge step unpacks any asset whose name
        // ends in .gz at build time, so the raw 17 MB file shipped instead and the import could not
        // find the compressed asset at all. The content is gzip, opened with GZIPInputStream.
        const val ASSET = "cases/cassation_rulings.json.gz.bin"
        const val EXPECTED_COUNT = 1135
        const val BROWSE_LIMIT = 2000
        /** كل قد إيه بيتبعت تقدّم للشاشة. / How often progress reaches the screen. */
        private const val PROGRESS_EVERY = 50
        private const val BUFFER = 1 shl 16
        private const val TAG = "MaatCassation"
        private val TOKEN = Regex("[\\p{L}\\p{N}]+")
        private val LOCK = Any()
    }
}
