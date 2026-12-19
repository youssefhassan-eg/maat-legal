package com.maat.legal.data

import android.content.ContentValues
import android.content.Context
import android.util.Log
import com.maat.legal.BuildConfig
import com.maat.legal.util.ArabicTextNormalizer
import org.json.JSONObject

/**
 * Seeds the static SQLite tables from the JSON bundled in assets/.
 *
 * Runs once per CONTENT_VERSION, inside a single transaction, on a background
 * thread. User tables (favorites, saved_memos) are never touched: favorites are
 * re-linked by (law_id, article_number) at read time, and saved memos keep their
 * own copy of every attached article.
 */
class AssetJsonLoader(private val context: Context) {

    data class SeedResult(
        val laws: Int,
        val articles: Int,
        val templates: Int,
        val cases: Int,
        val elapsedMs: Long
    )

    private val prefs = PreferencesManager(context)

    /** @return the seed result, or null when the bundled content is already loaded. */
    fun seedIfNeeded(): SeedResult? = synchronized(SEED_LOCK) {
        val versionMatches = prefs.hasSeeded &&
            prefs.contentDataVersion >= ContentStore.CONTENT_VERSION
        // A version bump on the database side wipes the static tables. Check the
        // tables themselves as well, so a forgotten CONTENT_VERSION bump cannot
        // leave the app running on an empty encyclopedia.
        val contentPresent = com.maat.legal.data.Db.content(context).hasAnyLaw()
        // Cheap path, taken on every launch after the first: the tables must match the
        // fingerprint recorded by the last seed of THIS build. One small query, no JSON.
        if (versionMatches && contentPresent && storedMatchesManifest()) return null
        // Expensive path, taken once per installed build and whenever the cheap path fails:
        // every bundled law must be stored with all its articles and its section. Anything
        // else - an old row, a partial seed, a missing law - triggers a repair seed,
        // whatever the stored version says.
        if (versionMatches && contentPresent && storedMatchesAssets()) {
            rememberSeedManifest()
            return null
        }
        return seed()
    }

    /**
     * True when the static tables on disk still look exactly as this build's seed left them.
     * Reading and parsing all 3.8 MB of bundled law JSON on every cold start only to learn that
     * nothing changed was costing the user their first screen; the fingerprint answers the same
     * question from one grouped query.
     */
    private fun storedMatchesManifest(): Boolean {
        val manifest = prefs.seedManifest
        if (manifest.isEmpty()) return false
        return manifest == storedFingerprint()
    }

    /** Records what the tables hold now, so later launches can check them without reading assets. */
    private fun rememberSeedManifest() {
        prefs.seedManifest = storedFingerprint()
    }

    /** "v<versionCode>|law_id=rows:section|..." for every law row on disk, ordered. */
    private fun storedFingerprint(): String {
        val state = com.maat.legal.data.Db.content(context).storedLawState()
        val sb = StringBuilder("v").append(BuildConfig.VERSION_CODE)
        for (lawId in state.keys.sorted()) {
            val (rows, section) = state.getValue(lawId)
            sb.append('|').append(lawId).append('=').append(rows).append(':').append(section)
        }
        return sb.toString()
    }

