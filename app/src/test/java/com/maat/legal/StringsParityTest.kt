package com.maat.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * كل نص في الواجهة لازم يكون له مقابل إنجليزي بنفس رموز التنسيق. أي نص ناقص هيبان عربي جوه
 * واجهة إنجليزية، فده اختبار بيمنع ده.
 *
 * Every interface text must have an English twin with the same format specifiers. A missing text
 * would show in Arabic inside an English interface, and this test stops that.
 */
class StringsParityTest {

    private fun read(path: String): Map<String, String> {
        // الاختبار بيشتغل من مجلد الموديول، فالمسار نسبي ليه.
        // The test runs from the module folder, so the path is relative to it.
        val f = listOf(File(path), File("app/$path")).firstOrNull { it.exists() }
            ?: error("missing $path")
        val text = f.readText()
        val one = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        return one.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
    }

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
        val missing = ar.keys.filter { it !in en }
        assertEquals("texts with no English twin: " + missing.joinToString(", "), emptyList<String>(), missing)
        val empty = en.filterValues { it.isBlank() }.keys
        assertEquals("English texts left blank: " + empty.joinToString(", "), emptyList<String>(), empty.toList())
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
