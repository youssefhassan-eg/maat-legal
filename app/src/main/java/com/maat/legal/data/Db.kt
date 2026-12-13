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

    /** للاختبارات: ترجّع الحالة لأولها. / For tests: back to the starting state. */
    fun reset() {
        synchronized(this) {
            contentStore = null
            searchStore = null
            userStore = null
            updateStore = null
            rulingsStore = null
        }
    }
}
