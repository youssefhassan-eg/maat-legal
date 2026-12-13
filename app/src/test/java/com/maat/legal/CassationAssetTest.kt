package com.maat.legal

import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.util.zip.GZIPInputStream

/**
 * الأصل المضغوط اللي جوه التطبيق: الحجم، والعدد، والحقول اللي الشاشة بتعتمد عليها. الاختبار ده
 * بيقرا الملفات من الشجرة مباشرة، مش من الـAPK، فمحتاجش روبوليكتريك ولا جهاز.
 *
 * The compressed asset inside the app: its size, its count, and the fields the screen relies on.
 * This test reads the files from the source tree, not from an APK, so it needs no Robolectric and
 * no device.
 */
// روبوليكتريك عشان android.util.JsonReader الحقيقي: من غيره كلاسات أندرويد في تستات الوحدة مقطوعة.
// Robolectric for the real android.util.JsonReader: without it Android classes are stubbed out.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CassationAssetTest {

    private fun asset(path: String): File =
        listOf(File(path), File("app/$path")).firstOrNull { it.exists() } ?: error("missing $path")

    private val gz: File get() = asset("src/main/assets/cases/cassation_rulings.json.gz.bin")

    /** سقف الحجم: الأصل لازم يفضل مضغوط ومش بيتعدى ٣ ميجا. / The cap: the asset stays compressed and under 3 MB. */
    @Test fun theAssetStaysCompressedAndSmall() {
        assertTrue("the gzipped asset must exist", gz.exists())
        assertTrue("the asset is " + gz.length() + " bytes", gz.length() <= 3_000_000)
        // الملف الخام ممنوع يتشحن: ١٧ ميجا في الـAPK مقابل ٢.٦ مضغوط.
        // The raw file must not ship: 17 MB in the APK against 2.6 compressed.
        assertTrue(
            "the uncompressed JSON must not sit in assets",
            !asset("src/main/assets/cases").resolve("cassation_rulings.json").exists()
        )
        // الاسم مش بينتهي بـ.gz: أداة الدمج بتفك الضغط عن أي أصل كده وقت البناء.
        // The name does not end in .gz: the merge step unpacks any such asset at build time.
        assertTrue("the asset name must not end in .gz", !gz.name.endsWith(".gz"))
    }

    /**
     * البيانات اللي الملف بيعلنها عن نفسه، مقروءة بالبث: العدد، والمجموعات المشتركة، والحكم اللي
     * من غير تصنيف، ورابط كل حكم.
     * The numbers the file declares, read by streaming: the count, the joint groups, the one ruling
     * with no classification, and every ruling's link.
     */
    @Test fun theFileHoldsEveryRulingExactlyAsTheSourceHasIt() {
        var count = 0
        var jointRecords = 0
        val jointGroups = HashSet<String>()
        val unclassified = ArrayList<String>()
        var characters = 0
        var links = 0
        GZIPInputStream(FileInputStream(gz)).bufferedReader(Charsets.UTF_8).use { reader ->
            val json = android.util.JsonReader(reader)
            json.beginObject()
            while (json.hasNext()) {
                when (json.nextName()) {
                    "rulings" -> {
                        json.beginArray()
                        while (json.hasNext()) {
                            count++
                            var sourceId = ""
                            var classification = 0
                            var group: String? = null
                            var url = ""
                            json.beginObject()
                            while (json.hasNext()) {
                                when (json.nextName()) {
                                    "source_id" -> sourceId = json.nextString()
                                    "classification" -> {
                                        json.beginArray()
                                        while (json.hasNext()) { json.nextString(); classification++ }
                                        json.endArray()
                                    }
                                    "text" -> characters += json.nextString().length
                                    "source_url" -> url = json.nextString()
                                    "joint_judgment_group" ->
                                        group = if (json.peek() == android.util.JsonToken.NULL) { json.nextNull(); null } else json.nextString()
                                    else -> json.skipValue()
                                }
                            }
                            json.endObject()
                            if (classification == 0) unclassified.add(sourceId)
                            if (group != null) { jointRecords++; jointGroups.add(group) }
                            if (url == "https://www.mksegypt.org/ar/court-of-cassation-rulings/$sourceId") links++
                        }
                        json.endArray()
                    }
                    else -> json.skipValue()
                }
            }
            json.endObject()
        }
        assertEquals("every ruling in the file", 1135, count)
        assertEquals("the joint rulings the source published under more than one appeal", 25, jointRecords)
        assertEquals("the joint groups", 12, jointGroups.size)
        assertEquals("the one ruling with no classification at the source", listOf("22467"), unclassified)
        assertEquals("every ruling links to its own page at the source", 1135, links)
        assertEquals("the characters of ruling text", 9_176_654, characters)
    }

    /**
     * الإسناد: النص الحرفي اللي المصدر طلبه، والرابط، في ملف النصوص العربي.
     * The attribution: the exact text the source asked for, and the link, in the Arabic strings file.
     */
    @Test fun theAttributionIsTheExactTextTheSourceAskedFor() {
        val ar = listOf(File("src/main/res/values/strings.xml"), File("app/src/main/res/values/strings.xml"))
            .first { it.exists() }.readText()
        assertTrue(
            "the attribution line is the exact required text",
            ar.contains("<string name=\"rulings_source_line\">مصدر الأحكام: موقع مركز الذاكرة والمعرفة للدراسات</string>")
        )
        assertTrue(
            "the site link is the exact required one",
            ar.contains("<string name=\"rulings_site_url\">https://www.mksegypt.org</string>")
        )
    }
}
