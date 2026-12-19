package com.maat.legal.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * الاتصال بقاعدة البيانات المحلية والمخطط، في مكان واحد. قبل كده كان الاتصال والمخطط والبحث
 * والمفضلة والمذكرات كلهم في كلاس واحد ٩٠٠ سطر؛ دلوقتي ده الملف الوحيد اللي بيعرف اسم الملف
 * وإصداره وجداوله، والقراءة والكتابة بيفضلوا عليه هو.
 */
/**
 * للاختبارات: اسم ملف بديل لقاعدة البيانات. الاختبار اللي بيتعامل مع ملف على القرص بياخد اسم
 * فريد ليه، فمفيش شغل خلفي من اختبار تاني ولا ملف قديم يقدر يلمسه. التطبيق نفسه مابيلمسهوش أبدًا.
 */
@Volatile
var maatDatabaseFileName: String? = null

class MaatDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, maatDatabaseFileName ?: DB_NAME, null, DB_VERSION) {

    init {
        // WAL: القراءة مش بتاخد قفل الكتابة، فالقراءة اللي بتعملها الشاشة مش بتستنى كتابة طويلة.
        // WAL: a read no longer takes the write lock, so a screen's read does not wait behind a long
        // write.
        try { setWriteAheadLoggingEnabled(true) } catch (e: Throwable) {
            // WAL تحسين أداء اختياري: قاعدة البيانات بتشتغل من غيره.
            // WAL is a performance option: the database works without it.
        }
    }

    // أي فتح لقاعدة البيانات بيمر من هنا، فده المكان الوحيد اللي محتاج الحارس.
    // Every database open passes through here, so this is the one place the guard needs.
    override fun getReadableDatabase(): SQLiteDatabase {
        com.maat.legal.util.DbThreadGuard.check()
        return super.getReadableDatabase()
    }

    override fun getWritableDatabase(): SQLiteDatabase {
        com.maat.legal.util.DbThreadGuard.check()
        return super.getWritableDatabase()
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        createSchema(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // User data is migrated, never dropped. Every added column goes through the guard: a database
        // from an old build can be missing the whole table (a build that never created the archive, or
        // a file left half-made), and an ALTER on a missing table throws and stops the upgrade. When the
        // table is missing, createSchema makes it below with the new column already inside.
        // بيانات المستخدم بتتنقل مش بتترمي. أي عمود جديد بيمر على الحارس: قاعدة من بناء قديم ممكن
        // يكون الجدول كله ناقص فيها، وALTER على جدول ناقص بيرمي استثناء ويوقف الترقية. ولما الجدول
        // يبقى ناقص، createSchema بتعمله تحت بالعمود الجديد جواه.
        if (oldVersion < 2) {
            addColumnIfMissing(db, "saved_memos", "sender_capacity", "TEXT NOT NULL DEFAULT ''")
        }
        // نوع القضية اتضاف في ١.٢، والقضايا المحفوظة بتفضل مكانها بخانة فاضية لحد ما المحامي يكتبها.
        // The case type arrived in 1.2, and saved cases stay where they are with an empty field until
        // the lawyer writes it.
        if (oldVersion < 12) {
            addColumnIfMissing(db, "lawyer_cases", "case_type", "TEXT NOT NULL DEFAULT ''")
        }
        // Only the static tables are dropped. favorites and saved_memos are user
        // data and are re-pointed at the new article rows after the re-seed.
        db.execSQL("DROP TABLE IF EXISTS articles")
        db.execSQL("DROP TABLE IF EXISTS laws")
        db.execSQL("DROP TABLE IF EXISTS memo_templates")
        db.execSQL("DROP TABLE IF EXISTS legal_cases")
        // أحكام النقض بتتعاد من الأصل بعد الترقية: الاستيراد بيتأكد من العدد بنفسه.
        // The Cassation rulings are imported again after an upgrade: the import checks the count itself.
        db.execSQL("DROP TABLE IF EXISTS cassation_fts")
        db.execSQL("DROP TABLE IF EXISTS cassation_rulings")
        createSchema(db)
    }

    /**
     * بيضيف عمود لو الجدول موجود والعمود ناقص، وبيسكت لو الجدول نفسه مش موجود: ساعتها createSchema
     * هي اللي بتعمله بالعمود الجديد جواه.
     *
     * Adds a column when the table exists and the column does not, and stays quiet when the table
     * itself is missing: createSchema then makes it with the new column already inside.
     */
    private fun addColumnIfMissing(db: SQLiteDatabase, table: String, column: String, definition: String) {
        if (!tableExists(db, table)) return
        if (columnExists(db, table, column)) return
        db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition)
    }

