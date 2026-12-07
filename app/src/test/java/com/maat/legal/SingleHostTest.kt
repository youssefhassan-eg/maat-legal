package com.maat.legal

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.ui.SettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد. الاختبار بيثبت إن
 * الإعدادات مابقاش فيها غير ComposeView واحدة، ومفيش شريط فيوز تحتها، وإن عناصر الشريط لسه
 * موجودة بأوصافها الصوتية زي ما كانت.
 *
 * A screen on one Compose host: backdrop, bar and content in a single composition. This proves the
 * settings screen now holds one ComposeView, no View bar under it, and that the bar's elements are
 * still there with the spoken descriptions they had.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class SingleHostTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** Each test needs its own activity, so the rule is applied by hand around the body. */
    private fun withSettings(body: (AndroidComposeTestRule<ActivityScenarioRule<SettingsActivity>, SettingsActivity>) -> Unit) {
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        AssetJsonLoader(ctx).seedIfNeeded()
        val scenarioRule = ActivityScenarioRule<SettingsActivity>(Intent(ctx, SettingsActivity::class.java))
        val rule = AndroidComposeTestRule(scenarioRule) { r ->
            var a: SettingsActivity? = null
            repeat(50) {
                if (a == null) {
                    try { r.scenario.onActivity { a = it } } catch (e: Throwable) { }
                    if (a == null) org.robolectric.shadows.ShadowLooper.idleMainLooper()
                }
            }
            a ?: error("SettingsActivity did not start")
        }
        try {
            rule.apply(object : Statement() {
                override fun evaluate() = body(rule)
            }, Description.EMPTY).evaluate()
        } finally {
            try { scenarioRule.scenario.close() } catch (e: Throwable) { }
        }
    }

    /** كل الـComposeView اللي في الشجرة. / Every ComposeView in the tree. */
    private fun countComposeViews(v: View): Int {
        var n = if (v is ComposeView) 1 else 0
        if (v is ViewGroup) for (i in 0 until v.childCount) n += countComposeViews(v.getChildAt(i))
        return n
    }

    private fun semanticsTexts(rule: AndroidComposeTestRule<*, *>): List<String> {
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
            n.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { out += it }
            n.children.forEach(::walk)
        }
        rule.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true)
            .fetchSemanticsNodes().forEach(::walk)
        return out
    }

    @Test fun settingsDrawsOnOneHost() {
        withSettings { rule ->
            val a = rule.activity
            assertEquals("one Compose host on the screen", 1, countComposeViews(a.window.decorView))
            // الشريط القديم كان LinearLayout بمعرّف screenRoot وفيه شريط فيوز: لازم يكون خلص.
            // The old shell was a LinearLayout with screenRoot holding a View bar: it must be gone.
            assertNull("no View shell under the host", a.findViewById<View>(R.id.screenRoot))
            assertNull("no View bar in the tree", a.findViewById<View>(R.id.topTitle))
            assertNull(a.findViewById<View>(R.id.topBack))
            assertNull(a.findViewById<View>(R.id.topMenu))
        }
    }

    @Test fun theBarKeepsItsSpokenDescriptions() {
        withSettings { rule ->
            rule.onNodeWithContentDescription(ctx.getString(R.string.back_desc)).assertExists()
            rule.onNodeWithContentDescription(ctx.getString(R.string.menu_desc)).assertExists()
            assertTrue(
                "the screen title is announced as a heading",
                rule.onAllNodes(isHeading()).fetchSemanticsNodes().isNotEmpty()
            )
            rule.onNodeWithText(rule.activity.title.toString()).assertExists()
        }
    }

    @Test fun theScreenContentIsStillThere() {
        withSettings { rule ->
            // كلام الشاشة نفسها لسه في شجرة القارئ، مش بس الشريط.
            // The screen's own words are still in the reader's tree, not just the bar.
            val texts = semanticsTexts(rule)
            assertTrue("the screen still carries its own words", texts.size > 10)
        }
    }
}
