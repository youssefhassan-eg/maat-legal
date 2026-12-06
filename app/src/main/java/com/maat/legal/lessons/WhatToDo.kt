package com.maat.legal.lessons

import android.content.Context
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
    fun load(context: Context): WtdSection? = try {
        parse(context.assets.open("wtd/wtd.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
    } catch (e: Exception) { null }

    fun parse(json: String): WtdSection {
        val r = JSONObject(json)
        fun strings(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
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
