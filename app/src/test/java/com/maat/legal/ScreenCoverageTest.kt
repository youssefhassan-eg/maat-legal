package com.maat.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * البوابة بتختبر نفسها: كل طريقة تحايل اتجرّبت على البوابة (تسعة لحد دلوقتي) ليها حالة هنا لازم
 * تتلقط، والحالات السليمة لازم تعدّي. من غير الحالات دي أي ثغرة جديدة بترجع تاني ومحدش بياخد باله.
 *
 * The gate tests itself: every way of slipping past it that has been tried so far (nine of them) has a
 * case here that has to be caught, and the honest cases have to pass. Without these cases a new hole
 * comes back and nobody notices.
 */
class ScreenCoverageTest {

    private fun tree(vararg files: Pair<String, String>): Map<String, String> = files.toMap()

    /** ملف البوابة في الحالات: تست حقيقي حول الجسم، لأن التغطية بتتحسب من اللي بيوصل من `@Test` بس. */
    /** The gate file in a fixture: a real test wrapped around the body, because coverage counts only what a `@Test` reaches. */
    private fun gate(body: String): Pair<String, String> =
        ScreenCoverage.GATE to "class Gate {\n    @Test fun t() {\n$body\n    }\n}\n"

    /** تست TalkBack في الحالات: نفس الحكاية، النداء لازم يكون جوه `@Test`. */
    /** The TalkBack file in a fixture: same thing, the call has to sit inside a `@Test`. */
    private fun talkBack(body: String): Pair<String, String> =
        ScreenCoverage.TALK_BACK to "class T {\n    @Test fun t() {\n$body\n    }\n}\n"

    private fun host(name: String, body: String): Pair<String, String> =
        "src/main/java/com/maat/legal/ui/$name.kt" to body

    private fun screen(name: String, body: String = ""): Pair<String, String> =
        "src/main/java/com/maat/legal/ui/compose/$name.kt" to "@Composable\nfun $name() {\n$body\n}\n"

    private fun report(
        files: Map<String, String>,
        outsideTheGate: Map<String, String> = emptyMap(),
        parts: Set<String> = emptySet()
    ): ScreenCoverage.Report = ScreenCoverage.report(files, outsideTheGate, parts)

    // ---------------------------------------------------------------- الحالات السليمة / the honest cases

    @Test fun aScreenOpenedInASetContentPasses() {
        val r = report(
            tree(
                gate("rule.setContent { MaatTheme { AlphaScreen() } }"),
                screen("AlphaScreen")
            )
        )
        assertEquals(r.uncovered.toString(), listOf("AlphaScreen"), r.screens)
        assertTrue(r.toString(), r.passed)
    }

    @Test fun aScreenDrawnByAHostThatTalkBackOpensPasses() {
        // الغلاف `setScreenContent` معرّف هنا زي ما هو معرّف في `BaseActivity`: جذر التركيب بيتعرّف من
        // جسم الدالة اللي بينادي `setContent`، مش من اسمه.
        // The `setScreenContent` wrapper is defined here the way `BaseActivity` defines it: a
        // composition root is found from the body that calls `setContent`, not from its name.
        val r = report(
            tree(
                gate(""),
                host(
                    "BaseActivity",
                    "open class BaseActivity {\n fun setScreenContent(content: @Composable () -> Unit)" +
                        " { setContent { content() } }\n}\n"
                ),
                host(
                    "MainActivity",
                    "class MainActivity {\n fun onCreate() { setScreenContent { DeltaScreen() } }\n}\n"
                ),
                screen("DeltaScreen"),
                talkBack("launch(MainActivity::class.java)")
            )
        )
        assertTrue(r.toString(), r.passed)
    }

    @Test fun aListedScreenThatNoTestOpensIsNotAFailure() {
        val r = report(
            tree(gate(""), screen("BetaScreen")),
            outsideTheGate = mapOf("BetaScreen" to "لسه بره البوابة")
        )
        assertTrue(r.toString(), r.passed)
    }

