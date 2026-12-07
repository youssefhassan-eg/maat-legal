package com.maat.legal.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.maat.legal.model.LawArticle
import com.maat.legal.model.LawDocument
import com.maat.legal.model.LawSection
import com.maat.legal.model.LegalCase
import com.maat.legal.model.MemoTemplate
import com.maat.legal.model.SavedMemo
import com.maat.legal.util.ArabicTextNormalizer

/**
 * Offline store for Ma'at.
 *
 * Two kinds of tables live here:
 * - static content (laws, articles, memo_templates, legal_cases) rebuilt from assets
 * - user data (favorites, saved_memos) which must survive every content re-seed
 *
 * Search is a normalized LIKE, not FTS: Arabic needs substring matching
 * ("تظلم" must find "التظلمات"), which token-based FTS cannot do. Do not add an
 * index on normalized_text, a leading-wildcard LIKE will not use it.
 */
class LegalDatabaseHelper private constructor(context: Context) {

    private val appContext: Context = context.applicationContext

    /** الاتصال والمخطط في [MaatDatabase]؛ الكلاس ده بقى قراءة وكتابة بس. */
    /** The connection and the schema live in [MaatDatabase]; this class is reads and writes only. */
    private val db: MaatDatabase = MaatDatabase.getInstance(appContext)

    // نفس الاسمين اللي كانوا جايين من SQLiteOpenHelper، فكل الاستعلامات تحت مابتغيرتش، والحارس
    // بيفضل في مكان واحد جوه MaatDatabase.
    // The same two names SQLiteOpenHelper used to give, so every query below stays untouched, and
    // the guard stays in one place inside MaatDatabase.
    val readableDatabase: SQLiteDatabase get() = db.readableDatabase
    val writableDatabase: SQLiteDatabase get() = db.writableDatabase

    fun close() = db.close()

    // مخزن المحتوى ومخزن البحث: الميثودات تحت بقت سطور بتروّح عليهم، والمنادين زي ما هم.
    // The content store and the search store: the methods below are one-line forwards, and the
    // callers stay as they are.
    private val content: ContentStore by lazy { ContentStore(appContext) }
    private val search: ArticleSearchStore by lazy { ArticleSearchStore(appContext) }
    private val user: UserStore by lazy { UserStore(appContext) }
    private val updates: ContentUpdateStore by lazy { ContentUpdateStore(appContext) }

    // ---------------------------------------------------------------- laws

    fun getLaws(): List<LawDocument> = content.getLaws()

    /** Sections come from the law files, ordered by section_order then title. */
    fun getSections(): List<LawSection> = content.getSections()

    /** Laws of one section with coverage (articles present vs. total in the instrument). */
    fun getLawsInSection(section: String): List<LawDocument> = content.getLawsInSection(section)

    /** Every law with its real article count, for the "text is not in the app yet" check. */
    fun getAllLaws(): List<LawDocument> = content.getAllLaws()

    /** law_id -> (article rows, section) as stored, for the self-check in the loader. */
    fun storedLawState(): Map<String, Pair<Int, String>> = content.storedLawState()

    /** Amendment footnotes of one article, already formatted for display; empty when none. */
    fun getFootnotes(lawId: String, articleNumber: String): List<String> = content.getFootnotes(lawId, articleNumber)

    /** Number of favorite rows, including ones whose article is no longer in the content. */
    fun countFavoriteRows(): Int = user.countFavoriteRows()
    // ------------------------------------------------------------- articles

    /**
     * @param query free text, an article number, or blank to browse
     * @param lawId null means every law ("كل القوانين")
     */
    fun searchArticles(query: String?, lawId: String?, limit: Int = 200): List<LawArticle> = search.searchArticles(query, lawId, limit)

    fun countArticles(query: String?, lawId: String?): Int = search.countArticles(query, lawId)

