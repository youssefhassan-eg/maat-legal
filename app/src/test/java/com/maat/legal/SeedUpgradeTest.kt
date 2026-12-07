package com.maat.legal

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.data.PreferencesManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeedUpgradeTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    /**
     * الاثنين singletons على مستوى العملية: الكلاس اللي بيقرا ويكتب، والاتصال نفسه في MaatDatabase.
     * الاختبارات مينفعش تشارك مقبض على ملف اختبار قديم، فالاتنين بيتصفّروا هنا.
     *
     * Both are process-wide singletons: the read/write class, and the connection itself in
     * MaatDatabase. Tests must not share a handle to a previous test's file, so both are reset here.
     *
     * وقبل التصفير بنستنى شغل الشاشات اللي فاتت: شاشة بتتقفل وسايبة تاسك على diskIO بيعيش بعد
     * اختباره ويفتح قاعدة البيانات هنا، وده اللي كان بيضيّع بيانات المستخدم. وبنمسح الملف نفسه،
     * فكل اختبار بيبدأ من لا شيء.
     *
     * And before resetting we wait for the work of the screens before: a screen that closes leaves a
     * diskIO task behind that outlives its test and opens the database here, which is what lost the
     * user's data. We also delete the file itself, so every test starts from nothing.
     */
    /** اسم الملف اللي الاختبار الحالي بيشتغل عليه. */
    /** The file name the current test is working on. */
    private fun dbName(): String = com.maat.legal.data.maatDatabaseFileName ?: LegalDatabaseHelper.DB_NAME

    /** بيقفل الاتصال ويصفّر الـsingleton، فالاختبار اللي بعده بيبدأ من اتصال جديد. */
    /** Closes the connection and resets the singleton, so the next test starts from a new one. */
    private fun resetDatabaseSingletons() {
        val f = LegalDatabaseHelper::class.java.getDeclaredField("instance")
        f.isAccessible = true
        (f.get(null) as? LegalDatabaseHelper)?.close()
        f.set(null, null)
        val g = com.maat.legal.data.MaatDatabase::class.java.getDeclaredField("instance")
        g.isAccessible = true
        (g.get(null) as? com.maat.legal.data.MaatDatabase)?.close()
        g.set(null, null)
    }

    @org.junit.Before fun resetSingleton() {
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        com.maat.legal.util.AppExecutors.drain()
        // ملف باسم فريد للاختبار ده: العزل بالقوة مش بالتوقيت. حتى لو تاسك قديم فتح قاعدة
        // البيانات بعد ما الاختبار يبدأ، بيفتح ملف تاني خالص.
        // A file with a name of its own for this test: isolation by force, not by timing. Even if an
        // old task opens the database after the test starts, it opens a different file entirely.
        com.maat.legal.data.maatDatabaseFileName =
            "maat_seed_" + java.util.UUID.randomUUID().toString().replace("-", "") + ".db"
        resetDatabaseSingletons()
        ctx.deleteDatabase(dbName())
        PreferencesManager(ctx).apply {
            hasSeeded = false
            contentDataVersion = 0
        }
    }

    /**
     * الشغل اللي على الخيط التاني بيتصفّى بعد الاختبار كمان، فمايلحقش الاختبار اللي بعده.
     * The work on the other thread is flushed after the test too, so it cannot reach the next one.
     */
    @org.junit.After fun flushWork() {
        com.maat.legal.util.AppExecutors.drain()
        // ملف الاختبار ده بيتقفل ويتشال، والاسم البديل بيرجع لاسم التطبيق، فمفيش أثر بيفضل وراه.
        // This test's file is closed and removed and the alternative name goes back to the app's, so
        // nothing is left behind.
        val name = dbName()
        resetDatabaseSingletons()
        ctx.deleteDatabase(name)
        com.maat.legal.data.maatDatabaseFileName = null
    }

    /** Builds the on-disk state an installed build 2 leaves behind (DB v2, content version 2). */
    private fun installOldBuild(contentVersion: Int) {
        val path = ctx.getDatabasePath(dbName())
        path.parentFile?.mkdirs()
        // نفس وضع الكتابة اللي MaatDatabase بيفتح بيه (WAL). من غيره الصفوف بتتكتب في وضع تاني،
        // والاتصال اللي بعده بيفتح القاعدة ومش لاقي صف المفضلة.
        // The same journal mode MaatDatabase opens with (WAL). Without it the rows are written in
        // another mode, and the connection that opens afterwards does not find the favourite row.
        val db = SQLiteDatabase.openOrCreateDatabase(path, null)
        db.enableWriteAheadLogging()
        db.execSQL("CREATE TABLE laws (law_id TEXT PRIMARY KEY, law_title TEXT NOT NULL, hierarchy_level INTEGER NOT NULL, hierarchy_label TEXT NOT NULL, last_updated TEXT NOT NULL)")
        db.execSQL("CREATE TABLE articles (id INTEGER PRIMARY KEY AUTOINCREMENT, law_id TEXT NOT NULL, article_number TEXT NOT NULL, article_number_search TEXT NOT NULL, chapter TEXT NOT NULL, text TEXT NOT NULL, normalized_text TEXT NOT NULL, normalized_chapter TEXT NOT NULL, sort_order INTEGER NOT NULL, FOREIGN KEY(law_id) REFERENCES laws(law_id) ON DELETE CASCADE)")
        db.execSQL("CREATE TABLE favorites (law_id TEXT NOT NULL, article_number TEXT NOT NULL, saved_at INTEGER NOT NULL, PRIMARY KEY(law_id, article_number))")
        db.execSQL("CREATE TABLE memo_templates (template_id TEXT PRIMARY KEY, category TEXT NOT NULL, title TEXT NOT NULL, default_recipient_hint TEXT NOT NULL, header_formula TEXT NOT NULL, body_structure TEXT NOT NULL, closing_formula TEXT NOT NULL)")
        db.execSQL("CREATE TABLE saved_memos (id INTEGER PRIMARY KEY AUTOINCREMENT, template_id TEXT NOT NULL, title TEXT NOT NULL, sender_name TEXT NOT NULL, sender_capacity TEXT NOT NULL DEFAULT '', organization TEXT NOT NULL, recipient TEXT NOT NULL, facts TEXT NOT NULL, attached_articles TEXT NOT NULL, date_prefix TEXT NOT NULL, date_day TEXT NOT NULL, date_month TEXT NOT NULL, date_year TEXT NOT NULL, full_rendered_text TEXT NOT NULL, pdf_file_path TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE legal_cases (case_id TEXT PRIMARY KEY, court TEXT NOT NULL, year TEXT NOT NULL, category TEXT NOT NULL, title TEXT NOT NULL, facts TEXT NOT NULL, defenses TEXT NOT NULL, legal_basis TEXT NOT NULL, ruling TEXT NOT NULL, normalized_search TEXT NOT NULL)")
        db.execSQL("INSERT INTO laws VALUES ('eg_const_2014','الدستور المصري',1,'الدستور','x')")
        db.execSQL("INSERT INTO articles(law_id,article_number,article_number_search,chapter,text,normalized_text,normalized_chapter,sort_order) VALUES ('eg_const_2014','1','1','c','OLD WRONG TEXT','old','c',0)")
        db.execSQL("INSERT INTO favorites VALUES ('eg_const_2014','1',1)")
        db.execSQL("INSERT INTO saved_memos(template_id,title,sender_name,organization,recipient,facts,attached_articles,date_prefix,date_day,date_month,date_year,full_rendered_text,created_at,updated_at) VALUES ('t','my memo','n','o','r','f','a','p','1','1','2026','body',1,1)")
        db.version = 2
        db.close()
        // الصف لازم يكون على القرص قبل أي حاجة: لو ضاع هنا، المشكلة في الكتابة مش في الزرع.
        // The row must be on disk before anything else: if it is lost here, the write is at fault,
        // not the seed.
        val check = SQLiteDatabase.openDatabase(path.path, null, SQLiteDatabase.OPEN_READONLY)
        val rows = check.rawQuery("SELECT COUNT(*) FROM favorites", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else -1
        }
        check.close()
        assertEquals("the old build's favourite row is on disk", 1, rows)
        val prefs = PreferencesManager(ctx)
        prefs.hasSeeded = true
        prefs.contentDataVersion = contentVersion
    }

    /**
     * حقائق الملف اللي الزرع بيتعامل معاه: المسار الفعلي، وإصدار المخطط، وهل جدول favorites موجود،
     * وكام صف فيه. الرسالة بتتحط جوه التأكيدات عشان أي فشل يقول مكان الضياع بالظبط.
     *
     * The facts about the file the seed is working on: the real path, the schema version, whether the
     * favourites table exists, and how many rows it holds. The string goes into the assertions so any
     * failure says exactly where the row was lost.
     */
    private fun fileFacts(label: String): String {
        val expected = ctx.getDatabasePath(dbName()).path
        val db = LegalDatabaseHelper.getInstance(ctx)
        val raw = db.readableDatabase
        val version = raw.rawQuery("PRAGMA user_version", null).use { c -> if (c.moveToFirst()) c.getInt(0) else -1 }
        val table = raw.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='favorites'", null).use { c -> c.count }
        val rows = db.countFavoriteRows()
        return "$label: path=${raw.path} expected=$expected samePath=${raw.path == expected} " +
            "user_version=$version favoritesTable=$table favoritesRows=$rows"
    }

    private fun assertHealthyAfterSeed() {
        val db = LegalDatabaseHelper.getInstance(ctx)
        val laws = db.getLaws()
        // العدد بيتقري من الملفات نفسها، مش رقم ثابت: كل قانون متحطّ في assets لازم يكون موجود بعد الزرع.
        // The count is read from the assets themselves, not a fixed number: every bundled law must be seeded.
        val bundledLaws = ctx.assets.list("laws")!!.filter { it.endsWith(".json") &&!it.contains("index") }.size
        assertEquals(bundledLaws, laws.size)
        val c = db.getLawsInSection("القانون العام").single()
        assertEquals(257, c.articleCount)
        assertEquals(257, c.totalArticles)
        assertEquals(1095, db.getLawsInSection("القانون المدني").single().articleCount)
        assertEquals(1095, db.getLawsInSection("القانون المدني").single().totalArticles)
        // نفس الحكاية للأقسام: عدد الأقسام اللي في الملفات هو اللي لازم يطلع من الزرع.
        // The same for sections: the number in the assets is the number the seed must produce.
        val bundledSections = ctx.assets.list("laws")!!
            .filter { it.endsWith(".json") && !it.contains("index") }
            .map { n -> org.json.JSONObject(ctx.assets.open("laws/$n").bufferedReader().use { r -> r.readText() }).optString("section") }
            .filter { it.isNotEmpty() }.toSet().size
        assertEquals(bundledSections, db.getSections().size)
        val a1 = db.searchArticles("1", "eg_const_2014").first { it.articleNumber == "1" }
        assertTrue(a1.text.contains("جمهورية مصر العربية"))
        // صف المفضلة الأول، وبعدين الـjoin: الرسالتين بيفرّقوا بين ضياع الصف وضياع الربط.
        // The favourite row first, then the join: the two messages tell a lost row from a lost link.
        assertEquals("the favourite row survived the upgrade and the seed\n" + fileFacts("in assertHealthyAfterSeed"), 1, db.countFavoriteRows())
        // المفتاح اللي في الصف زي ما الزرع بيكتبه بالظبط، وإلا الـjoin هو اللي بيرمي الصف.
        // The key in the row is exactly what the seed writes; otherwise the join is what drops it.
        val key = db.readableDatabase.rawQuery("SELECT law_id, article_number FROM favorites", null).use { c ->
            if (c.moveToFirst()) c.getString(0) + "|" + c.getString(1) else "none"
        }
        assertEquals("the stored favourite key matches the seeded article", "eg_const_2014|1", key)
        val fav = db.getFavorites().single()
        assertTrue(fav.text.contains("جمهورية مصر العربية") && !fav.text.contains("OLD WRONG"))
        assertEquals("my memo", db.getMemos().single().title)
    }

    @Test fun oldBuildWithOlderContentVersionReseeds() {
        installOldBuild(contentVersion = 2)
        // بعد installOldBuild مباشرة: الفتح هنا هو اللي بيشغّل onUpgrade، فالحقائق دي بتقول
        // هل الصف ضاع في الترقية نفسها.
        // Straight after installOldBuild: opening here is what runs onUpgrade, so these facts say
        // whether the row was lost in the upgrade itself.
        val before = fileFacts("after installOldBuild")
        AssetJsonLoader(ctx).seedIfNeeded()
        val after = fileFacts("after seed")
        assertEquals("the favourite row is gone\n$before\n$after", 1, LegalDatabaseHelper.getInstance(ctx).countFavoriteRows())
        assertHealthyAfterSeed()
    }

    @Test fun oldBuildWithStaleContentVersionAndEmptyTablesStillSeeds() {
        installOldBuild(contentVersion = LegalDatabaseHelper.CONTENT_VERSION)
        val before = fileFacts("after installOldBuild")
        AssetJsonLoader(ctx).seedIfNeeded() // tables are dropped by onUpgrade, guard must reseed
        val after = fileFacts("after seed")
        assertEquals("the favourite row is gone\n$before\n$after", 1, LegalDatabaseHelper.getInstance(ctx).countFavoriteRows())
        assertHealthyAfterSeed()
    }

    @Test fun freshInstall() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val db = LegalDatabaseHelper.getInstance(ctx)
        assertEquals(257, db.getLawsInSection("القانون العام").single().articleCount)
    }

    @Test fun currentVersionButLawRowHasNoSectionIsRepaired() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val helper = LegalDatabaseHelper.getInstance(ctx)
        helper.writableDatabase.execSQL("UPDATE laws SET section = '', total_articles = 0 WHERE law_id = 'eg_const_2014'")
        // blank section must still be visible in the tree
        assertTrue(helper.getSections().any { it.title ==LegalDatabaseHelper.UNCLASSIFIED_SECTION })
        assertEquals(1, helper.getLawsInSection(LegalDatabaseHelper.UNCLASSIFIED_SECTION).size)
        AssetJsonLoader(ctx).seedIfNeeded()
        assertEquals(257, helper.getLawsInSection("القانون العام").single().articleCount)
    }

    @Test fun currentVersionButLawMissingIsRepaired() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val helper = LegalDatabaseHelper.getInstance(ctx)
        helper.writableDatabase.execSQL("DELETE FROM articles WHERE law_id = 'eg_const_2014'")
        helper.writableDatabase.execSQL("DELETE FROM laws WHERE law_id = 'eg_const_2014'")
        AssetJsonLoader(ctx).seedIfNeeded()
        assertEquals(257, helper.getLawsInSection("القانون العام").single().articleCount)
    }
    @Test fun articleNumberSearchAndFootnotes() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val db = LegalDatabaseHelper.getInstance(ctx)
        val report = StringBuilder()
        // TODO(restore): سطر الـPDF ملزوق ومقلوب، والقايمة اتبنت من قراءته الحرفية — تراجع.
        // TODO(restore): the PDF line is glued and reordered; this list is its literal reading — verify.
        for (q in listOf("150 مكرر 241", "المادة 150 مكرر", "150", "150مكرر", "١٥٠ مكرر", "مكرر 999")) {
            val r = db.searchArticles(q, null)
            report.append("Q[$q] -> ${r.size} results; first5=${r.take(5).map { it.articleNumber }}\n")
        }
        java.io.File("/tmp/search_report.txt").writeText(report.toString())
        assertEquals("150 مكرر", db.searchArticles("150 مكرر", null).first().articleNumber)
        assertEquals("150 مكرر", db.searchArticles("١٥٠ مكرر", null).first().articleNumber)
        assertEquals("150 مكرر", db.searchArticles("150مكرر", null).first().articleNumber)
        assertEquals("150", db.searchArticles("150", null).first().articleNumber)
        assertEquals(1, db.getFootnotes("eg_const_2014", "150 مكرر").size)
        assertTrue(db.getFootnotes("eg_const_2014", "190").single().contains("لم يُحدد موضع"))
        assertTrue(db.getFootnotes("eg_const_2014", "1").isEmpty())
        // article body must not carry the footnote text any more
        val a150 = db.searchArticles("150", "eg_const_2014").first { it.articleNumber == "150" }
        assertTrue(!a150.text.contains("مضافة بموجب"))
    }
}
