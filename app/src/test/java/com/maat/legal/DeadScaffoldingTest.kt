package com.maat.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * بند ٣ (السقالات الميتة) — شرط القبول بتاع الـissue زي ما هو مكتوب، كاختبار بيمنع الرجوع:
 *
 * - `HiltAndroidApp` و`AndroidEntryPoint` مش موجودين في `app/src` خالص.
 * - كل تخطيط في `res/layout` له مرجع من الكود: `R.layout.<الاسم>`، أو كلاس الـbinding بتاعه، أو
 *   `@layout/<الاسم>` من تخطيط تاني. التخطيط اللي مالوش مرجع بيتبني في كل بناء ومحدش بيشوفه.
 * - ملفات `assets/dexopt` لو رجعت، لازم يكون `androidx.profileinstaller` معتمد في البناء، وإلا
 *   يبقوا ملفات محدش بيولّدها ولا بيقراها.
 *
 * الاختبار ده بيفشل على الشجرة اللي قبل الإصلاح (٥ تخطيطات ميتة + ٣ مواضع Hilt + ملفين dexopt)،
 * وبينجح على اللي بعدها. الحاجات اللي مينفعش تتقاس في اختبار وحدة — عدد الاختبارات اللي بيعدّوا،
 * ونجاح `assembleDebug`، ووقت البناء قبل وبعد — مكانها التشغيل في الـCI، مش هنا.
 *
 * Item 3 (dead scaffolding) — the issue's acceptance condition as written, as a test that stops it
 * coming back:
 *
 * - `HiltAndroidApp` and `AndroidEntryPoint` appear nowhere in `app/src`.
 * - Every layout in `res/layout` is reached from the code: `R.layout.<name>`, its binding class, or
 *   `@layout/<name>` from another layout. A layout with no reference is built on every build and
 *   seen by nobody.
 * - If `assets/dexopt` comes back, `androidx.profileinstaller` has to be a dependency, or those
 *   files are ones nothing generates and nothing reads.
 *
 * This test fails on the tree before the fix (five dead layouts, three Hilt sites, two dexopt files)
 * and passes on the tree after it. What a unit test cannot measure — how many tests pass, whether
 * `assembleDebug` succeeds, the build time before and after — belongs to the CI run, not here.
 */
class DeadScaffoldingTest {

    /** جذر المستودع: الاختبار بيشتغل من مجلد الموديول، فبندور فوق لحد `settings.gradle.kts`. */
    /** The repository root: the test runs from the module folder, so it walks up to `settings.gradle.kts`. */
    private fun repoRoot(): File {
        var dir: File? = File(".").absoluteFile
        var depth = 0
        while (dir != null && depth < 6) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
            depth++
        }
        // احتياطي: لو الاختبار اشتغل من `app` نفسها، الأب هو الجذر.
        // A fallback: when the test runs from `app` itself, its parent is the root.
        val app = File("app").absoluteFile
        if (File(app, "src/main").isDirectory) return app.parentFile
        error("the repository root was not found from " + File(".").absolutePath)
    }

    private fun sourceFiles(dir: File, vararg ext: String): List<File> =
        dir.walkTopDown().filter { it.isFile && ext.any { e -> it.name.endsWith(e) } }.toList()

    @Test
    fun noHiltIsLeftInTheApp() {
        val root = repoRoot()
        val marks = listOf("HiltAndroidApp", "AndroidEntryPoint", "dagger.hilt", "hilt-android")
        val hits = ArrayList<String>()
        for (f in sourceFiles(File(root, "app/src"), ".kt", ".java", ".xml", ".kts", ".gradle")) {
            // الاختبار ده بيكتب أسماء العلامات كنصوص عشان يبحث عنها، فبيتخطى نفسه ومش بيتخطى غيره.
            // This acceptance test spells the marks out as text to search for them, so it skips
            // itself and nothing else: a mark in any other file still fails the check.
            if (f.name == "DeadScaffoldingTest.kt") continue
            val text = f.readText()
            for (mark in marks) {
                if (text.contains(mark)) hits.add(f.relativeTo(root).path + ": " + mark)
            }
        }
        assertEquals("no Hilt is left in the app: " + hits, emptyList<String>(), hits)
    }

    @Test
    fun everyLayoutIsReachedFromTheCode() {
        val root = repoRoot()
        val layouts = File(root, "app/src/main/res/layout").listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(".xml") }
        assertTrue("the layout folder should not be empty", layouts.isNotEmpty())
        val sources = sourceFiles(File(root, "app/src/main"), ".kt", ".java", ".xml").map { it.readText() }
        val unreached = layouts.filter { f ->
            val snake = f.name.removeSuffix(".xml")
            // كلاس الـbinding بيتولد من اسم الملف: activity_lesson ← ActivityLessonBinding.
            // The binding class is generated from the file name: activity_lesson ← ActivityLessonBinding.
            val binding = snake.split("_")
                .joinToString("") { p -> p.replaceFirstChar { it.uppercaseChar() } } + "Binding"
            sources.none {
                it.contains("R.layout." + snake) || it.contains(binding) || it.contains("@layout/" + snake)
            }
        }.map { it.name }
        assertEquals("every layout is used somewhere: " + unreached, emptyList<String>(), unreached)
    }

    @Test
    fun theDexoptAssetsHaveTheirGenerator() {
        val root = repoRoot()
        val dexopt = File(root, "app/src/main/assets/dexopt")
        // اتشالت خلاص وده المطلوب؛ الاختبار بيمنع رجوعها من غير مولّد.
        // They are gone, which is what was asked; the test stops them coming back with no generator.
        if (!dexopt.isDirectory) return
        val build = File(root, "app/build.gradle.kts").readText()
        assertTrue(
            "the baseline profiles under assets/dexopt need androidx.profileinstaller as a dependency",
            build.contains("androidx.profileinstaller")
        )
    }
}
