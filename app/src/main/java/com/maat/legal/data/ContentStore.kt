package com.maat.legal.data

import android.content.Context
import com.maat.legal.model.LawArticle
import com.maat.legal.model.LawDocument
import com.maat.legal.model.LawSection
import com.maat.legal.model.LegalCase
import com.maat.legal.model.MemoTemplate
import com.maat.legal.util.ArabicTextNormalizer

/**
 * قراءة المحتوى: القوانين والأقسام والمواد والهوامش. اتطلعت من كلاس قاعدة البيانات الكبير ومفيش
 * فيها أي تغيير في السلوك.
 *
 * Reading the content: the laws, the sections, the articles and the footnotes. Lifted out of the
 * large database class with no change in behaviour.
 */
class ContentStore(base: Context) {

    private val context: Context = base.applicationContext
    // الاتصال بياخد من MaatDatabase كل مرة، فلو حد صفّر الـsingleton (الاختبارات) مفيش مقبض قديم.
    // The connection comes from MaatDatabase every time, so a reset singleton (tests) leaves no
    // stale handle behind.
    private val db: MaatDatabase get() = MaatDatabase.getInstance(context)

    fun getLaws(): List<LawDocument> {
        val out = ArrayList<LawDocument>()
        db.readableDatabase.rawQuery(
            "SELECT law_id, law_title, hierarchy_level, hierarchy_label, last_updated " +
                "FROM laws ORDER BY hierarchy_level ASC, law_title ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LawDocument(
                        lawId = c.getString(0),
                        lawTitle = c.getString(1),
                        hierarchyLevel = c.getInt(2),
                        hierarchyLabel = c.getString(3),
                        lastUpdated = c.getString(4)
                    )
                )
            }
        }
        return out
    }

    /** Sections come from the law files, ordered by section_order then title. */
    fun getSections(): List<LawSection> {
        val out = ArrayList<LawSection>()
        db.readableDatabase.rawQuery(
            "SELECT COALESCE(NULLIF(section, ''), ?) AS sec, COUNT(*) FROM laws " +
                "GROUP BY sec ORDER BY MIN(section_order) ASC, sec ASC",
            arrayOf(UNCLASSIFIED_SECTION)
        ).use { c -> while (c.moveToNext()) out.add(LawSection(c.getString(0), c.getInt(1))) }
        return out
    }

    /** Laws of one section with coverage (articles present vs. total in the instrument). */
    fun getLawsInSection(section: String): List<LawDocument> {
        val out = ArrayList<LawDocument>()
        db.readableDatabase.rawQuery(
            "SELECT l.law_id, l.law_title, l.hierarchy_level, l.hierarchy_label, l.last_updated, " +
                "l.instrument, l.section, l.section_order, l.total_articles, " +
                "(SELECT COUNT(*) FROM articles a WHERE a.law_id = l.law_id), l.source_note, " +
                "l.source_url, l.source_official, l.last_verified_at, l.status_line, l.status_warn, l.notices, l.verification " +
                "FROM laws l WHERE COALESCE(NULLIF(l.section, ''), ?) = ? " +
                "ORDER BY l.hierarchy_level ASC, l.law_title ASC",
            arrayOf(UNCLASSIFIED_SECTION, section)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LawDocument(
                        lawId = c.getString(0), lawTitle = c.getString(1),
                        hierarchyLevel = c.getInt(2), hierarchyLabel = c.getString(3),
                        lastUpdated = c.getString(4), instrument = c.getString(5),
                        section = c.getString(6), sectionOrder = c.getInt(7),
                        totalArticles = c.getInt(8), articleCount = c.getInt(9),
                        sourceNote = c.getString(10),
                        sourceUrl = c.getString(11), sourceOfficial = c.getInt(12),
                        lastVerifiedAt = c.getString(13), statusLine = c.getString(14),
                        statusWarn = c.getInt(15) == 1, notices = c.getString(16),
                        verification = c.getString(17)
                    )
                )
            }
        }
        return out
    }

    /** Every law with its real article count, for the "text is not in the app yet" check. */
    fun getAllLaws(): List<LawDocument> {
        val out = ArrayList<LawDocument>()
        db.readableDatabase.rawQuery(
            "SELECT l.law_id, l.law_title, l.hierarchy_level, l.hierarchy_label, l.last_updated, " +
                "l.instrument, l.section, l.section_order, l.total_articles, " +
                "(SELECT COUNT(*) FROM articles a WHERE a.law_id = l.law_id), l.source_note, " +
                "l.source_url, l.source_official, l.last_verified_at, l.status_line, l.status_warn, l.notices, l.verification " +
                "FROM laws l ORDER BY l.section_order ASC, l.law_title ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LawDocument(
                        lawId = c.getString(0), lawTitle = c.getString(1),
                        hierarchyLevel = c.getInt(2), hierarchyLabel = c.getString(3),
                        lastUpdated = c.getString(4), instrument = c.getString(5),
                        section = c.getString(6), sectionOrder = c.getInt(7),
                        totalArticles = c.getInt(8), articleCount = c.getInt(9),
                        sourceNote = c.getString(10),
                        sourceUrl = c.getString(11), sourceOfficial = c.getInt(12),
                        lastVerifiedAt = c.getString(13), statusLine = c.getString(14),
                        statusWarn = c.getInt(15) == 1, notices = c.getString(16),
                        verification = c.getString(17)
                    )
                )
            }
        }
        return out
    }

    /** law_id -> (article rows, section) as stored, for the self-check in the loader. */
    fun storedLawState(): Map<String, Pair<Int, String>> {
        val out = HashMap<String, Pair<Int, String>>()
        db.readableDatabase.rawQuery(
            "SELECT l.law_id, (SELECT COUNT(*) FROM articles a WHERE a.law_id = l.law_id), l.section FROM laws l",
            null
        ).use { c -> while (c.moveToNext()) out[c.getString(0)] = Pair(c.getInt(1), c.getString(2)) }
        return out
    }

    /** Amendment footnotes of one article, already formatted for display; empty when none. */
    fun getFootnotes(lawId: String, articleNumber: String): List<String> {
        db.readableDatabase.rawQuery(
            "SELECT footnotes FROM articles WHERE law_id = ? AND article_number = ? LIMIT 1",
            arrayOf(lawId, articleNumber)
        ).use { c ->
            if (!c.moveToFirst()) return emptyList()
            val raw = c.getString(0)
            if (raw.isNullOrEmpty()) return emptyList()
            return try {
                val arr = org.json.JSONArray(raw)
                (0 until arr.length()).map { arr.getString(it) }
            } catch (e: Exception) { emptyList() }
        }
    }

    /** One article by its law and number, or null when the content no longer has it. */
    fun getArticleByNumber(lawId: String, articleNumber: String): LawArticle? {
        val sql = "SELECT a.id, a.law_id, l.law_title, a.article_number, a.chapter, a.text, a.sort_order, " +
            "a.marker, a.note, a.amendment_text, l.status_line, l.status_warn, l.source_official, l.verification, l.last_verified_at, a.amend_history, l.source_url " +
            "FROM articles a JOIN laws l ON l.law_id = a.law_id WHERE a.law_id = ? AND a.article_number = ? LIMIT 1"
        return ArticleRows.map(db.readableDatabase.rawQuery(sql, arrayOf(lawId, articleNumber))).firstOrNull()
    }

    fun lawExists(lawId: String): Boolean {
        db.readableDatabase.rawQuery("SELECT 1 FROM laws WHERE law_id = ? LIMIT 1", arrayOf(lawId)).use { c ->
            return c.moveToNext()
        }
    }

    fun nextSortOrder(lawId: String): Int {
        db.readableDatabase.rawQuery("SELECT COALESCE(MAX(sort_order), 0) + 1 FROM articles WHERE law_id = ?", arrayOf(lawId)).use { c ->
            return if (c.moveToNext()) c.getInt(0) else 1
        }
    }

    // ------------------------------------------------------- memo templates and cases


    fun getTemplateCategories(): List<String> {
        val out = ArrayList<String>()
        db.readableDatabase.rawQuery(
            "SELECT DISTINCT category FROM memo_templates ORDER BY category ASC", null
        ).use { c -> while (c.moveToNext()) out.add(c.getString(0)) }
        return out
    }


    fun getTemplates(category: String?): List<MemoTemplate> {
        val sql = "SELECT template_id, category, title, default_recipient_hint, header_formula, " +
            "body_structure, closing_formula FROM memo_templates"
        val args: Array<String>? = if (category != null) {
            arrayOf(category)
        } else null
        val fullSql = if (category != null) "$sql WHERE category = ? ORDER BY title ASC" else "$sql ORDER BY title ASC"

        val out = ArrayList<MemoTemplate>()
        db.readableDatabase.rawQuery(fullSql, args).use { c ->
            while (c.moveToNext()) {
                out.add(
                    MemoTemplate(
                        templateId = c.getString(0),
                        category = c.getString(1),
                        title = c.getString(2),
                        defaultRecipientHint = c.getString(3),
                        headerFormula = c.getString(4),
                        bodyStructure = c.getString(5),
                        closingFormula = c.getString(6)
                    )
                )
            }
        }
        return out
    }


    fun getTemplate(templateId: String): MemoTemplate? = getTemplates(null).firstOrNull { it.templateId == templateId }


    fun getCaseCategories(): List<String> {
        val out = ArrayList<String>()
        db.readableDatabase.rawQuery(
            "SELECT DISTINCT category FROM legal_cases ORDER BY category ASC", null
        ).use { c -> while (c.moveToNext()) out.add(c.getString(0)) }
        return out
    }


    fun getCases(category: String?, query: String?): List<LegalCase> {
        val where = StringBuilder("1 = 1")
        val args = ArrayList<String>()

        if (category != null) {
            where.append(" AND category = ?")
            args.add(category)
        }
        val normalized = ArabicTextNormalizer.normalize(query)
        if (normalized.isNotEmpty()) {
            where.append(" AND normalized_search LIKE ?")
            args.add("%$normalized%")
        }

        val out = ArrayList<LegalCase>()
        db.readableDatabase.rawQuery(
            "SELECT case_id, court, year, category, title, facts, defenses, legal_basis, ruling " +
                "FROM legal_cases WHERE $where ORDER BY year DESC, title ASC",
            args.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LegalCase(
                        caseId = c.getString(0),
                        court = c.getString(1),
                        year = c.getString(2),
                        category = c.getString(3),
                        title = c.getString(4),
                        facts = c.getString(5),
                        defenses = c.getString(6),
                        legalBasis = c.getString(7),
                        ruling = c.getString(8)
                    )
                )
            }
        }
        return out
    }

    companion object {
        /**
         * عنوان قسم القوانين اللي مفيهاش قسم في ملفاتها. الثابت مكانه هنا لأنه بيخص المحتوى،
         * والغلاف القديم سايب عليه اسم بديل فمفيش منادي بيتغير.
         *
         * The section title for laws whose files carry no section. The constant lives here because it
         * belongs to the content; the old wrapper keeps an alias, so no caller changes.
         */
        const val UNCLASSIFIED_SECTION = "غير مصنّف"

        /** بترتفع مع الملفات المرفقة عشان الزرع يحصل مرة واحدة. / Bump with the bundled assets to re-seed once. */
        const val CONTENT_VERSION = 11
    }
}
