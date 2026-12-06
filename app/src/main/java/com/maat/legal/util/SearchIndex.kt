package com.maat.legal.util

import android.content.Context
import com.maat.legal.data.LegalDatabaseHelper

/**
 * فهرس البحث وفهرس التعريفات: بيتعملوا مرة واحدة في عمر العملية، مش مرة كل شاشة ولا كل لفّة.
 * الشاشة بتتلف (rotation) فبتتقفل وتتفتح من جديد، والفهرس كان بيتصفّر معاها، فكل لفّة كانت
 * بتقرا ٥٦٣٠ مادة من قاعدة البيانات من أول وجديد.
 *
 * The search index and the definitions index: built once in the process's life, not once per screen
 * or per rotation. A rotation closes and reopens the screen, and the index used to be dropped with
 * it, so every rotation read the whole corpus out of SQLite again.
 */
object SearchIndex {

    @Volatile private var engine: SmartSearch? = null
    @Volatile private var definitions: DefinitionSearch? = null

    /** عدد مرات بناء فهرس المواد؛ الاختبار بيتأكد إنه مرة واحدة مهما لفّت الشاشة. */
    /** How many times the article index was built; a test checks it stays one across rotations. */
    @Volatile var builds: Int = 0
        private set

    fun engine(context: Context): SmartSearch {
        engine?.let { return it }
        synchronized(this) {
            engine?.let { return it }
            val ctx = context.applicationContext
            val all = LegalDatabaseHelper.getInstance(ctx).searchArticles(null, null, 100000)
            val built = SmartSearch(all, SynonymExpander.get(ctx), QuestionIndex.load(ctx))
            builds++
            engine = built
            return built
        }
    }

    fun definitions(context: Context): DefinitionSearch {
        definitions?.let { return it }
        synchronized(this) {
            definitions?.let { return it }
            val built = DefinitionSearch(context.applicationContext)
            definitions = built
            return built
        }
    }

    /** للاختبارات: ترجّع الحالة لأولها. / For tests: back to the starting state. */
    fun reset() {
        synchronized(this) {
            engine = null
            definitions = null
            builds = 0
        }
    }
}
