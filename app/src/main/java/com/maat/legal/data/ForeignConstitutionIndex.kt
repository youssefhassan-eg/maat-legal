package com.maat.legal.data

import android.content.Context
import org.json.JSONObject

/**
 * وثيقة دستورية واحدة في فهرس القانون الأجنبي: ملفها وحجمه وبصمته، ومصدرها الرسمي، وتاريخ آخر
 * تعديل كما هو مكتوب في المصدر نفسه. الحقل [amended] فاضي معناه إن المنشور الرسمي مايذكرش تاريخ
 * تعديل، والشاشة بتقول كده بالنص — مفيش تاريخ بيتخمّن هنا.
 *
 * One document in the foreign-law index: its file, size and checksum, its official source, and the
 * last-amendment date exactly as the source states it. An empty [amended] means the official
 * publication names no amendment date, and the screen says exactly that — nothing is guessed here.
 */
data class ConstitutionDoc(
    val code: String,
    val name: String,
    val file: String,
    val bytes: Long,
    val sha256: String,
    val amended: String,
    val source: String,
    val federal: Boolean = false
)

/**
 * فهرس دستور الولايات المتحدة: الدستور الفيدرالي ودساتير الخمسين ولاية، منقول زي ما هو من فهرس
 * المصادر الرسمية، وبيتقرا من `assets/foreign/us_constitutions.json`.
 *
 * The United States index: the federal Constitution and the fifty state constitutions, carried as
 * they are from the official sources index and read from `assets/foreign/us_constitutions.json`.
 */
data class ForeignConstitutionIndex(
    val base: String,
    val federal: ConstitutionDoc,
    val states: List<ConstitutionDoc>
) {
    /** كل الوثائق: الفيدرالي الأول وبعده الولايات بترتيب الفهرس. / Every document: federal first, then the states in index order. */
    val all: List<ConstitutionDoc> get() = listOf(federal) + states

    /**
     * عنوان تنزيل دستور ولاية: عنوان ثابت في المستودع نفسه، فالنزيل ما بيتغيّرش بتغيّر موقع جهة
     * خارجية. الفيدرالي مضمّن في التطبيق، فالرابط ليه مش مستعمل.
     *
     * A state constitution's download address: a fixed address in the repository itself, so the
     * download does not depend on a third party's page moving. The federal text ships in the app, so
     * its address is never used.
     */
    fun downloadUrl(doc: ConstitutionDoc): String = base + doc.file

    companion object {
        /** الفهرس في أصول التطبيق. / The index inside the app's assets. */
        const val ASSET = "foreign/us_constitutions.json"

        /** نص الدستور الفيدرالي المضمّن. / The bundled federal text. */
        const val FEDERAL_ASSET = "foreign/us_federal_constitution.txt"

        /** بيفك الفهرس من نص JSON، وبيرجّع null لو الملف مش على الشكل المتوقع. */
        /** Parses the index from JSON text, and returns null when the file is not the expected shape. */
        fun parse(json: String): ForeignConstitutionIndex? {
            val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
            val federal = doc(root.optJSONObject("federal"), federal = true) ?: return null
            val array = root.optJSONArray("states") ?: return null
            val states = (0 until array.length()).mapNotNull { i -> doc(array.optJSONObject(i), federal = false) }
            val base = root.optString("base").trim()
            if (base.isBlank() || !base.startsWith("https://")) return null
            return ForeignConstitutionIndex(base, federal, states)
        }

        /** الفهرس من أصول التطبيق. / The index from the app's assets. */
        fun load(context: Context): ForeignConstitutionIndex? = runCatching {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            parse(text)
        }.getOrNull()

        private fun doc(o: JSONObject?, federal: Boolean): ConstitutionDoc? {
            if (o == null) return null
            val file = o.optString("file").trim()
            val code = if (federal) FEDERAL_CODE else o.optString("code").trim()
            if (file.isEmpty() || code.isEmpty()) return null
            return ConstitutionDoc(
                code = code,
                name = o.optString("name").trim().ifEmpty { code },
                file = file,
                bytes = o.optLong("bytes"),
                sha256 = o.optString("sha256").trim(),
                amended = text(o, "amended"),
                source = o.optString("source").trim(),
                federal = federal
            )
        }

        /** نص الحقل من غير كلمة null اللي org.json بيرجّعها للقيمة الفاضية. */
        /** A field's text without the word null that org.json returns for an empty value. */
        private fun text(o: JSONObject, key: String): String {
            val raw = o.optString(key).trim()
            return if (raw == "null") "" else raw
        }
    }
}

/** رمز الدستور الفيدرالي في الفهرس. / The federal Constitution's code in the index. */
const val FEDERAL_CODE = "US"
