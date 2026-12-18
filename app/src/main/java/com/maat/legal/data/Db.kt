package com.maat.legal.data

import android.content.Context

/**
 * واجهة واحدة للمخازن: الشاشات بتنادي `Db.content(ctx)` و`Db.search(ctx)` بدل ما تمسك كلاس قاعدة
 * البيانات الكبير. المخازن بتتشارك نفس الاتصال الواحد في [MaatDatabase].
 */
object Db {

    @Volatile private var contentStore: ContentStore? = null
    @Volatile private var searchStore: ArticleSearchStore? = null
    @Volatile private var userStore: UserStore? = null
    @Volatile private var updateStore: ContentUpdateStore? = null
    @Volatile private var rulingsStore: CassationRulingsStore? = null
    @Volatile private var lawyerStore: LawyerStore? = null

    /** جدول الجلسات، منفصل عن الأرشيف. / The session table, apart from the archive. */
    @Volatile
    private var sessionStore: SessionStore? = null

    fun content(context: Context): ContentStore =
        contentStore ?: synchronized(this) {
            contentStore ?: ContentStore(context.applicationContext).also { contentStore = it }
        }

    fun search(context: Context): ArticleSearchStore =
        searchStore ?: synchronized(this) {
            searchStore ?: ArticleSearchStore(context.applicationContext).also { searchStore = it }
        }

    fun user(context: Context): UserStore =
        userStore ?: synchronized(this) {
            userStore ?: UserStore(context.applicationContext).also { userStore = it }
        }

    fun updates(context: Context): ContentUpdateStore =
        updateStore ?: synchronized(this) {
            updateStore ?: ContentUpdateStore(context.applicationContext).also { updateStore = it }
        }

    fun rulings(context: Context): CassationRulingsStore =
        rulingsStore ?: synchronized(this) {
            rulingsStore ?: CassationRulingsStore(context.applicationContext).also { rulingsStore = it }
        }

    /**
     * أرشيف المحامي: موكلين وقضايا ونوتات، على الجهاز بس. مستقل عن مخازن المحتوى عشان يفضل
     * محلي ومابيتزامنش.
     * The lawyer's archive: clients, cases and notes, on the device only. It sits apart from the
     * content stores so it stays local and is never synced.
     */
    fun lawyer(context: Context): LawyerStore =
        lawyerStore ?: synchronized(this) {
            lawyerStore ?: LawyerStore(context.applicationContext).also { lawyerStore = it }
        }

    /**
     * جدول الجلسات: مواعيد المحامي على الجهاز بس، مستقل عن أرشيف الموكلين.
     * The session table: the lawyer's schedule on the device only, apart from the client archive.
     */
    fun sessions(context: Context): SessionStore =
        sessionStore ?: synchronized(this) {
            sessionStore ?: SessionStore(context.applicationContext).also { sessionStore = it }
        }

    /** للاختبارات: ترجّع الحالة لأولها. / For tests: back to the starting state. */
    fun reset() {
        synchronized(this) {
            contentStore = null
            searchStore = null
            userStore = null
            updateStore = null
            rulingsStore = null
            lawyerStore = null
            sessionStore = null
        }
    }
}
