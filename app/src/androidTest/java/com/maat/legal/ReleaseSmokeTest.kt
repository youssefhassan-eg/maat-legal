package com.maat.legal

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.RecorderActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * فحص النسخة المرشحة على جهاز: التطبيق بيفتح، والبحث بيلاقي مواد، وكل عنصر بياخد تركيز له اسم
 * مقروء، وشاشة التسجيل بتفتح بزرّها. الاختبار بيشتغل على محاكي أو تليفون، والـCI بيشغّله على محاكي
 * في `.github/workflows/android-smoke.yml`، والشرح الكامل في `docs/release-smoke-test.md`.
 *
 * The candidate build's check on a device: the app opens, a search finds articles, every focusable
 * control has a spoken name, and the recorder screen opens with its control. It runs on an emulator
 * or a phone, CI runs it on an emulator in `.github/workflows/android-smoke.yml`, and the full
 * description is in `docs/release-smoke-test.md`.
 *
 * اللي محتاج تليفون حقيقي ومش هنا: TalkBack نفسه، وتسجيل صوت حقيقي، والتنقية. دول في نفس الملف:
 * نتيجة منفصلة على الجهاز اللي بيتجرّب عليه.
 * What needs a real phone and is not here: TalkBack itself, a real audio recording, and the denoise
 * pass. Those are a separate result on the device under review, recorded in the same document.
 */
@RunWith(AndroidJUnit4::class)
class ReleaseSmokeTest {

    private val rule = createAndroidComposeRule<MainActivity>()

    // الجولة الأول وبعدها الشاشة: تسجيل إن الجولة اتشافت لازم يحصل قبل ما الرئيسية تفتح، وإلا أول
    // frame بيبقى الجولة والتست بيقيس شاشة مش اللي هو عايز يقيسها.
    // The tour first, the screen after it: recording that the tour was seen has to happen before home
    // opens, otherwise the first frame is the tour and the test measures a screen it did not mean to.
    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(GuideSeenRule()).around(rule)

    /** التطبيق بيفتح على الرئيسية بخانة البحث والقائمة. / The app opens on the home screen with its box and menu. */
    @Test
    fun theAppOpensOnTheHomeScreenWithItsSearchBox() {
        rule.onNodeWithTag("home_search_field").assertExists()
        rule.onNodeWithTag("home_search_icon").assertExists()
        rule.onNodeWithTag("home_menu").assertExists()
    }

    /**
     * بحث مكتوب في الخانة بيرجع مواد. البحث بيقرا الفهرس من قاعدة البيانات، والفهرس بيتبني من
     * المحتوى اللي في الأصول، فالمهلة هنا بتستنى بناء الفهرس مش الشبكة.
     * A search typed in the box returns articles. The search reads the index from the database, and
     * the index is built from the bundled content, so the wait here is for the index, not the network.
     */
    @Test
    fun aSearchTypedInTheBoxFindsArticles() {
        val box = rule.onNodeWithTag("home_search_field")
        box.performClick()
        box.performTextReplacement("قانون")
        rule.onNodeWithTag("home_search_icon").performClick()
        rule.waitUntil(timeoutMillis = 120_000) { rule.activity.rows.isNotEmpty() }
        assertTrue("البحث بيرجع صفوف فيها نتيجة", rule.activity.rows.any { it.text.isNotBlank() })
    }

    /**
     * ترتيب التركيز: كل عنصر بياخد تركيز أو بيتداس لازم يكون له اسم مقروء — نص أو وصف صوتي أو نص
     * قابل للكتابة. عنصر ساكت معناه إن اللي بيستخدم قارئ الشاشة بيعدّي عليه من غير ما يعرف هو إيه.
     * Focus order: every focusable or tappable control must have a spoken name — text, a content
     * description, or editable text. A silent control means a screen-reader user passes over it
     * without knowing what it is.
     */
    @Test
    fun everyFocusableControlOnTheHomeScreenHasASpokenName() {
        val nodes = rule.onAllNodes(hasClickAction() or isFocusable()).fetchSemanticsNodes()
        assertTrue("الرئيسية فيها عناصر بتاخد تركيز", nodes.isNotEmpty())
        val silent = nodes.filter { node ->
            val config = node.config
            // contains + get هما اللي بيقروا الخاصية، ومفيش اعتماد على أي دالة مساعدة ممكن تغيّر.
            // contains + get read the property, with no dependency on a helper that might change.
            val described = config.contains(SemanticsProperties.ContentDescription) &&
                config[SemanticsProperties.ContentDescription].isNotEmpty()
            val text = config.contains(SemanticsProperties.Text) &&
                config[SemanticsProperties.Text].isNotEmpty()
            val editable = config.contains(SemanticsProperties.EditableText) &&
                config[SemanticsProperties.EditableText].text.isNotEmpty()
            !described && !text && !editable
        }
        assertTrue(
            "عناصر بتاخد تركيز من غير اسم مقروء: " + silent.map { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }
}

/**
 * شاشة التسجيل: بتفتح، وسطر حالتها موجود، وفيها عنصر بيتداس. التسجيل نفسه بصوت حقيقي والتنقية
 * عليهم في نتيجة الجهاز الحقيقي، لأن المحاكي في الـCI بيشتغل من غير صوت.
 *
 * The recorder screen: it opens, its status line is there, and it carries a control to press. The
 * recording itself, with real audio, and the denoise pass belong to the real-device result, because
 * the emulator in CI runs without audio.
 */
@RunWith(AndroidJUnit4::class)
class RecorderScreenSmokeTest {

    @get:Rule
    val rule = createAndroidComposeRule<RecorderActivity>()

    @Test
    fun theRecorderScreenOpensWithItsStatusLineAndAControl() {
        rule.onNodeWithTag("rec_status").assertExists()
        assertTrue(
            "شاشة التسجيل فيها عنصر بيتداس",
            rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        )
    }
}
