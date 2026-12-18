package com.maat.legal

import com.maat.legal.guide.GuideCatalog
import com.maat.legal.guide.GuideScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * البوابة الحقيقية: تقرأ شجرة التطبيق نفسها، وتقارنها بالسجل الواحد، وتفشل لو شاشة بلا شرح، أو موضوع
 * يشير إلى شاشة اتشالت، أو اسم زر مش موجود في موارد النصوص، أو نص عربي فيه حروف لاتينية، أو جولة
 * خرجت عن أربع إلى ست شاشات.
 *
 * The real gate: it reads the app's own tree, compares it with the one registry, and fails on a screen
 * with no explanation, a topic pointing at a removed screen, a button name that is not in the string
 * resources, an Arabic string with Latin letters, or a tour outside four to six screens.
 *
 * الحد: البوابة تثبت التغطية والأسماء، مش إن الطريق قابل للتنفيذ. ده بيتثبت بتجربة قارئ شاشة على
 * تليفون حقيقي على نفس البناء، ومكتوبة في `docs/guide-device-check.md`.
 *
 * The limit: the gate proves coverage and names, not that a path can be walked. That is proven by a
 * screen-reader run on a real phone against the same build, written down in `docs/guide-device-check.md`.
 */
class GuideGateTest {

    @Test fun everyScreenAndEveryNameInTheGuideMatchesTheApp() {
        val report = GuideCoverage.report(input())
        assertTrue(explain(report), report.passed)
    }

    @Test fun everyReservedScreenCarriesAReason() {
        GuideCatalog.reserved.forEach { entry ->
            assertTrue(
                "شاشة محجوزة بلا سبب مكتوب: " + entry.screen.name + " / a reserved screen with no reason",
                entry.reason.isNotBlank()
            )
        }
    }

    @Test fun theTourStaysInsideItsBounds() {
        assertTrue(
            "عدد شاشات الجولة " + GuideCatalog.tour.size +
                " / the tour's screen count is outside the bounds",
            GuideCatalog.tour.size in GuideCatalog.MIN_TOUR..GuideCatalog.MAX_TOUR
        )
    }

    /** تقرير مقروء لكل قائمة، بالعربي وبالإنجليزي، عشان اللي يقرا الخطأ يعرف يصلح إيه. */
    /** A readable report per list, in Arabic and English, so whoever reads the failure knows what to fix. */
    /**
     * أقواس الدليل متوازنة: كل بلوك GuideTopic بيتقفل. الغلطة دي مابتوقفش الفحص ده، لكنها بتوقف بناء
     * الـAPK، فالبوابة هنا بدل ما البناء هو اللي يكتشفها.
     *
     * The guide's brackets are balanced: every GuideTopic block closes. That mistake does not fail this
     * check, but it does fail the APK build, so the gate sits here instead of the build finding it.
     */
    @Test fun theGuideContentOpensAndClosesEveryBlock() {
        val text = read("src/main/java/com/maat/legal/guide/GuideContent.kt")
        assertEquals(
            "أقواس ملف الدليل مش متوازنة / the guide file's brackets are not balanced",
            0,
            imbalance(text)
        )
    }

    /**
     * فرق الأقواس في نص كوتلن، بعد ما بيتشال الكومنت والنصوص. الموجب معناه قوس فتح زيادة، والسالب
     * قوس قفل زيادة.
     *
     * The bracket difference in Kotlin text, after comments and literals are removed. Positive means an
     * unclosed opener, negative an extra closer.
     */
    private fun imbalance(text: String): Int {
        var depth = 0
        var i = 0
        var line = false
        var block = false
        var quote = false
        var character = false
        while (i < text.length) {
            val c = text[i]
            val next = if (i + 1 < text.length) text[i + 1] else ' '
            if (line) {
                if (c == '\n') line = false
            } else if (block) {
                if (c == '*' && next == '/') { block = false; i++ }
            } else if (quote) {
                if (c == '\\') i++ else if (c == '"') quote = false
            } else if (character) {
                if (c == '\\') i++ else if (c == '\'') character = false
            } else if (c == '/' && next == '/') {
                line = true
            } else if (c == '/' && next == '*') {
                block = true; i++
            } else if (c == '"') {
                quote = true
            } else if (c == '\'') {
                character = true
            } else if (c == '(' || c == '{' || c == '[') {
                depth++
            } else if (c == ')' || c == '}' || c == ']') {
                depth--
            }
            i++
        }
        return depth
    }

    private fun explain(r: GuideCoverage.Report): String = buildString {
        append("تغطية الدليل مش مكتملة / the guide's coverage is incomplete: ")
        append("شاشات بلا شرح: ").append(r.uncoveredScreens.joinToString("، "))
        append(" | مواضيع تشير لشاشة غير معروفة: ").append(r.unknownScreens.joinToString("، "))
        append(" | نشاطات جديدة بلا مدخل: ").append(r.unknownSurfaces.joinToString("، "))
        append(" | مدخلات بلا نشاط: ").append(r.staleSurfaces.joinToString("، "))
        append(" | بنود قائمة بلا مدخل: ").append(r.unknownRows.joinToString("، "))
        append(" | مدخلات مش في القائمة: ").append(r.staleRows.joinToString("، "))
        append(" | نصوص ناقصة: ").append(r.missingText.joinToString("، "))
        append(" | نصوص بلا استخدام: ").append(r.orphanText.joinToString("، "))
        append(" | حروف لاتينية: ").append(r.latinText.joinToString("، "))
        append(" | الجولة: ").append(r.tourProblems.joinToString("، "))
    }

    private fun input(): GuideCoverage.Input = GuideCoverage.Input(
        screens = GuideCoverage.Screens(
            surfaces = GuideCatalog.surfaces.mapValues { it.value.name },
            drawerRows = GuideCatalog.drawerRows.mapValues { it.value.name },
            covered = GuideCatalog.topics.flatMap { it.screens }.map { it.name }.toSet(),
            reserved = GuideCatalog.reserved.map { it.screen.name }.toSet(),
            exempt = GuideCatalog.exempt.keys.map { it.name }.toSet(),
            known = enumValues<GuideScreen>().map { it.name }.toSet()
        ),
        tour = GuideCoverage.Tour(
            pages = GuideCatalog.tour.size,
            min = GuideCatalog.MIN_TOUR,
            max = GuideCatalog.MAX_TOUR,
            chrome = GuideCatalog.tourChrome
        ),
        files = GuideCoverage.Files(
            appSource = appSource(),
            manifest = read("src/main/AndroidManifest.xml"),
            menu = read("src/main/java/com/maat/legal/MainMenu.kt"),
            stringsXml = read("src/main/res/values/strings.xml")
        )
    )

    /** جذر الموديول: بيتشغّل من `app/` أو من جذر الريبو. / The module root: runs from `app/` or the repo root. */
    private fun root(): File =
        listOf(File("app"), File(".")).firstOrNull { File(it, "src/main/AndroidManifest.xml").exists() }
            ?: error("مفيش app/src/main ولا src/main / neither app/src/main nor src/main is here")

    private fun read(path: String): String = File(root(), path).readText()

    /** كود التطبيق كله، لاستخراج مفاتيح النصوص المستخدمة. / All the app's code, to find used string keys. */
    private fun appSource(): String =
        File(root(), "src/main/java").walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .joinToString("\n") { it.readText() }
}