    /** هل الجدول موجود في الملف؟ / Does the table exist in the file? */
    private fun tableExists(db: SQLiteDatabase, table: String): Boolean =
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1",
            arrayOf(table)
        ).use { it.moveToFirst() }

    /** هل العمود موجود في الجدول؟ / Does the column exist in the table? */
    private fun columnExists(db: SQLiteDatabase, table: String, column: String): Boolean =
        db.rawQuery("PRAGMA table_info(" + table + ")", null).use { cursor ->
            var found = false
            while (cursor.moveToNext()) {
                if (cursor.getString(1) == column) found = true
            }
            found
        }

    /**
     * المخطط كله، مقسوم على مجموعات صغيرة: المحتوى، بيانات المستخدم، أرشيف المحامي، وأحكام النقض.
     * الترتيب مهم: articles بيفتكر laws، فجدول القوانين بيتعمل الأول.
     *
     * The whole schema, split into small groups: content, user data, the lawyer's archive, and the
     * Cassation rulings. The order matters: articles references laws, so the laws table comes first.
     */
    private fun createSchema(db: SQLiteDatabase) {
        createContentTables(db)
        createUserTables(db)
        createLawyerTables(db)
        createCaseLawTables(db)
    }

    /** جداول المحتوى: القوانين وموادها وفهارس البحث. / The content tables: the laws, their articles and the indexes. */
    private fun createContentTables(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS laws (" +
                "law_id TEXT PRIMARY KEY, " +
                "law_title TEXT NOT NULL, " +
                "hierarchy_level INTEGER NOT NULL, " +
                "hierarchy_label TEXT NOT NULL, " +
                "last_updated TEXT NOT NULL, " +
                "instrument TEXT NOT NULL DEFAULT '', " +
                "section TEXT NOT NULL DEFAULT '', " +
                "section_order INTEGER NOT NULL DEFAULT 99, " +
                "total_articles INTEGER NOT NULL DEFAULT 0, " +
                "source_note TEXT NOT NULL DEFAULT '', " +
                "source_url TEXT NOT NULL DEFAULT '', " +
                "source_official INTEGER NOT NULL DEFAULT -1, " +
                "last_verified_at TEXT NOT NULL DEFAULT '', " +
                "status_line TEXT NOT NULL DEFAULT '', " +
                "status_warn INTEGER NOT NULL DEFAULT 0, " +
                "in_force INTEGER NOT NULL DEFAULT 1, " +
                "notices TEXT NOT NULL DEFAULT '', " +
                "verification TEXT NOT NULL DEFAULT '')"
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS articles (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "law_id TEXT NOT NULL, " +
                "article_number TEXT NOT NULL, " +
                "article_number_search TEXT NOT NULL, " +
                "chapter TEXT NOT NULL, " +
                "text TEXT NOT NULL, " +
                "normalized_text TEXT NOT NULL, " +
                "normalized_chapter TEXT NOT NULL, " +
                "sort_order INTEGER NOT NULL, " +
                "footnotes TEXT NOT NULL DEFAULT '', " +
                "marker TEXT NOT NULL DEFAULT '', " +
                "note TEXT NOT NULL DEFAULT '', " +
                "amendment_text TEXT NOT NULL DEFAULT '', " +
                "amend_history TEXT NOT NULL DEFAULT '', " +
                "FOREIGN KEY(law_id) REFERENCES laws(law_id) ON DELETE CASCADE)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_articles_law_id ON articles(law_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_articles_number ON articles(article_number_search)")
        createArticleWordIndex(db)

    }

    /**
     * فهرس كلمات المواد: FTS4 بنص مطبَّع بس (`content=''`)، والجداول نفسها هي مصدر النص اللي بيتعرض.
     * لو الجهاز مابيدعمش FTS4 الجدول مايتعملش، والبحث بيرجع للـLIKE زي ما كان — نفس نمط فهرس الطعون.
     *
     * The article word index: FTS4 over the normalised text only (`content=''`), with the tables
     * themselves as the source of the text that gets shown. If the device has no FTS4 the table is
     * not created and search falls back to LIKE as before - the same pattern as the rulings index.
     */
    private fun createArticleWordIndex(db: SQLiteDatabase) {
        try {
            db.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS articles_fts USING fts4(" +
                    "search_text, content='', tokenize=unicode61 \"remove_diacritics=2\")"
            )
        } catch (e: Exception) {
            android.util.Log.w("MaatDatabase", "articles_fts not created; search stays on LIKE", e)
        }
    }

    /** بيانات المستخدم: المفضلة وقوالب المذكرات والمذكرات المحفوظة. / User data: favourites, memo templates and saved memos. */
    private fun createUserTables(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS favorites (" +
                "law_id TEXT NOT NULL, " +
                "article_number TEXT NOT NULL, " +
                "saved_at INTEGER NOT NULL, " +
                "PRIMARY KEY(law_id, article_number))"
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS memo_templates (" +
                "template_id TEXT PRIMARY KEY, " +
                "category TEXT NOT NULL, " +
                "title TEXT NOT NULL, " +
                "default_recipient_hint TEXT NOT NULL, " +
                "header_formula TEXT NOT NULL, " +
                "body_structure TEXT NOT NULL, " +
                "closing_formula TEXT NOT NULL)"
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS saved_memos (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "template_id TEXT NOT NULL, " +
                "title TEXT NOT NULL, " +
                "sender_name TEXT NOT NULL, " +
                "sender_capacity TEXT NOT NULL DEFAULT '', " +
                "organization TEXT NOT NULL, " +
                "recipient TEXT NOT NULL, " +
                "facts TEXT NOT NULL, " +
                "attached_articles TEXT NOT NULL, " +
                "date_prefix TEXT NOT NULL, " +
                "date_day TEXT NOT NULL, " +
                "date_month TEXT NOT NULL, " +
                "date_year TEXT NOT NULL, " +
                "full_rendered_text TEXT NOT NULL, " +
                "pdf_file_path TEXT, " +
                "created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL)"
        )

    }

    /**
     * أرشيف المحامي: الموكلين وقضاياهم وقائمة العطلات. كله محلي على الجهاز، ومابيتزامنش مع أي حساب.
     *
     * The lawyer's archive: clients, their cases and the holiday list. All of it is local to the
     * device and never synced to an account.
     */
    private fun createLawyerTables(db: SQLiteDatabase) {
        // أرشيف المحامي: بيانات موكلين حقيقية، فمكانها على الجهاز بس ومابتتزامنش مع أي حساب.
        // الكود ليبل بحث مش مفتاح وصول، والفهرس الفريد هو شبكة الأمان ضد التكرار.
        // The lawyer's archive: real client data, so it lives on the device only and is never synced
        // to an account. The code is a search label, not an access key, and the unique index is the
        // safety net against a duplicate.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS lawyer_clients (" +
                "id TEXT PRIMARY KEY, " +
                "name TEXT NOT NULL, " +
                "name_search TEXT NOT NULL DEFAULT '', " +
                "code TEXT NOT NULL, " +
                "code_search TEXT NOT NULL DEFAULT '', " +
                "phone TEXT NOT NULL DEFAULT '', " +
                "note TEXT NOT NULL DEFAULT '', " +
                "created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_lawyer_clients_code ON lawyer_clients(code_search)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS lawyer_cases (" +
                "id TEXT PRIMARY KEY, " +
                "client_id TEXT NOT NULL, " +
                "title TEXT NOT NULL, " +
                "case_type TEXT NOT NULL DEFAULT '', " +
                "court TEXT NOT NULL DEFAULT '', " +
                "case_number TEXT NOT NULL DEFAULT '', " +
                "description TEXT NOT NULL DEFAULT '', " +
                "note TEXT NOT NULL DEFAULT '', " +
                "created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL, " +
                "FOREIGN KEY(client_id) REFERENCES lawyer_clients(id) ON DELETE CASCADE)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_lawyer_cases_client ON lawyer_cases(client_id)")

        // جدول الجلسات: التاريخ والوقت والمحكمة والموكل والملاحظة، وقبلها بكام دقيقة التنبيه.
        // الصفر في remind_minutes معناه من غير تنبيه.
        // The session table: the day, the time, the court, the client and the note, and how many
        // minutes before it the reminder comes. Zero in remind_minutes means no reminder.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS lawyer_sessions (" +
                "id TEXT PRIMARY KEY, " +
                "client_id TEXT NOT NULL DEFAULT '', " +
                "client_name TEXT NOT NULL DEFAULT '', " +
                "court TEXT NOT NULL DEFAULT '', " +
                "day TEXT NOT NULL, " +
                "time TEXT NOT NULL, " +
                "note TEXT NOT NULL DEFAULT '', " +
                "remind_minutes INTEGER NOT NULL DEFAULT 0, " +
                "created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_lawyer_sessions_time ON lawyer_sessions(day, time)")

        // قائمة العطلات الرسمية: مش في القانون، وبتصدر بقرارات تتحدث كل سنة، فبتتستورد ومابتتثبتش.
        // The official holiday list: not in the law, issued by decisions that change every year, so
        // it is imported and never hard-coded.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS lawyer_holidays (" +
                "day TEXT PRIMARY KEY, " +
                "name TEXT NOT NULL DEFAULT '')"
        )

    }

    /** السوابق وأحكام النقض: جداول المحتوى القضائي وفهارسها. / Case law and Cassation rulings: their tables and indexes. */
    private fun createCaseLawTables(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS legal_cases (" +
                "case_id TEXT PRIMARY KEY, " +
                "court TEXT NOT NULL, " +
                "year TEXT NOT NULL, " +
                "category TEXT NOT NULL, " +
                "title TEXT NOT NULL, " +
                "facts TEXT NOT NULL, " +
                "defenses TEXT NOT NULL, " +
                "legal_basis TEXT NOT NULL, " +
                "ruling TEXT NOT NULL, " +
                "normalized_search TEXT NOT NULL)"
        )

        // أحكام محكمة النقض: النص حرفي زي المصدر، والتصنيف نص واحد مفصول بـ«·» زي ما المصدر سجّله.
        // Court of Cassation rulings: the text verbatim as the source has it, and the classification
        // as one string joined with "·" the way the source recorded it.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS cassation_rulings (" +
                "id INTEGER PRIMARY KEY, " +
                "source_id TEXT NOT NULL UNIQUE, " +
                "appeal_number TEXT NOT NULL, " +
                "judicial_year TEXT NOT NULL, " +
                "issue_date TEXT NOT NULL, " +
                "classification TEXT NOT NULL DEFAULT '', " +
                "title TEXT NOT NULL, " +
                "text TEXT NOT NULL, " +
                "source_url TEXT NOT NULL, " +
                "joint_group TEXT)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rulings_year ON cassation_rulings(judicial_year)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rulings_number ON cassation_rulings(appeal_number)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rulings_group ON cassation_rulings(joint_group)")
    }


    companion object {
        const val DB_NAME = "maat_legal.db"

        /**
         * 2: saved_memos.sender_capacity. 7: cassation_rulings. 9: the lawyer's archive. 10: holidays.
         * 11: the session table. 12: the case type.
         */
        const val DB_VERSION = 12

        @Volatile
        private var instance: MaatDatabase? = null

        fun getInstance(context: Context): MaatDatabase =
            instance ?: synchronized(this) {
                instance ?: MaatDatabase(context).also { instance = it }
            }
    }
}
