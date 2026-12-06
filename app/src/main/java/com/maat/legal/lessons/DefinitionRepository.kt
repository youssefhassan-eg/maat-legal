package com.maat.legal.lessons

import android.content.Context
import org.json.JSONObject

/**
 * The bundled definitions corpus: every entry copied verbatim from a named source, with the page
 * it came from. Nothing here is written from memory; an entry that could not be sourced is not in
 * the shipped list at all, and the file records it separately under "unsourced".
 *
 * The file is replaced wholesale when the corpus grows, so no term is hardcoded in the app.
 */
data class DefinitionEntry(
    val id: String,
    val section: String,
    val term: String,
    val variants: List<String>,
    val definition: String,
    val sourceAuthor: String,
    val sourceWork: String,
    val locator: String,
    val locatorLabel: String,
    val sourceUrl: String,
    /** true when the wording was checked against the source itself. */
    val verified: Boolean,
    /** "page_image", "official_text_source", "ocr_text_only", or empty when the file says nothing. */
    val verification: String,
    /** true for the one entry that answers its term by name; two entries may share a name, only one is canonical. */
    val canonical: Boolean = false
) {
    /** The sentence under the definition. Never claims a page check the file does not record.*/
    val sourceLine: String
        get() {
            val where = listOf(sourceAuthor, sourceWork).filter { it.isNotBlank()
}.joinToString("، ")
            val page = if (locator.isBlank()) "" else "، $locatorLabel $locator"
            return where + page
        }

    /** A spoken warning for an entry that was read from OCR rather than the printed page. */
    val verificationNote: String?
        get() = when {
            verification == "ocr_text_only" -> "النص ده متقري من OCR، ماتقابلش على صورة الصفحة المطبوعة."
            !verified -> "التعريف ده لسه ماتأكدش على المصدر."
            else -> null
        }
}

object DefinitionRepository {

    /**
     * التعريفات بتتقري من الأصول مرة واحدة وبتتخزن في الذاكرة؛ إعادة قراءة الملف وتحليله في كل
     * نداء كانت بتضغط الذاكرة والقرص على الأجهزة الصغيرة.
     * The definitions are read from assets once and kept in memory; re-reading and parsing the file
     * on every call was pressing memory and disk on small devices.
     */
    @Volatile private var cached: List<DefinitionEntry>? = null
    private val lock = Any()

    fun all(context: Context): List<DefinitionEntry> {
        cached?.let { return it }
        synchronized(lock) {
            cached?.let { return it }
            val loaded = try {
                val root = JSONObject(read(context))
                val arr = root.optJSONArray("definitions") ?: return emptyList()
                (0 until arr.length()).mapNotNull { i -> entry(arr.optJSONObject(i) ?:return@mapNotNull null) }
            } catch (e: Exception) { emptyList() }
            cached = loaded
            return loaded
        }
    }

    fun bySection(context: Context): List<Pair<String, List<DefinitionEntry>>> =
        all(context).groupBy { it.section }.toList()

    fun find(context: Context, id: String): DefinitionEntry? = all(context).firstOrNull { it.id == id }

    private fun entry(o: JSONObject): DefinitionEntry {
        val variants = ArrayList<String>()
        o.optJSONArray("variants")?.let { a -> for (i in 0 until a.length()) variants.add(a.optString(i)) }
        return DefinitionEntry(
            id = o.optString("id"),
            section = o.optString("section"),
            term = o.optString("term"),
            variants = variants,
            definition = o.optString("definition"),
            sourceAuthor = o.optString("source_author"),
            sourceWork = o.optString("source_work"),
            locator = o.optString("locator"),
            locatorLabel = o.optString("locator_label", "صفحة"),
            sourceUrl = o.optString("source_url"),
            verified = o.optBoolean("verified", false),
            verification = o.optString("verification"),
            canonical = o.optBoolean("canonical", false)
        )
    }

    private fun read(context: Context): String =
        context.assets.open("definitions/definitions.json").bufferedReader().use { it.readText() }
}