    @Test fun aComposableThatIsNotNamedScreenIsFineOnceListed() {
        val files = tree(
            gate("rule.setContent { AlphaScreen() }"),
            screen("AlphaScreen", "BetaPane()"),
            screen("BetaPane")
        )
        assertEquals(listOf("BetaPane"), report(files).unclassified)
        assertTrue(report(files, parts = setOf("BetaPane")).passed)
    }

    @Test fun aLowercaseHelperEndingInScreenIsNotAScreen() {
        val r = report(
            tree(
                gate(""),
                host(
                    "BaseActivity",
                    "open class BaseActivity {\n @Composable\n fun openMenuFromAnyScreen() { }\n}\n"
                )
            ),
            parts = setOf("openMenuFromAnyScreen")
        )
        assertEquals(emptyList<String>(), r.screens)
        assertTrue(r.toString(), r.passed)
    }

    @Test fun anAnnotationOnTheSameLineStillMarksTheScreen() {
        // أربع أشكال كتابة مابتداريش الشاشة عن الكاشف: أنوتيشن على نفس السطر والدالة تحته، نفس الحاجة
        // كلها في سطر، نوع عام بين `fun` والاسم، والأنوتيشن بالاسم المؤهل كامل.
        // Four spellings that must not hide a screen from the scan: an annotation on the same line with
        // the function under it, the whole thing on one line, a generic type between `fun` and the name,
        // and the annotation written with its full qualified name.
        val r = report(
            tree(
                gate(""),
                "src/main/java/com/maat/legal/ui/compose/BetaScreen.kt" to
                    "@Suppress(\"unused\") @Composable\nfun BetaScreen() { }\n",
                "src/main/java/com/maat/legal/ui/compose/GammaScreen.kt" to
                    "@Suppress(\"unused\") @Composable fun GammaScreen() { }\n",
                "src/main/java/com/maat/legal/ui/compose/DeltaScreen.kt" to
                    "@Composable fun <T> DeltaScreen() { }\n",
                "src/main/java/com/maat/legal/ui/compose/EpsilonScreen.kt" to
                    "@androidx.compose.runtime.Composable fun EpsilonScreen() { }\n"
            )
        )
        assertEquals(
            listOf("BetaScreen", "DeltaScreen", "EpsilonScreen", "GammaScreen"),
            r.screens.sorted()
        )
        assertEquals(4, r.uncovered.size)
    }

    @Test fun aScreenOutsideTheAppPackageIsStillFound() {
        // شاشة في باكدج تاني أو في source set تاني مش بتداري.
        // A screen in another package or another source set does not hide.
        val r = report(
            tree(
                gate(""),
                "src/main/java/com/other/BetaScreen.kt" to "@Composable\nfun BetaScreen() { }\n",
                "src/debug/java/com/maat/legal/ui/compose/GammaScreen.kt" to
                    "@Composable\nfun GammaScreen() { }\n"
            )
        )
        assertEquals(listOf("BetaScreen", "GammaScreen"), r.screens.sorted())
        assertEquals(2, r.uncovered.size)
    }

    @Test fun aDeadHelperInTheGateDoesNotCoverAScreen() {
        // دالة مساعدة محدش بينادي عليها في البوابة مش تغطية، حتى لو جواها `setContent`.
        // A helper nobody calls in the gate is not coverage, even with a `setContent` inside it.
        val r = report(
            tree(
                ScreenCoverage.GATE to
                    "class Gate {\n    @Test fun t() { }\n" +
                    "    private fun helper() { rule.setContent { BetaScreen() } }\n}\n",
                screen("BetaScreen")
            )
        )
        assertEquals(listOf("BetaScreen (BetaScreen.kt)"), r.uncovered)
    }

    @Test fun aTestThatCallsAHelperStillCovers() {
        // الحالة السليمة المضادة: `@Test` بينادي مساعدة، والمساعدة هي اللي بتفتح الشاشة.
        // The honest counterpart: a `@Test` calls a helper, and the helper is what opens the screen.
        val r = report(
            tree(
                ScreenCoverage.GATE to
                    "class Gate {\n    @Test fun t() { openBeta() }\n" +
                    "    private fun openBeta() { rule.setContent { MaatTheme { BetaScreen() } } }\n}\n",
                screen("BetaScreen")
            )
        )
        assertTrue(r.toString(), r.passed)
    }

