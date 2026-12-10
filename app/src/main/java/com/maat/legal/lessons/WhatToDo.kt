package com.maat.legal.lessons

import android.content.Context
import com.maat.legal.util.ErrorLog
import org.json.JSONArray
import org.json.JSONObject

data class WtdCase(
    val id: String,
    val unit: String,
    val question: String,
    val steps: List<String>,
    val documents: List<String>,
    val authority: String,
    val fees: String,
    val duration: String,
    val warnings: List<String>,
    val legalBasis: List<String>,
    val sources: List<String>,
    val needsConfirmation: Boolean,
    val needsConfirmationNote: String
)

data class WtdSection(val title: String, val disclaimer: String, val cases: List<WtdCase>)

/** Reads the bundled «أعمل إيه؟» file. Every string is shown exactly as shipped. */
object WhatToDoRepository {

    /**
     * الملف بيتقرا ويتحلل مرة واحدة، والنتيجة بتفضل في الذاكرة: الشاشة كانت بتفتح الملف وتعمله
     * parse مع كل نداء، والملف ثابت جوه التطبيق مش بيتغير.
     *
     * The file is read and parsed once, and the result stays in memory: the screen used to open and
     * parse it on every call, and the file is fixed inside the app and never changes.
     */
    @Volatile
    private var cache: WtdSection? = null

    fun load(context: Context): WtdSection? {
        cache?.let { return it }
        val app = context.applicationContext
        return try {
            val section = parse(app.assets.open("wtd/wtd.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
            cache = section
            section
        } catch (e: Exception) {
            // الخطأ بيتسجل بدل ما يتبلع في صمت، والشاشة بتقول إن القسم مش متاح.
            // The failure is recorded instead of swallowed, and the screen says the section is unavailable.
            ErrorLog.record(app, "wtd", e)
            null
        }
    }

    /** بيفضّي الكاش، للاختبارات. / Clears the cache, for tests. */
    fun reset() {
        cache = null
    }

    fun parse(json: String): WtdSection {
        val r = JSONObject(json)
        // optString مش getString: القيمة الفاضية أو null في الملف بتتقري نص فاضي، ومابتدخلش
        // القائمة عشان مايبقاش فيه سطر فاضي بيتقري بقارئ الشاشة.
        // optString rather than getString: a missing or null value reads as empty and never enters
        // the list, so there is no blank line for a screen reader to land on.
        fun strings(a: JSONArray?) = if (a == null) emptyList()
        else (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }
        val e = r.getJSONArray("entries")
        val cases = (0 until e.length()).map { i ->
            val c = e.getJSONObject(i)
            val basis = c.optJSONArray("legal_basis")
            val basisLines = if (basis == null) emptyList() else (0 until basis.length()).map { k ->
                val b = basis.getJSONObject(k)
                listOf(b.optString("label"), b.optString("article").let { if (it.isEmpty()) "" else "مادة $it" }, b.optString("law"))
                    .filter { it.isNotEmpty() }.joinToString("، ")
            }
            WtdCase(
                c.getString("id"), c.optString("unit_ar"), c.getString("question"),
                strings(c.optJSONArray("steps")), strings(c.optJSONArray("documents")),
                c.optString("authority"), c.optString("fees"), c.optString("duration"),
                strings(c.optJSONArray("warnings")), basisLines, strings(c.optJSONArray("sources")),
                c.optBoolean("needsConfirmation", true), c.optString("needsConfirmationNote")
            )
        }
        return WtdSection(r.optString("section_ar"), r.optString("disclaimer"), cases)
    }
}
