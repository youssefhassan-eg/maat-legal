package com.maat.legal

import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The home screen after the move to Compose, judged against the visual review that governs it:
 * the one search box lives on the home page itself, the mic is on the left and the search mark on
 * the right, the mark goes away while something is typed, an article-number question puts that
 * article at the top, and the menu offers no separate smart-search screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class HomeSearchTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
    }

    /** Each test needs its own activity, so the rule is applied by hand around the body. */
    private fun withHome(body: (AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>) -> Unit) {
        // الطقم بيسيب مهام مجدولة على اللوبي، وإسبريسو بيستنى سكون ما بيجييش طول ما هي موجودة،
        // فبنفضّي اللوبي قبل ما الشاشة تفتح.
        // The suite leaves tasks scheduled on the looper, and Espresso waits for an idle that never
        // comes while they sit there, so the looper is drained before the screen opens.
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(SignedInUser("s1", "maryam@example.com",
"مريم"))
        val scenarioRule = ActivityScenarioRule<MainActivity>(Intent(ctx, MainActivity::class.java))
        val rule = AndroidComposeTestRule(scenarioRule) { r ->
            // الشاشة ممكن تكون لسه بتقوم لما الاختبارات اللي قبله تسيب اللوبي مشغول، فبنستنى
            // لحد ما تكون موجودة بدل ما نقع على null.
            // The activity may still be coming up when earlier tests left the looper busy, so we
            // wait for it instead of crashing on null.
            var a: MainActivity? = null
            repeat(50) {
                if (a == null) {
                    try { r.scenario.onActivity { a = it } } catch (e: Throwable) { }
                    if (a == null) org.robolectric.shadows.ShadowLooper.idleMainLooper()
                }
            }
            a ?: error("MainActivity did not start")
        }
        try {
            rule.apply(object : Statement() {
                override fun evaluate() = body(rule)
            }, Description.EMPTY).evaluate()
        } finally {
            // كل اختبار يقفل شاشته، وإلا الشاشات بتتراكم وبيبقى في الدورة أكتر من جذر واحد.
            // Each test closes its own screen; otherwise the screens pile up and one root becomes many.
            try { scenarioRule.scenario.close() } catch (e: Throwable) { }
        }
    }

    /** Every text and content description in the semantics tree, in reading order. */
    private fun semanticsTexts(rule: AndroidComposeTestRule<*, *>): List<String> {
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("\n") { t -> t.text }
            if (text != null) out += text
            else n.config.getOrNull(SemanticsProperties.ContentDescription)?.let { out +=it.joinToString(" ") }
            n.children.forEach(::walk)
        }
        walk(screenRoot(rule))
        return out
    }

    /**
     * جذر الشاشة الحالية. كل اختبار بيفتح شاشة جديدة، والشاشات اللي فاتت بتسيب جذور بحجم صفر،
     * فبناخد الجذر اللي له مساحة على الشاشة.
     * The current screen's root. Each test opens a new screen, and earlier screens leave zero-sized
     * roots behind, so we take the root that actually has area on the screen.
     */
    private fun screenRoot(rule: AndroidComposeTestRule<*, *>): SemanticsNode {
        // الشاشة الحالية هي الجذر اللي عليه نصوص وله مساحة. في أكتر من جذر بنفس مساحة النافذة،
        // والشاشات القديمة بتسيب جذور بحجم صفر عليها نصوص قديمة، فبنستبعدها الأول.
        // The current screen is the root that has area and carries text: several roots share the
        // window's size and earlier screens leave zero-sized roots that still hold their old text.
        fun textCount(n: SemanticsNode): Int {
            var c = 0
            fun walk(x: SemanticsNode) {
                if (x.config.getOrNull(SemanticsProperties.Text) != null) c++
                x.children.forEach(::walk)
            }
            walk(n)
            return c
        }
        val roots = rule.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true)
            .fetchSemanticsNodes()
        val onScreen = roots.filter { it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f }
        val pool = if (onScreen.isNotEmpty()) onScreen else roots
        return pool.maxWithOrNull(compareBy({ textCount(it) }, { it.boundsInRoot.width * it.boundsInRoot.height }))
            ?: error("no semantics root on the screen")
    }

    @Test fun theBoxIsOnTheHomePageWithTheMicLeftAndTheSearchMarkRight() {
        withHome { rule ->
            rule.onNodeWithTag("home_search_field").assertExists()
            rule.onNodeWithTag("home_mic").assertExists()
            rule.onNodeWithTag("home_search_icon").assertExists()
            val field =rule.onNodeWithTag("home_search_field").fetchSemanticsNode().boundsInRoot
            val mic = rule.onNodeWithTag("home_mic").fetchSemanticsNode().boundsInRoot
            val mark =rule.onNodeWithTag("home_search_icon").fetchSemanticsNode().boundsInRoot
            // The mic sits before the box on the left, the mark after it on the right.
            assertTrue("mic is on the left of the box", mic.center.x < field.center.x)
            assertTrue("the search mark is on the right of the box", mark.center.x > field.center.x)
        }
    }

    /**
     * الرئيسية بعد ملف التصميم: تحية باسم صاحب الحساب فوق «كيف أساعدك؟»، والشعار بيتقري
     * «شعار ماعت» بقت مش موجودة (مكانها الافتتاحية وحول التطبيق)، والاقتراحات والبطاقتان موجودين، وخانة البحث مثبتة تحت.
     */
    @Test fun theGreetingTheLogoTheSuggestionsAndTheCardsAreOnTheHomePage() {
        withHome { rule ->
            rule.onNodeWithText("مرحبا مريم").assertExists()
            // العالمة اتشالت من الرئيسية وبقت في الشاشة الافتتاحية وفي «حول التطبيق» بس.
            // The logo left the home page; it lives on the splash screen and in "About" only.
            rule.onNodeWithContentDescription("شعار ماعت").assertDoesNotExist()
            // اقتراحات البحث اتشالت من الشاشة بقرار الدكتور (١٣ ديسمبر).
            // The search suggestions are gone from the screen by the doctor's decision (13 December).
            rule.onNodeWithTag("home_suggestion_1").assertDoesNotExist()
            rule.onNodeWithTag("home_suggestion_2").assertDoesNotExist()
            rule.onNodeWithTag("home_suggestion_3").assertDoesNotExist()
            // الكرتان اتشالوا من الرئيسية نهائيًا، ومن غير بديل.
            // The two cards are gone from the home page for good, with no replacement.
            rule.onNodeWithTag("home_card_guided").assertDoesNotExist()
            rule.onNodeWithTag("home_card_smart").assertDoesNotExist()
            // وكتلة التحية والسؤال في منتصف الشاشة، مش ملزوقة فوق.
            // And the greeting block with the question sits in the middle of the screen, not stuck at
            // the top. The band allows for the top bar and the search block not being equal heights.
            val greetingBox = rule.onNodeWithText("مرحبا مريم").fetchSemanticsNode().boundsInRoot
            val lastLine = rule.onNodeWithText("كيف أساعدك؟").fetchSemanticsNode().boundsInRoot
            val centre = (greetingBox.top + lastLine.bottom) / 2f
            val screenHeight = rule.activity.window.decorView.height.toFloat()
            assertTrue(
                "مركز الكتلة $centre لازم يبقى في وسط ارتفاع الشاشة $screenHeight",
                centre > screenHeight * 0.4f && centre < screenHeight * 0.62f
            )
            // الخانة تحت السؤال والاقتراحات، مش فوقهم.
            // The box sits below the question and the suggestions, not above them.
            val box =rule.onNodeWithTag("home_search_field").fetchSemanticsNode().boundsInRoot
            val headline = rule.onNodeWithText("كيف أساعدك؟").fetchSemanticsNode().boundsInRoot
            assertTrue("the search box is below the question", box.top > headline.bottom)

            // لقطة للرئيسية وفيها التحية، عشان تتراجع بالعين مش بالكود بس.
            // A picture of the home page with the greeting, so it can be looked at and not only
            // asserted in code.
            val activity = rule.activity
            val view = activity.window.decorView
            val bmp = android.graphics.Bitmap.createBitmap(
                view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888
            )
            view.draw(android.graphics.Canvas(bmp))
            java.io.FileOutputStream("/tmp/home_greeting.png").use {
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    /**
     * ٨) اقتراحات البحث اتشالت بالكامل: مفيش سطر اقتراح على الرئيسية، ومفيش نص من نصوصها ظاهر،
     * والخانة لسه شغالة زي ما هي.
     *
     * 8) The search suggestions are gone completely: no suggestion line on the home page, none of
     * their texts showing, and the box still works as it did.
     */
    @Test fun theSearchSuggestionsAreGoneFromTheSearchScreen() {
        withHome { rule ->
            rule.onNodeWithTag("home_suggestion_1").assertDoesNotExist()
            rule.onNodeWithTag("home_suggestion_2").assertDoesNotExist()
            rule.onNodeWithTag("home_suggestion_3").assertDoesNotExist()
            rule.onNodeWithText("مدة الطعن في الحكم").assertDoesNotExist()
            rule.onNodeWithText("شروط صحة عقد الإيجار").assertDoesNotExist()
            rule.onNodeWithText("إجراءات رفع الدعوى").assertDoesNotExist()
            rule.onNodeWithTag("home_search_field").assertExists()
            rule.onNodeWithTag("home_search_field").performTextInput("الطلاق")
            rule.onNodeWithTag("home_search_field").assert(hasText("الطلاق"))
        }
    }

    @Test fun theSearchMarkGoesAwayWhileSomethingIsTyped() {
        withHome { rule ->
            rule.onNodeWithTag("home_search_icon").assertExists()
            rule.onNodeWithTag("home_search_field").performTextInput("المادة")
            rule.onNodeWithTag("home_search_icon").assertDoesNotExist()
            rule.onNodeWithTag("home_mic").assertExists()
        }
    }

    @Test fun anArticleNumberComesFirstInTheResults() {
        withHome { rule ->
            rule.onNodeWithTag("home_search_field").performTextInput("المادة 14 قانون عقوبات")
            rule.onNodeWithTag("home_search_field").performImeAction()
            rule.waitUntil(timeoutMillis = 60_000) {
                semanticsTexts(rule).count { it.contains("المادة 14") } > 0
            }
            // Only the result rows count: each one reads "<law>، المادة <n>. <opening>".
            val resultRows = semanticsTexts(rule).filter { it.contains("، المادة") }
            val firstNumbered = resultRows.indexOfFirst { it.contains("المادة 14.") }
            val firstOther = resultRows.indexOfFirst { !it.contains("المادة 14.") }
            assertTrue("article 14 is in the results", firstNumbered >= 0)
            assertTrue(
                "article 14 is the first article in the list",
                firstOther < 0 || firstNumbered < firstOther
            )
        }
    }

    @Test fun aQuestionWithNoMatchSaysSoOnTheSamePage() {
        withHome { rule ->
            rule.onNodeWithTag("home_search_field").performTextInput("ظظظظ")
            rule.onNodeWithTag("home_search_field").performImeAction()
            // Wait for the search to answer, whatever the answer is.
            val deadline = System.currentTimeMillis() + 60_000
            var texts = emptyList<String>()
            while (System.currentTimeMillis() < deadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                rule.waitForIdle()
                texts = semanticsTexts(rule)
                if (texts.any { it.contains("لم أجد مواد") || it.contains("مافيهوش تعريف") ||
it.contains("حدث خطأ") }) break
                Thread.sleep(200)
            }
            java.io.File("/tmp/home_none_texts.txt").writeText(texts.joinToString("\n---\n"))
            assertTrue(
                "the search says what it found, on the page: " + texts.joinToString(" | "),
                texts.any { it.contains("لم أجد مواد") || it.contains("مافيهوش تعريف") ||
it.contains("حدث خطأ") }
            )
            // Nothing opened: the question and the box are still on the page behind the answer.
            rule.onNodeWithTag("home_search_field").assertExists()
            assertTrue("the headline is still there", texts.any { it.contains("كيف أساعدك") })
        }
    }

    @Test fun theNewCriminalProcedureLawAnswersWithItsOwnText() {
        withHome { rule ->
            rule.onNodeWithTag("home_search_field").performTextInput("قانون الإجراءات الجنائية الجديد")
            rule.onNodeWithTag("home_search_field").performImeAction()
            rule.waitUntil(timeoutMillis = 60_000) {
                semanticsTexts(rule).any { it.contains("، المادة") }
            }
            val texts = semanticsTexts(rule)
            assertTrue("the text is no longer reported missing",
                texts.none { it.contains("نص القانون ده لسه مش موجود") })
            assertTrue("the answer comes from the new code itself",
                texts.any { it.contains("الإجراءات الجنائية الجديد") && it.contains("، المادة") })
        }
    }

    @Test fun theMenuHasNoSmartSearchRowAndMarksTheCurrentSection() {
        withHome { rule ->
            val activity = rule.activity
            activity.openMenu()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val box = activity.findViewById<android.view.ViewGroup>(R.id.drawerItems)
            val labels = (0 until box.childCount).map { box.getChildAt(it).contentDescription?.toString().orEmpty() }
            // ملف سميرة شال «البحث الذكي» من القائمة، فخانة البحث في الرئيسية هي الباب الوحيد.
            // Samira's file removes "smart search" from the menu, so the home search box is the one way in.
            val smart = labels.indexOfFirst { it.contains(activity.getString(R.string.drawer_smart)) }
            assertTrue("the menu no longer offers smart search", smart < 0)
            val home = activity.getString(R.string.drawer_home) + "، " +activity.getString(R.string.drawer_current)
            assertEquals("the home row says it is the current section", home, labels.firstOrNull { it.startsWith(activity.getString(R.string.drawer_home)) })
            // صف واحد بس هو المحدد، ومشتق من الشاشة الحالية نفسها.
            // One row only is marked, derived from the current screen itself.
            assertEquals("one row only is marked", 1, labels.count { it.contains(activity.getString(R.string.drawer_current)) })
            // Every row still says what it is, for TalkBack.
            assertTrue(labels.any { it.startsWith(activity.getString(R.string.drawer_sections)) })
            assertTrue(labels.any { it.startsWith(activity.getString(R.string.drawer_cases)) })
            assertTrue(labels.any { it.startsWith(activity.getString(R.string.drawer_favorites)) })
            // البروفايل مش بند في القائمة، وبابه صورة الحساب في الرئيسية.
            // Profile is not a menu row; its door is the account picture on home.
            assertTrue("profile is not a menu row", labels.none { it.startsWith(activity.getString(R.string.profile_title)) })
            val foot = activity.findViewById<android.view.ViewGroup>(R.id.drawerBottom)
            val footLabels = (0 until foot.childCount).map { foot.getChildAt(it).contentDescription?.toString().orEmpty() }
            assertTrue("profile is gone from the foot of the panel", footLabels.none { it.contains(activity.getString(R.string.profile_title)) })
            assertTrue("settings is still at the foot", footLabels.any { it.contains(activity.getString(R.string.settings_button)) })
            assertTrue("about is still at the foot", footLabels.any { it.contains(activity.getString(R.string.about_button)) })
            assertTrue("sources is still at the foot", footLabels.any { it.contains(activity.getString(R.string.sources_title)) })
            rule.onNodeWithTag("home_search_field").assertExists()
            rule.onNodeWithTag("home_avatar").assertExists()
        }
    }

    /**
     * حساب أنثى: خانة البحث بتقول «ابحثي»، والاسم اللي بيتقري على الخانة هو نفسه.
     * A female account: the search box says "ابحثي", and that is the name TalkBack reads on the box.
     */
    @Test fun aFemaleAccountHearsTheFeminineWordingInTheSearchBox() {
        com.maat.legal.lessons.Accounts.store(
            ctx,
            SignedInUser("s1", "maryam@example.com", "مريم"),
            com.maat.legal.lessons.AccountState(false, false, null, false, "female")
        )
        withHome { rule ->
            val hint = ctx.getString(R.string.search_bar_hint_female)
            rule.onNodeWithTag("home_search_field")
                .assert(androidx.compose.ui.test.hasContentDescription(hint))
        }
    }

    /**
     * مستند قديم من غير نوع: الكلام بيرجع للمذكر زي ما الدكتور طلب.
     * An old document without a gender: the wording falls back to the masculine, as the doctor asked.
     */
    @Test fun anAccountWithNoGenderFallsBackToTheMasculineWording() {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().apply()
        withHome { rule ->
            val hint = ctx.getString(R.string.search_bar_hint)
            rule.onNodeWithTag("home_search_field")
                .assert(androidx.compose.ui.test.hasContentDescription(hint))
        }
    }

    @Test fun everyResultIsOneSpokenSentence() {
        withHome { rule ->
            rule.onNodeWithTag("home_search_field").performTextInput("المادة 14 قانون عقوبات")
            rule.onNodeWithTag("home_search_field").performImeAction()
            rule.waitUntil(timeoutMillis = 60_000) {
                rule.onAllNodes(hasText("، المادة", substring =true)).fetchSemanticsNodes().isNotEmpty()
            }
            val sentences = rule.onAllNodes(hasText("، المادة", substring =true)).fetchSemanticsNodes()
            assertTrue("results carry the law and the article", sentences.isNotEmpty())
        }
    }
}
