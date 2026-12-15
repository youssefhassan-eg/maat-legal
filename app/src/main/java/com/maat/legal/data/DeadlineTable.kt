package com.maat.legal.data

import android.content.Context
import com.maat.legal.lawyer.deadlines.Procedure
import org.json.JSONObject

/**
 * جدول مواعيد الطعن من الأصل اللي في الـassets. الجدول بيانات مش كود: نصوص المواد ومصادرها
 * وتواريخها كلها في الملف، والكود بيقراها زي ما هي.
 *
 * The appeal-deadlines table from its source in the assets. The table is data, not code: the article
 * texts, their sources and their dates all live in the file, and the code reads them as they are.
 */
object DeadlineTable {

    private const val ASSET = "deadlines/procedures.json"

    /**
     * الجدول كامل: الإجراءات، وقواعد الحساب بنصوصها، وقائمة اللي لسه غير متحقق واللي بره النطاق.
     *
     * The whole table: the procedures, the computation rules with their texts, and the list of what
     * is not verified yet and what is out of scope.
     */
    data class Table(
        val version: String,
        val procedures: List<Procedure>,
        val rules: Map<String, String>,
        val unverified: List<String>
    )

    fun load(context: Context): Table =
        context.assets.open(ASSET).bufferedReader().use { parse(it.readText()) }

    fun parse(json: String): Table {
        val root = JSONObject(json)
        val list = root.getJSONArray("procedures")
        val procedures = ArrayList<Procedure>(list.length())
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            procedures += Procedure(
                id = o.getString("id"),
                title = o.getString("title"),
                days = o.getInt("days"),
                startsAtService = o.getString("start") == "service",
                articleRef = o.getString("article_ref"),
                article = o.getString("article"),
                effective = o.getString("effective"),
                source = o.getString("source"),
                review = o.getBoolean("review"),
                reviewNote = o.optString("review_note"),
                disagreement = o.optString("disagreement")
            )
        }
        val rulesObject = root.optJSONObject("rules")
        val rules = LinkedHashMap<String, String>()
        if (rulesObject != null) {
            for (key in rulesObject.keys()) rules[key] = rulesObject.optString(key)
        }
        val unverifiedArray = root.optJSONArray("unverified")
        val unverified = ArrayList<String>()
        if (unverifiedArray != null) {
            for (i in 0 until unverifiedArray.length()) unverified += unverifiedArray.getString(i)
        }
        return Table(
            version = root.optString("version"),
            procedures = procedures,
            rules = rules,
            unverified = unverified
        )
    }
}