    private fun storedMatchesAssets(): Boolean {
        return try {
            val stored = com.maat.legal.data.Db.content(context).storedLawState()
            val files = listJson("laws")
            if (stored.size != files.size) return false
            for (fileName in files) {
                val law = JSONObject(readAsset("laws/$fileName"))
                val state = stored[law.getString("law_id")] ?: return false
                val expected = law.optJSONArray("articles")?.length() ?: 0
                if (state.first != expected) return false
                if (state.second != law.optString("section", "")) return false
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Self-check failed, re-seeding", e)
            false
        }
    }

    fun seed(): SeedResult {
        val started = System.currentTimeMillis()
        val db = MaatDatabase.getInstance(context).writableDatabase

        var laws = 0
        var articles = 0
        var templates = 0
        var cases = 0

        db.beginTransaction()
        try {
            db.delete("articles", null, null)
            db.delete("laws", null, null)
            db.delete("memo_templates", null, null)
            db.delete("legal_cases", null, null)

            for (fileName in listJson("laws")) {
                val law = JSONObject(readAsset("laws/$fileName"))
                val lawId = law.getString("law_id")

                db.insertWithOnConflict(
                    "laws", null,
                    ContentValues().apply {
                        put("law_id", lawId)
                        put("law_title", law.getString("law_title"))
                        put("hierarchy_level", law.optInt("hierarchy_level", 2))
                        put("hierarchy_label", law.optString("hierarchy_label", ""))
                        put("last_updated", law.optString("last_updated", ""))
                        put("instrument", law.optString("instrument", ""))
                        put("section", law.optString("section", ""))
                        put("section_order", law.optInt("section_order", 99))
                        put("total_articles", law.optInt("total_articles", 0))
                        put("source_note", law.optString("source_note", ""))
                        put("source_url", law.optString("source_url", ""))
                        put("source_official", if (law.has("source_official")) law.optInt("source_official", -1) else -1)
                        put("last_verified_at", law.optString("last_verified_at", ""))
                        put("status_line", law.optString("status_line", ""))
                        put("status_warn", law.optInt("status_warn", 0))
                        put("in_force", if (law.optBoolean("in_force", true)) 1 else 0)
                        put("verification", law.optString("verification", ""))
                        val nt = law.optJSONArray("notices")
                        put("notices", if (nt == null) "" else (0 until nt.length()).joinToString("\n") { nt.getString(it) })
                    },
                    android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
                )
                laws++

                val articleArray = law.optJSONArray("articles") ?: continue
                for (i in 0 until articleArray.length()) {
                    val a = articleArray.getJSONObject(i)
                    val number = a.getString("article_number")
                    val chapter = a.optString("chapter", "")
                    val text = a.getString("text")

                    db.insert("articles", null, ContentValues().apply {
                        put("law_id", lawId)
                        put("article_number", number)
                        put("article_number_search", ArabicTextNormalizer.articleNumberSearchKey(number))
                        put("chapter", chapter)
                        put("text", text)
                        put("normalized_text", ArabicTextNormalizer.normalize(text))
                        put("normalized_chapter", ArabicTextNormalizer.normalize(chapter))
                        put("sort_order", i)
                        put("footnotes", footnotesJson(a))
                        put("marker", a.optString("marker", ""))
                        put("note", a.optString("note", ""))
                        put("amendment_text", a.optString("amendment_text", ""))
                        val ah = a.optJSONArray("amendment_history")
                        put("amend_history", if (ah == null) "" else (0 until ah.length()).joinToString("\n") { ah.getString(it) })
                    })
                    articles++
                }
            }

            val memoRoot = JSONObject(readAsset("memos/memo_templates.json"))
            val templateArray = memoRoot.optJSONArray("templates")
            if (templateArray != null) {
                for (i in 0 until templateArray.length()) {
                    val t = templateArray.getJSONObject(i)
                    db.insertWithOnConflict(
                        "memo_templates", null,
                        ContentValues().apply {
                            put("template_id", t.getString("template_id"))
                            put("category", t.getString("category"))
                            put("title", t.getString("title"))
                            put("default_recipient_hint", t.optString("default_recipient_hint", ""))
                            put("header_formula", t.getString("header_formula"))
                            put("body_structure", t.getString("body_structure"))
                            put("closing_formula", t.getString("closing_formula"))
                        },
                        android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
                    )
                    templates++
                }
            }

            val caseRoot = JSONObject(readAsset("cases/landmark_cases.json"))
            val caseArray = caseRoot.optJSONArray("cases")
            if (caseArray != null) {
                for (i in 0 until caseArray.length()) {
                    val c = caseArray.getJSONObject(i)
                    val searchBlob = ArabicTextNormalizer.normalize(
                        listOf(
                            c.optString("title", ""),
                            c.optString("court", ""),
                            c.optString("category", ""),
                            c.optString("facts", ""),
                            c.optString("defenses", ""),
                            c.optString("legal_basis", ""),
                            c.optString("ruling", "")
                        ).joinToString(" ")
                    )
                    db.insertWithOnConflict(
                        "legal_cases", null,
                        ContentValues().apply {
                            put("case_id", c.getString("case_id"))
                            put("court", c.optString("court", ""))
                            put("year", c.optString("year", ""))
                            put("category", c.optString("category", ""))
                            put("title", c.getString("title"))
                            put("facts", c.optString("facts", ""))
                            put("defenses", c.optString("defenses", ""))
                            put("legal_basis", c.optString("legal_basis", ""))
                            put("ruling", c.optString("ruling", ""))
                            put("normalized_search", searchBlob)
                        },
                        android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
                    )
                    cases++
                }
            }

            db.setTransactionSuccessful()
        } catch (e: Exception) {
            Log.e(TAG, "Seeding failed, user data left untouched", e)
            throw e
        } finally {
            db.endTransaction()
        }

        // A seed replaced the article rows; published text corrections are kept
        // in their own table and are put back here.
        try {
            Db.updates(context).applyStoredUpdates()
        } catch (e: Exception) {
            Log.w(TAG, "Could not restore stored law-text corrections", e)
        }

        // فهرس الكلمات بيتبني مرة واحدة بعد الزرع، من نفس النص المطبَّع اللي البحث بيستخدمه.
        // الأخطاء هنا ماوقفش الزرع: البحث بيرجع للـLIKE لو الفهرس ما اتبناش.
        // The word index is built once after the seed, from the same normalised text search uses.
        // A failure here does not stop the seed: search falls back to LIKE when the index is missing.
        try {
            db.execSQL("DELETE FROM articles_fts")
            db.execSQL(
                "INSERT INTO articles_fts(docid, search_text) " +
                    "SELECT id, normalized_text || ' ' || normalized_chapter FROM articles"
            )
        } catch (e: Exception) {
            Log.w(TAG, "articles_fts was not rebuilt; search falls back to LIKE", e)
        }

        prefs.contentDataVersion = ContentStore.CONTENT_VERSION
        prefs.hasSeeded = true
        rememberSeedManifest()

        val result = SeedResult(laws, articles, templates, cases, System.currentTimeMillis() -started)
        Log.i(TAG, "Seeded ${result.laws} laws, ${result.articles} articles, " +
            "${result.templates} templates, ${result.cases} cases in ${result.elapsedMs}ms")
        return result
    }

    /** Footnotes as a JSON array of display strings; "" when the article has none. */
    private fun footnotesJson(article: JSONObject): String {
        val notes = article.optJSONArray("footnotes") ?: return ""
        if (notes.length() == 0) return ""
        val out = org.json.JSONArray()
        for (n in 0 until notes.length()) {
            val f = notes.optJSONObject(n) ?: continue
            val marker = f.opt("marker")?.toString().orEmpty()
            var line = "هامش" + (if (marker.isNotEmpty()) " ($marker)" else "") + ": " +f.optString("text", "")
            if (f.has("marker_located") && !f.optBoolean("marker_located", true)) {
                line += " (لم يُحدد موضع علامة هذا الهامش في نص المادة)"
            }
            out.put(line)
        }
        return out.toString()
    }

    private fun listJson(folder: String): List<String> {
        val names = try {
            context.assets.list(folder)
        } catch (e: Exception) {
            Log.e(TAG, "Cannot list assets/$folder", e)
            null
        } ?: return emptyList()
        return names.filter { it.endsWith(".json") }.sorted()
    }
    private fun readAsset(path: String): String =
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private companion object {
        const val TAG = "MaatAssetJsonLoader"

        /** Two launches must never seed at once: a rotation during the first seed used to start a second one. */
        val SEED_LOCK = Any()
    }
}
