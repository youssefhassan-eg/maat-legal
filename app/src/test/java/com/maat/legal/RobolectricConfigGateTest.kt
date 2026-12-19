package com.maat.legal

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة: أي كلاس تست بيستخدم `RobolectricTestRunner` لازم يثبّت إصدار الـSDK بـ`@Config(sdk = [34])`.
 *
 * السبب إن `targetSdk` في البيان ٣٦ وأقصى إصدار بيدعمه الروبوليكتريك اللي عندنا ٣٥، فبدون السطر ده
 * Robolectric بيرفض يشتغل خالص (`Package targetSdkVersion=36 > maxSdkVersion=35`). الغلط ده حصل فعلًا
 * في تستين جداد، والاتنين كانوا هيفشلوا على الـCI بدل ما يفشلوا على جهاز المطوّر.
 *
 * A gate: any test class that uses `RobolectricTestRunner` must pin the SDK with `@Config(sdk = [34])`.
 *
 * The manifest's `targetSdk` is 36 and the Robolectric we ship supports up to 35, so without that line
 * Robolectric refuses to configure at all (`Package targetSdkVersion=36 > maxSdkVersion=35`). That
 * happened for real in two new tests, and both would have failed on CI instead of on a developer's
 * machine.
 */
class RobolectricConfigGateTest {

    /**
     * الملفات اللي بتستخدم روبوليكتريك ومابتثبّتش الإصدار. الشرط على السطر نفسه (`^@Config(`) مش على
     * ذكر الكلمة: تعليق بيقول `@Config` مش بينفّذ حاجة، والحارس مايتخدعش بيه.
     * Files that use Robolectric without pinning it. The check is on the annotation line itself
     * (`^@Config(`), not on a mention: a comment that says `@Config` does nothing, and the gate must
     * not be fooled by it.
     */
    private val pin = Regex("(?m)^\\s*@Config\\(")

    // الاسم متجمّع من جزئين عن قصد: الملف ده نفسه بيذكر المشغّل في نصه، ولو كتبناه كامل كان الحارس
    // هيمسك نفسه. الفحص على سطر الاستيراد، مش على ذكر الاسم.
    // The name is assembled from two parts on purpose: this file mentions the runner in its own text,
    // and writing it whole would make the gate catch itself. The check is on the import line, not on
    // the name.
    private val runner = "Robolectric" + "TestRunner"
    private val importLine = "import org.robolectric.$runner"

    private fun offenders(files: List<Pair<String, String>>): List<String> =
        files.filter { (_, text) ->
            text.contains(importLine) && !pin.containsMatchIn(text)
        }.map { it.first }.sorted()

    /** كل ملفات التست في الشجرة، باسمها ونصها. / Every test file in the tree, by name and text. */
    private fun testTree(): List<Pair<String, String>> {
        val base = listOf(File("app/src/test/java"), File("src/test/java")).firstOrNull { it.exists() }
            ?: throw AssertionError("مالقيتش شجرة التست / no test tree found")
        return base.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(base).path to it.readText(Charsets.UTF_8) }
            .toList()
    }

    /** مفيش كلاس روبوليكتريك في الشجرة من غير إصدار مثبّت. / No Robolectric class in the tree is unpinned. */
    @Test fun everyRobolectricClassPinsTheSdk() {
        val problems = offenders(testTree())
        assertTrue(
            "كلاس روبوليكتريك من غير @Config(sdk = [34]): " + problems.joinToString(" | ") +
                " — ضيف السطر، وإلا Robolectric هيرفض يشتغل على targetSdk 36." +
                " / Robolectric classes with no @Config(sdk = [34]): " + problems.joinToString(" | ") +
                " - add the line, or Robolectric refuses to run against targetSdk 36.",
            problems.isEmpty()
        )
    }

    /**
     * الفحص الذاتي: نفس الحارس لازم يمسك كلاس ناقص، وإلا كان بيعدّي وهو مش بيفحص حاجة.
     * The gate's own check: the same scan must catch a missing line, or it would pass while checking
     * nothing.
     */
    @Test fun theGateItselfCatchesAMissingConfig() {
        val missing = "import org.robolectric.$runner\n@RunWith($runner::class)\nclass A\n"
        val pinned = "import org.robolectric.$runner\n@RunWith($runner::class)\n@Config(sdk = [34])\nclass B\n"
        val plain = "class C\n"
        assertEquals(
            listOf("A.kt"),
            offenders(listOf("A.kt" to missing, "B.kt" to pinned, "C.kt" to plain))
        )
    }
}
