package com.maat.legal.data

import android.content.Context

/**
 * واجهة واحدة للمخازن: الشاشات بتنادي `Db.content(ctx)` و`Db.search(ctx)` بدل ما تمسك كلاس قاعدة
 * البيانات الكبير. المخازن بتتشارك نفس الاتصال الواحد في [MaatDatabase].
 *
 * One door to the stores: screens call `Db.content(ctx)` and `Db.search(ctx)` instead of holding the
 * large database class. Every store shares the same single connection in [MaatDatabase].
 */
object Db {

    @Volatile private var contentStore: ContentStore? = null
    @Volatile private var searchStore: ArticleSearchStore? = null

    fun content(context: Context): ContentStore =
        contentStore ?: synchronized(this) {
            contentStore ?: ContentStore(context.applicationContext).also { contentStore = it }
        }

    fun search(context: Context): ArticleSearchStore =
        searchStore ?: synchronized(this) {
            searchStore ?: ArticleSearchStore(context.applicationContext).also { searchStore = it }
        }

    /** للاختبارات: ترجّع الحالة لأولها. / For tests: back to the starting state. */
    fun reset() {
        synchronized(this) {
            contentStore = null
            searchStore = null
        }
    }
}
