package com.maat.legal

import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.maat.legal.lessons.WhatToDoRepository
import com.maat.legal.ui.WhatToDoActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * «أعمل إيه؟» after its move to Compose. The rows and the case text live in the semantics
 * tree, which is what TalkBack reads, so the tests read that tree.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class WtdTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** Each case needs its own intent, so the rule is applied by hand around the body. */
    private fun withRule(intent: Intent, body:(AndroidComposeTestRule<ActivityScenarioRule<WhatToDoActivity>, WhatToDoActivity>) -> Unit) {
        val scenarioRule = ActivityScenarioRule<WhatToDoActivity>(intent)
        val rule = AndroidComposeTestRule(scenarioRule) { r ->
            var a: WhatToDoActivity? = null
            r.scenario.onActivity { a = it }
            a!!
        }
        rule.apply(object : Statement() {
            override fun evaluate() = body(rule)
        }, Description.EMPTY).evaluate()
    }

    /** Every text and content description in the semantics tree, in reading order. */
    private fun semanticsTexts(rule: AndroidComposeTestRule<*, *>): List<String> {
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("\n") { t -> t.text }
            // A node with both speaks its text once; the description is the same words.
            if (text != null) out += text
            else n.config.getOrNull(SemanticsProperties.ContentDescription)?.let { out +=it.joinToString(" ") }
            n.children.forEach(::walk)
        }
        // الشاشة ليها جذرين: خلفية الصفحة المتدرجة (بلا نصوص، مستبعدة من قارئ الشاشة) وجذر المحتوى.
        // النصوص بتتجمع من الجذرين بالترتيب، فالترتيب المنطقي زي ما هو.
        // The screen has two roots: the page-gradient backdrop (no text, excluded from the screen
        // reader) and the content root. Texts are collected from both in order, so the logical
        // order is unchanged.
        rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach(::walk)
        return out
    }

    @Test fun listShowsAll30QuestionsAsLabeledButtons() {
        val s = WhatToDoRepository.load(ctx)!!
        assertEquals(30, s.cases.size)
        withRule(Intent(ctx, WhatToDoActivity::class.java)) { rule ->
            s.cases.forEach { c ->
                rule.onNode(hasText(c.question) and hasClickAction()).assertExists()
            }
        }
    }

    @Test fun everyCaseIsReadVerbatimInOrder() {
        val s = WhatToDoRepository.load(ctx)!!
        s.cases.forEach { c ->
            val intent = Intent(ctx, WhatToDoActivity::class.java).putExtra(WhatToDoActivity.EXTRA_CASE_ID, c.id)
            withRule(intent) { rule ->
                val all = semanticsTexts(rule)
                val q = all.indexOf(c.question)
                assertTrue(c.id + " question", q >= 0)
                val status = all.indexOfFirst { it.startsWith("حالة التوثيق") }
                assertEquals(c.id + " status directly after question", q + 1, status)
                assertTrue(c.id, all[status].contains(c.needsConfirmationNote))
                var last = status
                val ordered = c.steps.map { st -> all.indexOfFirst { it.endsWith(st) &&
it.startsWith("الخطوة") } } +
                    c.documents.map { all.indexOf(it) } + listOf(all.indexOf(c.authority), all.indexOf(c.fees), all.indexOf(c.duration)) +
                    c.warnings.map { all.indexOf(it) } + c.sources.map { all.indexOf(it) }
                ordered.forEach { i -> assertTrue(c.id + " missing or out of order", i > last); last = i }
            }
        }
    }

    @Test fun renderOneCase() {
        val c = WhatToDoRepository.load(ctx)!!.cases[0]
        val intent = Intent(ctx, WhatToDoActivity::class.java).putExtra(WhatToDoActivity.EXTRA_CASE_ID, c.id)
        withRule(intent) { rule ->
            rule.onNode(hasText(c.question), useUnmergedTree = true).assertExists()
            // One way back only: the top bar's arrow. A second back button under the case would
            // be the same thing twice for a reader who hears it.
            rule.onNode(hasText(ctx.getString(R.string.wtd_back)), useUnmergedTree =true).assertDoesNotExist()
        }
    }
}