    // ------------------------------------------------------------ favorites
    fun isFavorite(lawId: String, articleNumber: String): Boolean = user.isFavorite(lawId, articleNumber)
    /** @return the new favorite state: true when it was added. */
    fun toggleFavorite(lawId: String, articleNumber: String): Boolean = user.toggleFavorite(lawId, articleNumber)
    fun getFavorites(): List<LawArticle> = user.getFavorites()
    // ----------------------------------------------------------- personal notes

    /** Notes are user data like favorites: keyed by (law, article number), so a content re-seed never loses them. */
    fun getNote(lawId: String, articleNumber: String): String = user.getNote(lawId, articleNumber)
    /** Saves the note; an empty note deletes it. */
    fun setNote(lawId: String, articleNumber: String, note: String) = user.setNote(lawId, articleNumber, note)
    /** Articles that carry a note, newest note first. */
    fun getNotedArticles(): List<LawArticle> = user.getNotedArticles()
    // -------------------------------------------------- editable lesson summaries

    /**
     * ملخص الدرس اللي بيكتبه الطالب بنفسه. صف واحد لكل درس، وبيتحفظ محليًا زي الملاحظات،
     * فإعادة تحميل المحتوى مش بتمسحه.
     * The lesson summary the student writes themselves. One row per lesson, stored locally like the
     * notes, so a content re-seed never wipes it.
     */
    fun getLessonSummary(lessonId: String): String = user.getLessonSummary(lessonId)
    /** Saves the summary; an empty summary deletes it, the same way a note does. */
    fun setLessonSummary(lessonId: String, summary: String) = user.setLessonSummary(lessonId, summary)
    // ------------------------------------------------------- law text updates
    /**
     * Writes corrected article text into the live rows, so search, favorites,
     * notes and every screen see the new text without any other change.
     * An article the bundled content does not have is added only when the
     * payload says which chapter it belongs to and the law itself exists.
     * @return how many articles were written
     */
    fun applyLawUpdate(version: Int, items: List<com.maat.legal.data.LawUpdate.Item>): Int = updates.applyLawUpdate(version, items)
    /** True when the text of this article came from a published correction. */
    fun hasArticleUpdate(lawId: String, articleNumber: String): Boolean = updates.hasArticleUpdate(lawId, articleNumber)
    /**
     * Puts the stored corrections back after a re-seed replaced the article rows.
     * @return how many articles were restored
     */
    fun applyStoredUpdates(): Int = updates.applyStoredUpdates()
    /** One article by its law and number, or null when the content no longer has it. */
    fun getArticleByNumber(lawId: String, articleNumber: String): LawArticle? = content.getArticleByNumber(lawId, articleNumber)

    // ------------------------------------------------------- memo templates
    fun getTemplateCategories(): List<String> = content.getTemplateCategories()
    fun getTemplates(category: String?): List<MemoTemplate> = content.getTemplates(category)
    fun getTemplate(templateId: String): MemoTemplate? = content.getTemplate(templateId)
    // ---------------------------------------------------------- saved memos
    fun saveMemo(memo: SavedMemo): Long = user.saveMemo(memo)
    fun getMemos(): List<SavedMemo> = user.getMemos()
    fun deleteMemo(id: Long) = user.deleteMemo(id)
    // --------------------------------------------------------------- cases
    fun getCaseCategories(): List<String> = content.getCaseCategories()
    fun getCases(category: String?, query: String?): List<LegalCase> = content.getCases(category, query)
    companion object {
        const val DB_NAME = "maat_legal.db"

        /** 2: saved_memos.sender_capacity added. */
        /** Shown for any law whose file gives no section, so a law can never vanish from the tree. */
        const val UNCLASSIFIED_SECTION = ContentStore.UNCLASSIFIED_SECTION
        const val DB_VERSION = 6

        /** Bump together with the bundled assets to trigger a one-time re-seed. */
        const val CONTENT_VERSION = 11

        @Volatile
        private var instance: LegalDatabaseHelper? = null

        fun getInstance(context: Context): LegalDatabaseHelper =
            instance ?: synchronized(this) {
                instance ?: LegalDatabaseHelper(context).also { instance = it }
            }
    }
}
