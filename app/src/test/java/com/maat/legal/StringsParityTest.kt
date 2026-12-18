package com.maat.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * كل نص في الواجهة لازم يكون له مقابل إنجليزي بنفس رموز التنسيق. أي نص ناقص هيبان عربي جوه
 * واجهة إنجليزية، فده اختبار بيمنع ده.
 */
class StringsParityTest {

    /**
     * مفاتيح الدليل معفاة من شرط التوأم الإنجليزي: الدليل عربي فقط الآن بقرار منتج، وكل نصوصه
     * موسومة `translatable="false"`، فغياب التوأم مقصود ومكتوب. والاستثناء مقصور على هذه البادئة
     * وحدها: أي نص تاني في التطبيق يفضل تحت البوابة، ومفيش توائم إنجليزية مزيّفة.
     *
     * Guide keys are exempt from the English-twin rule: the guide is Arabic only for now by product
     * decision, and every one of its texts is marked translatable="false", so a missing twin is
     * deliberate and written down. The exemption is exactly this prefix: every other text in the app
     * stays gated, and no fake English twin is invented.
     */
    private val guidePrefix = "guide_"

    private fun file(path: String): File {
        // الاختبار بيشتغل من مجلد الموديول، فالمسار نسبي ليه.
        // The test runs from the module folder, so the path is relative to it.
        return listOf(File(path), File("app/$path")).firstOrNull { it.exists() }
            ?: error("missing $path")
    }

    private fun read(path: String): Map<String, String> {
        val text = file(path).readText()
        val one = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        return one.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
    }

    /** المفاتيح الموسومة بأنها غير قابلة للترجمة في ملف. / The keys a file marks as untranslatable. */
    private fun markedUntranslatable(path: String): Set<String> =
        Regex("<string name=\"([^\"]+)\"[^>]*translatable=\"false\"")
            .findAll(file(path).readText()).map { it.groupValues[1] }.toSet()

    /**
     * رموز التنسيق اللي ليها رقم زي %1$s و %2$d، بترتيب ظهورها. علامة النسبة نفسها مش بتتحسب، لأن
     * العربي بيكتبها ٪ والإنجليزي %٪.
     * The numbered format specifiers such as %1$s and %2$d, in order. The percent sign itself does
     * not count, because Arabic writes it as ٪ and English as two percent signs.
     */
    private fun specifiers(s: String): List<String> =
        Regex("%\\d+\\$[sd]").findAll(s).map { it.value }.toList()

    @Test
    fun everyArabicStringHasAnEnglishTwin() {
        val ar = read("src/main/res/values/strings.xml")
        val en = read("src/main/res/values-en/strings.xml")
        assertTrue("the Arabic file should not be empty", ar.isNotEmpty())
        val missing = ar.keys.filter { it !in en && !it.startsWith(guidePrefix) }
        assertEquals("texts with no English twin: " + missing.joinToString(", "), emptyList<String>(), missing)
        // والاستثناء ما يتوسعش: كل مفتاح دليل لازم يكون موسومًا غير قابل للترجمة، فغياب توأمه قرار
        // مكتوب مش سهو. ولو نص دليل اتساب قابلًا للترجمة بلا توأم، الفحص بيفشل.
        // The exemption cannot widen quietly: every guide key must be marked untranslatable, so a
        // missing twin is a written decision and not an oversight. A guide text left translatable with
        // no twin fails here.
        val marked = markedUntranslatable("src/main/res/values/strings.xml")
        val unmarked = ar.keys.filter { it.startsWith(guidePrefix) && it !in marked }
        assertEquals(
            "guide texts must be marked translatable=\"false\": " + unmarked.joinToString(", "),
            emptyList<String>(),
            unmarked.toList()
        )
        val empty = en.filterValues { it.isBlank() }.keys
        assertEquals("English texts left blank: " + empty.joinToString(", "), emptyList<String>(), empty.toList())
    }

    /**
     * كل \ داخل نص لازم يكون هروبًا معروفًا، و\u لازم يتبعه أربع خانات hex بالظبط، وكل علامة
     * ملكية لازم تكون مسبوقة بـ\. ده اللي بيوقف بناء الـAPK على «Invalid unicode escape sequence»،
     * وبيوقف كمان على علامة ملكية سايبة، فالبوابة هنا بدل ما البناء هو اللي يكتشفها.
     *
     * Every backslash inside a text has to be a known escape, \u has to be followed by exactly four
     * hex digits, and every apostrophe has to be preceded by a backslash. That is what stops the APK
     * build with "Invalid unicode escape sequence", and it stops on a bare apostrophe too, so the gate
     * sits here instead of the build finding it.
     */
    @Test
    fun everyEscapeAndEveryApostropheIsWrittenCorrectly() {
        val known = setOf('n', 't', '\\', '"', '\'', '@', '?', ' ')
        val problems = ArrayList<String>()
        listOf("src/main/res/values/strings.xml", "src/main/res/values-en/strings.xml").forEach { path ->
            val text = file(path).readText()
            val strings = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            for (match in strings.findAll(text)) {
                val name = match.groupValues[1]
                val body = match.groupValues[2]
                body.forEachIndexed { i, c ->
                    if (c != '\\') return@forEachIndexed
                    val next = body.getOrNull(i + 1)
                    if (next == null) problems += "$path $name: خط في الآخر / a trailing backslash"
                    else if (next == 'u' && !Regex("[0-9a-fA-F]{4}").matches(body.substring(i + 2, minOf(i + 6, body.length)))) {
                        problems += "$path $name: \\u بلا أربع خانات / \\u without four hex digits"
                    } else if (next != 'u' && next !in known) {
                        problems += "$path $name: هروب مش معروف / an unknown escape: \\$next"
                    }
                }
                body.forEachIndexed { i, c ->
                    if (c == '\'' && (i == 0 || body[i - 1] != '\\')) problems += "$path $name: علامة ملكية سايبة / a bare apostrophe"
                }
            }
        }
        assertEquals(problems.joinToString("\n"), emptyList<String>(), problems)
    }

    @Test
    fun theFormatSpecifiersMatchInBothLanguages() {
        val ar = read("src/main/res/values/strings.xml")
        val en = read("src/main/res/values-en/strings.xml")
        val wrong = ar.keys.filter { en.containsKey(it) && specifiers(ar.getValue(it)) !=specifiers(en.getValue(it)) }
        assertEquals(
            "texts whose format specifiers differ: " + wrong.joinToString(", "),
            emptyList<String>(),
            wrong
        )
    }
}
