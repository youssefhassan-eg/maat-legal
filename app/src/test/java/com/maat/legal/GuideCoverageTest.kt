package com.maat.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * البوابة بتختبر نفسها: كل طريقة تحايل اتجرّبت على تغطية الدليل ليها حالة هنا لازم تتلقط، والحالات
 * السليمة لازم تعدّي. من غير الحالات دي أي ثغرة جديدة بترجع تاني ومحدش بياخد باله.
 *
 * The gate tests itself: every way of slipping past the guide's coverage that has been tried has a
 * case here that has to be caught, and the honest cases have to pass. Without these cases a new hole
 * comes back and nobody notices.
 */
class GuideCoverageTest {

    private val tourKeys = """
        <string name="guide_common_skip">تخطي الدليل</string>
        <string name="guide_common_finish">إنهاء</string>
        <string name="guide_step_counter">الخطوة %1${'$'}s من %2${'$'}s</string>
        <string name="guide_step_announce">الخطوة %1${'$'}s من %2${'$'}s: %3${'$'}s</string>
    """.trimIndent()

    /**
     * أزرار الجولة في الشجرة الصغيرة. الكود بيستخدمها في شاشات الجولة، فالشجرة بتستخدمها زي ما
     * بيستخدمها، وإلا بقيت نصوصًا بلا استخدام والبوابة كانت هتشتكي منها بحق.
     *
     * The tour's controls in the small tree. The code uses them on the tour screens, so the tree uses
     * them the same way; otherwise they would be texts no one uses and the gate would rightly say so.
     */
    private val tourChrome = listOf(
        "guide_common_skip",
        "guide_common_finish",
        "guide_step_counter",
        "guide_step_announce"
    )

    /** استخدام أزرار الجولة في كود الشجرة، كما هي في الكود الحقيقي. / Their use in the tree's code. */
    private val tourUsage = tourChrome.joinToString(" ") { "R.string." + it }

    /** شجرة سليمة صغيرة: نشاط واحد، وبند قائمة واحد، ومهمة واحدة تشرحهما. */
    /** A small honest tree: one activity, one menu row, one task explaining both. */
    private fun input(
        surfaces: Map<String, String> = mapOf("AlphaActivity" to "home", "AuthPrompt" to "auth"),
        drawerRows: Map<String, String> = mapOf("drawer_home" to "home"),
        covered: Set<String> = setOf("home", "auth"),
        reserved: Set<String> = emptySet(),
        exempt: Set<String> = emptySet(),
        known: Set<String> = setOf("home", "auth"),
        tourPages: Int = 5,
        minTour: Int = 4,
        maxTour: Int = 6,
        chrome: List<String> = tourChrome,
        appSource: String = "R.string.guide_home_title " + tourUsage,
        manifest: String = "<activity android:name=\".ui.AlphaActivity\" />",
        menu: String = "getString(R.string.drawer_home)",
        extraStrings: String = "",
        stringsXml: String? = null
    ): GuideCoverage.Input = GuideCoverage.Input(
        screens = GuideCoverage.Screens(
            surfaces = surfaces,
            drawerRows = drawerRows,
            covered = covered,
            reserved = reserved,
            exempt = exempt,
            known = known
        ),
        tour = GuideCoverage.Tour(pages = tourPages, min = minTour, max = maxTour, chrome = chrome),
        files = GuideCoverage.Files(
            appSource = appSource,
            manifest = manifest,
            menu = menu,
            stringsXml = stringsXml ?: (
                "<string name=\"guide_home_title\">الرئيسية</string>\n" + tourKeys + "\n" + extraStrings
                )
        )
    )

    // ---------------------------------------------------------------- الحالات السليمة / honest cases

    @Test fun aScreenExplainedByATaskPasses() {
        val r = GuideCoverage.report(input())
        assertTrue(r.toString(), r.passed)
    }

    @Test fun aReservedScreenPassesWithoutExplanation() {
        val r = GuideCoverage.report(
            input(
                known = setOf("home", "auth", "session_table"),
                reserved = setOf("session_table")
            )
        )
        assertTrue(r.toString(), r.passed)
    }