    @Test fun aHostMentionedOnlyInANonTestFunctionDoesNotCount() {
        // مضيف مذكور في TalkBackTest جوه دالة مش `@Test` مابتتحسبش "بيتفتح في TalkBack".
        // A host mentioned in TalkBackTest inside a function that is not a `@Test` does not count as
        // opened in TalkBack.
        val r = report(
            tree(
                gate(""),
                host(
                    "BaseActivity",
                    "open class BaseActivity {\n fun setScreenContent(content: @Composable () -> Unit)" +
                        " { setContent { content() } }\n}\n"
                ),
                host(
                    "MainActivity",
                    "class MainActivity {\n fun onCreate() { setScreenContent { BetaScreen() } }\n}\n"
                ),
                screen("BetaScreen"),
                ScreenCoverage.TALK_BACK to
                    "class T {\n    @Test fun t() { }\n" +
                    "    private fun unused() { launch(MainActivity::class.java) }\n}\n"
            )
        )
        assertEquals(listOf("BetaScreen (BetaScreen.kt)"), r.uncovered)
    }

    @Test fun aComposableParameterDoesNotMarkTheNextFunction() {
        val r = report(
            tree(
                gate("rule.setContent { MaatTheme { AlphaScreen() } }"),
                "src/main/java/com/maat/legal/ui/compose/AlphaScreen.kt" to
                    "@Composable\nfun AlphaScreen(content: @Composable () -> Unit) { }\n" +
                    "private fun notAComposable() { }\n"
            )
        )
        assertEquals(listOf("AlphaScreen"), r.screens)
        assertEquals(emptyList<String>(), r.unclassified)
        assertTrue(r.toString(), r.passed)
    }

    @Test fun aDeadCompositionRootInAHostIsAnAcceptedLimit() {
        // الحد المكتوب في ScreenCoverage: البوابة بتشوف إن الشاشة بتتفتح في مكان، مش إن المكان
        // ده بيتنفذ. الحالة دي متجمّدة هنا عشان تفضل معروفة، مش عشان تتحسب إثبات — ولو الثغرة دي
        // اتقفلت يوم (مثلًا بفحص إن جذر التركيب بينادى من حياة نشاط حقيقية)، التست دي بتتقلب: تبقى
        // لازم تسقط، مش تعدّي.
        // The limit written in ScreenCoverage: the gate sees that a screen is opened somewhere, not
        // that the place runs. This case is frozen here so the limit stays known, not as a proof — and
        // if that hole is ever closed (by checking that a composition root is reached from a real
        // activity lifecycle, say), this test flips: it has to fail, not pass.
        val r = report(
            tree(
                gate(""),
                host(
                    "MainActivity",
                    "class MainActivity {\n fun neverCalled() { setContent { BetaScreen() } }\n}\n"
                ),
                screen("BetaScreen"),
                talkBack("launch(MainActivity::class.java)")
            )
        )
        assertTrue(r.toString(), r.passed)
    }

    // ---------------------------------------------------------------- طرق التحايل / the bypasses

    @Test fun aScreenNamedOnlyInACommentInTheGateIsNotCovered() {
        val r = report(
            tree(
                gate("// rule.setContent { MaatTheme { BetaScreen() } }"),
                screen("BetaScreen")
            )
        )
        assertEquals(listOf("BetaScreen (BetaScreen.kt)"), r.uncovered)
        assertFalse(r.passed)
    }

    @Test fun aScreenNamedOnlyInAStringInTheGateIsNotCovered() {
        val r = report(
            tree(
                gate("private val fake = \"BetaScreen(state)\""),
                screen("BetaScreen")
            )
        )
        assertEquals(listOf("BetaScreen (BetaScreen.kt)"), r.uncovered)
    }

