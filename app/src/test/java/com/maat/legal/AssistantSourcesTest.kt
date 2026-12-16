package com.maat.legal

import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.ui.AssistantActivity
import com.maat.legal.util.SearchIndex
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * نصوص المواد اللي بتتبعت مع سؤال المساعد بتيجي من محرك البحث اللي شاشة البحث الرئيسية بتستخدمه،
 * فالترتيب بالصلة. قبل كده كانت بتيجي من بحث بيشترط كل كلمات السؤال في نفس المادة وبيترتب بهيكل
 * القانون، فسؤال طبيعي زي «إيه شروط عقد البيع؟» كان بيرجع صفر أو مادة مالهاش علاقة.
 *
 * The article texts that ride with an assistant question come from the engine the main search
 * screen uses, so they are in relevance order. Before, they came from a search that wanted every
 * query word in one article and sorted by law hierarchy, so a natural question like "إيه شروط عقد
 * البيع؟" returned nothing or an unrelated article.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AssistantSourcesTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before fun seed() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SearchIndex.reset()
    }

    @After fun reset() {
        SearchIndex.reset()
    }

    @Test fun aNaturalQuestionGetsSourcesInSearchOrder() {
        val question = "إيه شروط عقد البيع؟"
        val sources = AssistantActivity.sourcesFor(ctx, question)
        assertTrue("a natural question got no sources", sources.isNotEmpty())
        assertTrue("more sources than the cap", sources.size <= AssistantActivity.SOURCES_LIMIT)
        assertTrue("a source with no text", sources.all { it.text.isNotBlank() })
        val top = SearchIndex.engine(ctx).search(question, 1).firstOrNull()?.article
        assertTrue("the engine found nothing to compare with", top != null)
        assertEquals(
            "the first source is not the engine's first hit",
            top!!.articleNumber.trim(),
            sources[0].article.trim()
        )
    }

    @Test fun aLegalTermStillGetsSources() {
        for (question in listOf("الشفعة", "التقادم")) {
            val sources = AssistantActivity.sourcesFor(ctx, question)
            assertTrue("«$question» got no sources", sources.isNotEmpty())
            assertTrue("a source for «$question» has no text", sources.all { it.text.isNotBlank() })
        }
    }
}
