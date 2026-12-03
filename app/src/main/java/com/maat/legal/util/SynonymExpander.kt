package com.maat.legal.util

import android.content.Context
import org.json.JSONObject

/**
 * Offline synonym layer: maps everyday wording in a query to the formal terms that appear in
 * article text. Search aid only. It never changes what the app displays.
 * Phrases are matched on normalized word sequences, with Arabic prefixes tolerated on the first word.
 */
class SynonymExpander(json: String) {

    private class Group(val say: List<List<String>>, val find: List<String>)

    private val groups: List<Group>

    init {
        val list = ArrayList<Group>()
        try {
            val arr = JSONObject(json).getJSONArray("groups")
            for (i in 0 until arr.length()) {
                val g = arr.getJSONObject(i)
                val say = g.getJSONArray("say")
                val find = g.getJSONArray("find")
                list.add(Group(
                    (0 until say.length()).map { words(say.getString(it)) }.filter { it.isNotEmpty() },
                    (0 until find.length()).map { ArabicTextNormalizer.normalize(find.getString(it)) }.filter { it.isNotEmpty() }
                ))
            }
        } catch (e: Exception) { /* a broken asset means no expansion, never a crash */ }
        groups = list
    }

    /** Normalized formal terms for the colloquial wording found in [query]; empty when none. */
    fun expand(query: String?): List<String> {
        val q = words(query)
        if (q.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        for (g in groups) {
            if (g.say.any { phrase -> contains(q, phrase) }) out.addAll(g.find)
        }
        return out.toList()
    }

    private fun contains(q: List<String>, p: List<String>): Boolean {
        outer@ for (i in 0..q.size - p.size) {
            for (j in p.indices) {
                val a = q[i + j]
                val b = p[j]
                val ok = if (j == 0) stripPrefix(a) == stripPrefix(b) else a == b
                if (!ok) continue@outer
            }
            return true
        }
        return false
    }

    private fun stripPrefix(w: String): String {
        for (p in PREFIXES) if (w.startsWith(p) && w.length - p.length >= 3) return w.substring(p.length)
        return w
    }

    private fun words(s: String?): List<String> = SmartSearch.tokens(s)

    companion object {
        private val PREFIXES = listOf("وال", "بال", "لل", "ال", "و", "ب", "ل")
        private var cached: SynonymExpander? = null

        fun get(context: Context): SynonymExpander = synchronized(this) {
            cached ?: try {
                SynonymExpander(context.applicationContext.assets.open("search/synonyms.json").bufferedReader().use { it.readText() })
            } catch (e: Exception) { SynonymExpander("{}") }.also { cached = it }
        }
    }
}
