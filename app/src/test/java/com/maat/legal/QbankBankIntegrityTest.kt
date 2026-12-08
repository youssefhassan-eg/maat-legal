package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.Db
import com.maat.legal.util.QbankIndex
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * بنك الأسئلة بعد ما اتضافت أسئلة القوانين الثمانية: الفهرس فيه ٨٣٠٩ سؤال، وكل سؤال في الدلتا
 * وصل للفهرس، وكل إشارة لمادة (`answer_refs`) بتتحل لمادة موجودة فعلًا في التطبيق — يعني الكارت
 * بيفتح المادة اللي بيسأل عنها، مش بيقول «المادة مش موجودة».
 *
 * The question bank after the eight laws' questions were added: the index holds 8,309 questions,
 * every question in the delta reached the index, and every `answer_refs` entry resolves to an
 * article the app really holds — the card opens the article it asks about instead of saying the
 * article is missing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QbankBankIntegrityTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() {
        QbankIndex.reset()
        AssetJsonLoader(ctx).seedIfNeeded()
    }

    /** القانون ومواده زي ما هما في ملفات الأصول، من غير قاعدة البيانات. */
    /** Every law and its article numbers, exactly as the bundled asset files carry them. */
    private fun bundledArticles(): Map<String, Set<String>> {
        val out = LinkedHashMap<String, Set<String>>()
        for (name in ctx.assets.list("laws").orEmpty()) {
            val text = ctx.assets.open("laws/$name").bufferedReader().use { it.readText() }
            val o = JSONObject(text)
            val nums = HashSet<String>()
            val arr = o.optJSONArray("articles")
            for (i in 0 until (arr?.length() ?: 0)) {
                nums.add(arr!!.getJSONObject(i).optString("article_number").trim())
            }
            out[o.optString("law_id")] = nums
        }
        return out
    }

    /** ملف الدلتا اللي جه مع الأسئلة الجديدة، بيتقرا من موارد الاختبار. */
    /** The delta file that came with the new questions, read from the test resources. */
    private fun delta(): JSONObject {
        val name = "qbank/maat-qbank-delta-gafi-8-laws-v1.json"
        val text = javaClass.classLoader?.getResourceAsStream(name)?.bufferedReader()?.use { it.readText() }
            ?: javaClass.getResourceAsStream("/$name")?.bufferedReader()?.use { it.readText() }
            ?: java.io.File("src/test/resources/$name").takeIf { it.isFile }?.readText()
        assertTrue("ملف الدلتا موجود مع الاختبارات / the delta file ships with the tests", text != null)
        return JSONObject(text!!)
    }

    @Test fun theIndexHoldsEveryQuestionIncludingAllOfTheDelta() {
        val entries = QbankIndex.entries(ctx)
        assertEquals("عدد أسئلة الفهرس", 8309, entries.size)
        val questions = entries.map { it.question }.toSet()
        val qs = delta().getJSONArray("questions")
        assertEquals("أسئلة الدلتا", 435, qs.length())
        val missing = ArrayList<String>()
        for (i in 0 until qs.length()) {
            val q = qs.getJSONObject(i).optString("question").trim()
            if (q !in questions) missing.add(q)
        }
        // السؤال اللي في الدلتا لازم يكون في الفهرس بنصه، مش بعدد بس.
        // A delta question must be in the index by its own wording, not just counted.
        assertEquals("كل سؤال في الدلتا وصل للفهرس", emptyList<String>(), missing)
    }

    @Test fun everyQuestionInTheIndexPointsAtAnArticleTheAppHas() {
        val bundled = bundledArticles()
        val missing = ArrayList<String>()
        for (e in QbankIndex.entries(ctx)) {
            if (bundled[e.lawId]?.contains(e.number) != true) missing.add("${e.lawId}|${e.number}")
        }
        assertEquals("كل سؤال في الفهرس بيشير لمادة موجودة", emptyList<String>(), missing)
    }

    @Test fun everyAnswerRefInTheDeltaOpensItsArticle() {
        val bundled = bundledArticles()
        val db = Db.content(ctx)
        val qs = delta().getJSONArray("questions")
        val bad = ArrayList<String>()
        var refs = 0
        for (i in 0 until qs.length()) {
            val q = qs.getJSONObject(i)
            val arr = q.optJSONArray("answer_refs")
            val id = q.optString("id")
            if (arr == null || arr.length() == 0) {
                bad.add("$id من غير answer_refs")
                continue
            }
            for (j in 0 until arr.length()) {
                refs++
                val ref = arr.getString(j)
                val bar = ref.indexOf('|')
                if (bar <= 0) {
                    bad.add("$ref مكتوب غلط")
                    continue
                }
                val law = ref.substring(0, bar)
                val number = ref.substring(bar + 1)
                if (bundled[law]?.contains(number) != true) bad.add("$ref مش في الأصول")
                else if (db.getArticleByNumber(law, number) == null) bad.add("$ref مش في القاعدة")
            }
        }
        assertEquals("الإشارات كلها بتتحل", emptyList<String>(), bad)
        // ٤٣٥ سؤال، منهم ١٩ سؤال بيشيروا لأكتر من مادة، فالإجمالي ٤٥٤ إشارة.
        // 435 questions, 19 of which point at more than one article, so 454 references.
        assertEquals("عدد الإشارات زي ما هو في الملف", 454, refs)
    }
}
