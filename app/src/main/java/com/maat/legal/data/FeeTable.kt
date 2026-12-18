package com.maat.legal.data

import android.content.Context
import com.maat.legal.lawyer.fees.FeeBracket
import com.maat.legal.lawyer.fees.FeeCap
import com.maat.legal.lawyer.fees.FeeFloor
import com.maat.legal.lawyer.fees.FeeItem
import com.maat.legal.lawyer.fees.FeeKind
import com.maat.legal.lawyer.fees.FeeVariant
import com.maat.legal.lawyer.fees.ProportionalRules
import org.json.JSONObject

/**
 * جدول الرسوم من الأصل اللي في الـassets. الجدول بيانات مش كود: نص كل بند، وحدوده، ومادته وسنته
 * ومصدره كلهم في الملف، والحاسبة بتقراهم زي ما هما.
 *
 * The fees table from its source in the assets. The table is data, not code: each row's text, limits,
 * article, year and source all live in the file, and the calculator reads them as they are.
 */
object FeeTable {

    private const val ASSET = "fees/fees.json"

    /**
     * الجدول كامل: أرقام الرسم النسبي، والبنود. [listed] البنود اللي تظهر للمحامي، و[reference] بنود
     * القواعد اللي بتتقرا ومابتدّيش مبلغًا. البند المستبعد مابيدخلش ولا واحدة منهم.
     *
     * The whole table: the proportional numbers and the rows. [listed] are the rows shown to the
     * lawyer, and [reference] the rule rows that give no amount. The excluded row enters neither.
     */
    data class Table(
        val version: String,
        val rules: ProportionalRules?,
        val items: List<FeeItem>
    ) {
        val listed: List<FeeItem> get() = items.filter { it.kind != FeeKind.EXCLUDED && it.kind != FeeKind.RULE }
        val reference: List<FeeItem> get() = items.filter { it.kind == FeeKind.RULE }
    }

    fun load(context: Context): Table =
        context.assets.open(ASSET).bufferedReader().use { parse(it.readText()) }

    fun parse(json: String): Table {
        val root = JSONObject(json)
        val array = root.getJSONArray("items")
        val items = ArrayList<FeeItem>(array.length())
        for (i in 0 until array.length()) items += item(array.getJSONObject(i))
        return Table(version = root.optString("version"), rules = rules(root.optJSONObject("proportional")), items = items)
    }

    /** أرقام الرسم النسبي، وكل واحد بمادته. / The proportional numbers, each with its article. */
    private fun rules(o: JSONObject?): ProportionalRules? {
        if (o == null) return null
        val brackets = ArrayList<FeeBracket>()
        val bracketArray = o.getJSONArray("brackets")
        for (i in 0 until bracketArray.length()) {
            val b = bracketArray.getJSONObject(i)
            brackets += FeeBracket(upTo = if (b.isNull("up_to")) null else b.getDouble("up_to"), percent = b.getInt("percent"))
        }
        val caps = ArrayList<FeeCap>()
        val capArray = o.getJSONArray("caps")
        for (i in 0 until capArray.length()) {
            val c = capArray.getJSONObject(i)
            caps += FeeCap(upTo = if (c.isNull("up_to")) null else c.getDouble("up_to"), cap = c.getDouble("cap"))
        }
        val floorObject = o.getJSONObject("floor")
        return ProportionalRules(
            brackets = brackets,
            caps = caps,
            floor = FeeFloor(
                amount = floorObject.getDouble("amount"),
                smallAmount = floorObject.getDouble("small_amount"),
                smallUpTo = floorObject.getDouble("small_up_to")
            ),
            bracketArticle = o.optString("bracket_article"),
            capArticle = o.optString("cap_article"),
            floorArticle = o.optString("floor_article")
        )
    }

    /** بند واحد. أي كلمة نوع مش معروفة بتتعامل كقاعدة، فمايطلعش منها مبلغ من غير سند. */
    /** One row. Any unknown kind word is treated as a rule, so no amount comes out without a source. */
    private fun item(o: JSONObject): FeeItem {
        val variants = ArrayList<FeeVariant>()
        val array = o.optJSONArray("variants")
        if (array != null) {
            for (i in 0 until array.length()) {
                val v = array.getJSONObject(i)
                variants += FeeVariant(label = v.getString("label"), amount = v.getDouble("amount"))
            }
        }
        return FeeItem(
            id = o.getString("id"),
            title = o.getString("title"),
            kind = kindOf(o.optString("kind")),
            amountText = o.optString("amount_text"),
            minText = o.optString("min_text"),
            maxText = o.optString("max_text"),
            min = if (o.isNull("min")) null else o.getDouble("min"),
            max = if (o.isNull("max")) null else o.getDouble("max"),
            amount = if (o.isNull("amount")) null else o.getDouble("amount"),
            perExtra = if (o.isNull("per_extra")) null else o.getDouble("per_extra"),
            variants = variants,
            article = o.optString("article"),
            year = o.optString("year"),
            source = o.optString("source"),
            sourceShort = o.optString("source_short"),
            sourceUrl = o.optString("source_url"),
            review = o.optString("status") == "review"
        )
    }

    private fun kindOf(text: String): FeeKind = when (text) {
        "percent" -> FeeKind.PERCENT
        "fixed" -> FeeKind.FIXED
        "variants" -> FeeKind.VARIANTS
        "manual" -> FeeKind.MANUAL
        "excluded" -> FeeKind.EXCLUDED
        else -> FeeKind.RULE
    }
}