    @Test fun anExemptScreenPassesWithoutExplanation() {
        val r = GuideCoverage.report(
            input(known = setOf("home", "auth", "guide_index"), exempt = setOf("guide_index"))
        )
        assertTrue(r.toString(), r.passed)
    }

    @Test fun aLatinWordCopiedFromAButtonIsAllowed() {
        val r = GuideCoverage.report(
            input(
                stringsXml = "<string name=\"guide_home_title\">تصدير كملف PDF</string>\n" + tourKeys
            )
        )
        assertTrue(r.toString(), r.passed)
    }

    @Test fun aFormatSpecifierIsNotLatinText() {
        val r = GuideCoverage.report(input())
        assertTrue(r.toString(), r.passed)
    }

    // ---------------------------------------------------------------- الطرق اللي لازم تتلقط / what has to be caught

    @Test fun aScreenWithNoExplanationIsCaught() {
        val r = GuideCoverage.report(input(known = setOf("home", "auth", "qbank")))
        assertFalse(r.passed)
        assertEquals(listOf("qbank"), r.uncoveredScreens)
    }

    @Test fun aTaskPointingAtAnUnknownScreenIsCaught() {
        val r = GuideCoverage.report(input(covered = setOf("home", "auth", "ghost")))
        assertFalse(r.passed)
        assertEquals(listOf("ghost"), r.unknownScreens)
    }

    @Test fun aNewActivityWithNoEntryIsCaught() {
        val r = GuideCoverage.report(
            input(
                manifest = "<activity android:name=\".ui.AlphaActivity\" />" +
                    "<activity android:name=\".ui.BetaActivity\" />"
            )
        )
        assertFalse(r.passed)
        assertEquals(listOf("BetaActivity"), r.unknownSurfaces)
    }

    @Test fun anEntryWithNoActivityIsCaught() {
        val r = GuideCoverage.report(
            input(surfaces = mapOf("AlphaActivity" to "home", "GoneActivity" to "auth"))
        )
        assertFalse(r.passed)
        assertEquals(listOf("GoneActivity"), r.staleSurfaces)
    }

    @Test fun aMenuRowWithNoEntryIsCaught() {
        val r = GuideCoverage.report(
            input(menu = "getString(R.string.drawer_home); getString(R.string.drawer_qbank)")
        )
        assertFalse(r.passed)
        assertEquals(listOf("drawer_qbank"), r.unknownRows)
    }

    @Test fun anEntryMissingFromTheMenuIsCaught() {
        val r = GuideCoverage.report(
            input(drawerRows = mapOf("drawer_home" to "home", "drawer_gone" to "auth"))
        )
        assertFalse(r.passed)
        assertEquals(listOf("drawer_gone"), r.staleRows)
    }

    @Test fun aGuideKeyMissingFromTheStringsIsCaught() {
        val r = GuideCoverage.report(
            input(appSource = "R.string.guide_home_title + R.string.guide_missing")
        )
        assertFalse(r.passed)
        assertEquals(listOf("guide_missing"), r.missingText)
    }

    @Test fun aGuideStringNoOneUsesIsCaught() {
        val r = GuideCoverage.report(input(extraStrings = "<string name=\"guide_orphan\">نص قديم</string>"))
        assertFalse(r.passed)
        assertEquals(listOf("guide_orphan"), r.orphanText)
    }

    @Test fun aLatinLetterInArabicTextIsCaught() {
        val r = GuideCoverage.report(input(extraStrings = "<string name=\"guide_bad\">اضغط Settings</string>"))
        assertFalse(r.passed)
        assertEquals(listOf("guide_bad"), r.latinText)
    }

    @Test fun aTourOutsideItsBoundsIsCaught() {
        val r = GuideCoverage.report(input(tourPages = 3))
        assertFalse(r.passed)
        assertTrue(r.tourProblems.toString(), r.tourProblems.isNotEmpty())
    }

    @Test fun aTourMissingItsSkipButtonTextIsCaught() {
        val r = GuideCoverage.report(
            input(
                stringsXml = "<string name=\"guide_home_title\">الرئيسية</string>"
            )
        )
        assertFalse(r.passed)
        assertTrue(r.tourProblems.toString(), r.tourProblems.isNotEmpty())
    }
}
