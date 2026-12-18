package com.maat.legal.data

import android.content.Context
import com.maat.legal.lawyer.deadlines.DistanceRules
import com.maat.legal.lawyer.deadlines.Procedure
import com.maat.legal.lawyer.deadlines.ProcedureKind
import org.json.JSONObject

/**
 * جدول بنود المواعيد من الأصل اللي في الـassets. الجدول بيانات مش كود: نص كل قاعدة، ومادتها،
 * وسنتها، ومصدرها كلهم في الملف، والكود بيقراهم زي ما هما.
 *
 * The deadlines table from its source in the assets. The table is data, not code: each rule's text,
 * its article, its year and its source all live in the file, and the code reads them as they are.
 */
object DeadlineTable {

    private const val ASSET = "deadlines/procedures.json"

    /**
     * الجدول كامل: البنود، وأرقام ميعاد المسافة. [periods] البنود اللي ليها مدة، و[reference] البنود
     * اللي بتتقرا ومابيتحسبش منها تاريخ.
     *
     * The whole table: the rows and the distance numbers. [periods] are the rows with a period, and
     * [reference] the rows that are read and give no date.
     */
    data class Table(
        val version: String,
        val procedures: List<Procedure>,
        val distance: DistanceRules?
    ) {
        /** البنود اللي بتظهر في القايمة: اللي ليها مدة، والبنود المعلوماتية. */
        /** The rows shown in the list: the ones with a period, and the informational ones. */
        val listed: List<Procedure>
            get() = procedures.filter { it.kind == ProcedureKind.PERIOD || it.kind == ProcedureKind.INFO }

        /** البنود المرجعية تحت القايمة: ميعاد المسافة والقواعد. / The reference rows under the list. */
        val reference: List<Procedure>
            get() = procedures.filter { it.kind == ProcedureKind.DISTANCE || it.kind == ProcedureKind.RULE }
    }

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
                kind = kindOf(o.optString("kind")),
                days = if (o.isNull("days")) null else o.getInt("days"),
                start = o.optString("start"),
                rule = o.optString("rule"),
                article = o.optString("article"),
                year = o.optString("year"),
                source = o.optString("source"),
                sourceShort = o.optString("source_short"),
                sourceUrl = o.optString("source_url"),
                review = o.optString("status") == "review"
            )
        }
        val distanceObject = root.optJSONObject("distance")
        val distance = if (distanceObject == null) null else DistanceRules(
            article = distanceObject.optString("article"),
            kmPerDay = distanceObject.getInt("km_per_day"),
            fractionOverKm = distanceObject.getInt("fraction_over_km"),
            maxDays = distanceObject.getInt("max_days"),
            borderDays = distanceObject.getInt("border_days"),
            abroadDays = distanceObject.getInt("abroad_days")
        )
        return Table(version = root.optString("version"), procedures = procedures, distance = distance)
    }

    /** نوع البند من نصه في الملف، وأي نص غريب بيتعامل كقاعدة عشان مايتحسبش منه تاريخ. */
    /** The row's kind from the file, and any unknown word is treated as a rule so no date is made up. */
    private fun kindOf(text: String): ProcedureKind = when (text) {
        "period" -> ProcedureKind.PERIOD
        "distance" -> ProcedureKind.DISTANCE
        "info" -> ProcedureKind.INFO
        else -> ProcedureKind.RULE
    }
}