    @Test fun aScreenNamedOnlyInACommentInAHostIsNotCovered() {
        val r = report(
            tree(
                gate(""),
                host(
                    "MainActivity",
                    "class MainActivity {\n fun onCreate() { setScreenContent { } }\n // BetaScreen()\n}\n"
                ),
                screen("BetaScreen"),
                talkBack("launch(MainActivity::class.java)")
            )
        )
        assertEquals(listOf("BetaScreen (BetaScreen.kt)"), r.uncovered)
    }

    @Test fun aDeadComposableInAHostDoesNotCoverAScreen() {
        val r = report(
            tree(
                gate(""),
                host(
                    "MainActivity",
                    "class MainActivity {\n @Composable\n fun Dead() { BetaScreen() }\n}\n"
                ),
                screen("BetaScreen"),
                talkBack("launch(MainActivity::class.java)")
            ),
            parts = setOf("Dead")
        )
        assertEquals(listOf("BetaScreen (BetaScreen.kt)"), r.uncovered)
    }

    @Test fun aHostThatTalkBackDoesNotOpenDoesNotCoverAScreen() {
        val r = report(
            tree(
                gate(""),
                host(
                    "MainActivity",
                    "class MainActivity {\n fun onCreate() { setScreenContent { BetaScreen() } }\n}\n"
                ),
                screen("BetaScreen"),
                talkBack("launch(OtherActivity::class.java)")
            )
        )
        assertEquals(listOf("BetaScreen (BetaScreen.kt)"), r.uncovered)
    }

    @Test fun anInternalScreenInASubfolderIsFound() {
        val r = report(
            tree(
                gate(""),
                "src/main/java/com/maat/legal/ui/compose/nested/EpsilonScreen.kt" to
                    "@Composable\ninternal fun EpsilonScreen() { }\n"
            )
        )
        assertEquals(listOf("EpsilonScreen"), r.screens)
        assertEquals(listOf("EpsilonScreen (EpsilonScreen.kt)"), r.uncovered)
    }

    @Test fun anExtensionScreenIsFound() {
        val r = report(
            tree(
                gate(""),
                "src/main/java/com/maat/legal/ui/compose/ZetaScreen.kt" to
                    "@Composable\nfun RowScope.ZetaScreen() { }\n"
            )
        )
        assertEquals(listOf("ZetaScreen"), r.screens)
        assertEquals(listOf("ZetaScreen (ZetaScreen.kt)"), r.uncovered)
    }

    @Test fun aScreenOutsideTheComposeFolderIsFound() {
        val r = report(
            tree(
                gate(""),
                "src/main/java/com/maat/legal/ui/BetaScreen.kt" to
                    "@Composable\nprivate fun BetaScreen() { }\n"
            )
        )
        assertEquals(listOf("BetaScreen (BetaScreen.kt)"), r.uncovered)
    }

    @Test fun aComposableNotNamedScreenThatNoOneListsFails() {
        val r = report(
            tree(
                gate("rule.setContent { AlphaScreen() }"),
                screen("AlphaScreen", "BetaPane()"),
                screen("BetaPane")
            )
        )
        assertEquals(listOf("BetaPane"), r.unclassified)
        assertFalse(r.passed)
    }

    // ---------------------------------------------------------------- القوايم بتتصفّر / the lists empty out

    @Test fun aListedScreenThatBecameCoveredFails() {
        val r = report(
            tree(gate("rule.setContent { MaatTheme { AlphaScreen() } }"), screen("AlphaScreen")),
            outsideTheGate = mapOf("AlphaScreen" to "كانت بره البوابة")
        )
        assertEquals(listOf("AlphaScreen (AlphaScreen.kt)"), r.stale)
        assertFalse(r.passed)
    }

    @Test fun aListedNameThatIsNotInTheTreeFails() {
        val r = report(
            tree(gate(""), screen("BetaScreen")),
            outsideTheGate = mapOf("GhostScreen" to "مش موجودة")
        )
        assertEquals(listOf("GhostScreen"), r.unknownInList)
        assertFalse(r.passed)
    }

    @Test fun aListedPartThatIsGoneFails() {
        val r = report(
            tree(gate(""), screen("BetaScreen")),
            parts = setOf("GhostPart")
        )
        assertEquals(listOf("GhostPart"), r.staleParts)
        assertFalse(r.passed)
    }
}
