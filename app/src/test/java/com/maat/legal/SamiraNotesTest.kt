package com.maat.legal

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.ai.AssistantClient
import com.maat.legal.ui.LecturePlayerActivity
import com.maat.legal.ui.QbankActivity
import com.maat.legal.util.QbankSearch
import com.maat.legal.util.SmartSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * ملاحظات سميرة (١١ ديسمبر) كاختبارات: شاشة البداية، القائمة الرئيسية، لون الذهبي، رد المساعد،
 * بنك الأسئلة بصيغة طبيعية، وأزرار المسجل.
 *
 * Samira's notes (11 December) as tests: the launch screen, the main menu, the gold, the assistant's
 * reply, the question bank asked naturally, and the recorder's buttons.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class SamiraNotesTest {

    /** المشغل على كومبوز، فمواضع الزراير بتتقري من شجرة الدلالات. */
    /** The player is on Compose, so the buttons' positions are read from the semantics tree. */
    @get:org.junit.Rule val compose = createEmptyComposeRule()

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /**
     * بينطر الشغل اللي بيرجع على الخيط الرئيسي: الساعة الوهمية بتتقدم بالمدة دي، فكل اللي مستحق فيها
     * بيتنفذ على طول وبنفس النتيجة كل مرة. النوم على الوقت الحقيقي كان بيخلّي النتيجة تتغير مع سرعة
     * الجهاز، والتست اللي بيبني على الوقت الحقيقي بيبقى رهان.
     *
     * Waits for the work that comes back on the main thread: the virtual clock advances by this
     * interval, so everything due in it runs at once and with the same result every time. Sleeping on
     * real time made the result depend on how fast the machine is, and a test built on real time is a
     * gamble.
     */
    private fun settle(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(ms))
    }

    /**
     * بينتظر شغل الخلفية اللي بيجيب فهرس بنك الأسئلة، وبعدها بينفّذ اللي رجع على الخيط الرئيسي،
     * وبعدها بيتأكد إن الشاشة قالت إنها جاهزة. المهلة هي اللي بتوقف اللف.
     *
     * Waits for the background work that brings the question index, then runs what came back on the main
     * thread, then checks the screen's own flag. The deadline ends the loop.
     */
    private fun awaitLoaded(a: com.maat.legal.ui.QbankActivity) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!a.loaded && System.currentTimeMillis() < deadline) {
            com.maat.legal.util.AppExecutors.drain(1_000)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        assertTrue("فهرس بنك الأسئلة اتقرا", a.loaded)
    }

    /** ملف من الموديول، زي اختبار نصوص الواجهة. / A file from the module, like the strings test. */
    private fun moduleFile(path: String): File =
        listOf(File(path), File("app/$path")).firstOrNull { it.exists() } ?: error("missing $path")

    /** مقاس من ملف مقاسات، بالنقط. / A size from a dimens file, in dp. */
    private fun dimen(path: String, name: String): Int {
        val text = moduleFile(path).readText()
        return Regex("<dimen name=\"$name\">(\\d+)dp</dimen>").find(text)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?: error("$name مش موجود في $path")
    }

    /** يقيس ويرسم الشاشة بمقاس، فالأماكن والتمرير بيبقوا حقيقيين. */
    /** Measures and lays the screen out at a size, so positions and scrolling are real. */
    private fun layout(a: android.app.Activity, w: Int, h: Int) {
        val decor = a.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, w, h)
    }

    /**
     * ١) شاشة التحميل: اللوجو اتصغّر. الحجم بقى 40×125 بدل 62×194، ونسبة 250:783 زي ما هي،
     * والمقاس بقى مورد بيتغيّر مع فئة الشاشة مش رقم واحد في الملف.
     * 1) The launch screen: the logo came down to 40x125 from 62x194, the 250:783 ratio stays, and
     * the size is now a resource that changes with the screen class rather than one number in the file.
     */
    @Test fun theLaunchLogoNoLongerTakesHalfTheScreen() {
        val w = dimen("src/main/res/values/dimens.xml", "splash_logo_width")
        val h = dimen("src/main/res/values/dimens.xml", "splash_logo_height")
        assertTrue("العرض اتصغّر: $w", w <= 40)
        assertTrue("والارتفاع اتصغّر: $h", h <= 125)
        assertEquals("ونسبة اللوجو زي ما هي", 250.0 / 783.0, w.toDouble() / h.toDouble(), 0.01)
        val xml = moduleFile("src/main/res/drawable/splash_background.xml").readText()
        assertTrue(
            "والمقاس جاي من المورد مش رقم مكتوب في الدراور",
            xml.contains("android:width=\"@dimen/splash_logo_width\"") &&
                xml.contains("android:height=\"@dimen/splash_logo_height\"")
        )
    }

    /**
     * ٣) القائمة الرئيسية: بنود قليلة ظاهرة، وسطر «باقي القائمة» بيفتح الباقي ويقفله.
     * 3) The main menu: a few rows show, and the "rest of the list" row opens and closes the rest.
     */
    @Test fun theMenuShowsAFewRowsAndOpensTheRest() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1500)
        a.openDrawer()
        settle(300)
        val box = a.findViewById<ViewGroup>(R.id.drawerItems)
        val toggle = box.findViewWithTag<View>(TAG_MENU_TOGGLE) ?: error("مفيش سطر «باقي القائمة»")
        assertEquals("والسطر ظاهر", View.VISIBLE, toggle.visibility)
        assertTrue(
            "والوصف المسموع بيقول كام بند مستخبي: " + toggle.contentDescription,
            toggle.contentDescription.toString().startsWith(ctx.getString(R.string.menu_more))
        )
        val hiddenBefore = (0 until box.childCount).count { box.getChildAt(it).visibility != View.VISIBLE }
        assertTrue("وفيه بنود مستخبية", hiddenBefore > 0)
        val shown = (0 until box.childCount).map { box.getChildAt(it) }.filter { it.visibility == View.VISIBLE }
            .map { it.contentDescription?.toString().orEmpty() }
        assertTrue("البنود الأساسية ظاهرة", shown.any { it.startsWith("الأقسام") })
        assertTrue("والرئيسية كمان", shown.any { it.startsWith("الرئيسية") })

        toggle.performClick()
        settle(200)
        val openBox = a.findViewById<ViewGroup>(R.id.drawerItems)
        assertEquals(
            "بعد الضغط كله ظاهر",
            0,
            (0 until openBox.childCount).count { openBox.getChildAt(it).visibility != View.VISIBLE }
        )
        val closeToggle = openBox.findViewWithTag<View>(TAG_MENU_TOGGLE) ?: error("السطر مشي بعد الفتح")
        assertTrue(
            "واسمه بقى «أقل»",
            closeToggle.contentDescription.toString().startsWith(ctx.getString(R.string.menu_less))
        )
        closeToggle.performClick()
        settle(200)
        val closedBox = a.findViewById<ViewGroup>(R.id.drawerItems)
        assertTrue(
            "والضغط التاني رجّعهم مستخبيين",
            (0 until closedBox.childCount).any { closedBox.getChildAt(it).visibility != View.VISIBLE }
        )
    }

    /**
     * ٤) القائمة بترجع لأولها: السكرول بيتصفّر لما القائمة تتقفل وتتفتح، والتوسيع بيتقفل معاها.
     * 4) The menu comes back to its top: the scroll resets when the menu closes and opens, and the
     * expansion closes with it.
     */
    @Test fun theMenuComesBackToItsTop() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1500)
        a.openDrawer()
        settle(200)
        a.menuExpanded = true
        // شاشة قصيرة (٢٠٠ نقطة) عشان القائمة تبقى أطول من المساحة والتمرير يبقى حقيقي.
        // A short screen (200dp) so the menu is taller than the space and the scroll is real.
        layout(a, 1080, 600)
        val scroll = a.findViewById<ScrollView>(R.id.drawerScroll)
        scroll.scrollTo(0, 240)
        settle(100)
        assertTrue("القائمة بتتمرر فعلًا", scroll.scrollY > 0)
        a.closeDrawer()
        a.openDrawer()
        settle(200)
        assertEquals("التمرير رجع لأوله", 0, scroll.scrollY)
        assertFalse("والتوسيع اتقفل", a.menuExpanded)
    }

    /**
     * ٥) أيقونة البحث أول عنصر في خانة بحث الأقسام.
     * 5) The search mark is the first thing in the sections search field.
     */
    @Test fun theSectionsSearchMarkComesFirst() {
        val xml = moduleFile("src/main/res/layout/fragment_search.xml").readText()
        val field = Regex("<EditText[\\s\\S]*?/>").find(xml)?.value.orEmpty()
        assertTrue("الخانة فيها أيقونة بحث", field.contains("android:drawableStart=\"@drawable/ic_search\""))
    }

    /**
     * ٧) رد المساعد مبقالوش جملة التنويه في آخره: الشاشة فوق بتقول «راجعه في الكتاب» أصلًا.
     * 7) The assistant's reply no longer ends with the disclaimer sentence: the screen already says
     * "check it in the book" above it.
     */
    @Test fun theAssistantNoLongerRepeatsTheDisclaimer() {
        assertFalse(
            "الجملة اتشالت من التعليمة: " + AssistantClient.SYSTEM,
            AssistantClient.SYSTEM.contains("الاسترشاد")
        )
        assertTrue("والتعليمة لسه بتقول إنه مساعد قانوني", AssistantClient.SYSTEM.contains("مساعد قانوني"))
    }

    /**
     * ٩) بنك الأسئلة بيفهم الصيغة الطبيعية: «تعريف» مش محتوى، ونص الكلمات كفاية، والأكتر تطابقًا
     * الأول.
     * 9) The question bank understands a natural wording: "تعريف" is not content, half the words are
     * enough, and the question that matched the most comes first.
     */
    @Test fun aQuestionAskedNaturallyStillReachesItsQuestion() {
        assertFalse(
            "«تعريف» مش كلمة محتوى",
            QbankSearch.terms("تعريف القاعدة القانونية").contains("تعريف")
        )
        val question = "ما هي شروط صحة عقد البيع؟"
        val items = listOf(
            "سؤال تاني" to SmartSearch.terms("شروط النكاح في القانون").toSet(),
            question to SmartSearch.terms(question).toSet()
        )
        val hits = QbankSearch.rank(items, "شروط عقد البيع") { it.second }
        assertEquals("سؤال واحد مطابق", 1, hits.size)
        assertEquals("وهو اللي فيه كل الكلمات", question, hits[0].first)
    }

    /** نص الكلمات كفاية، وكلمة من أربعة مش كفاية. / Half the words are enough; one of four is not. */
    @Test fun halfTheWordsMatchAndOneOfFourDoesNot() {
        val half = QbankSearch.rank(listOf("س" to setOf("شروط", "عقد")), "شروط عقد البيع الرسمي") { it.second }
        assertEquals("نص الكلمات مطابقة", 1, half.size)
        val quarter = QbankSearch.rank(listOf("س" to setOf("شروط")), "شروط عقد البيع الرسمي") { it.second }
        assertEquals("كلمة من أربعة مش مطابقة", 0, quarter.size)
    }

    /**
     * ٩) والصيغة اللي ملهاش سؤال خالص: الشاشة بتعرض سطر بيفتح البحث في المواد بنفس السؤال.
     * 9) A wording with no question at all: the screen offers the article search with the same question.
     */
    @Test fun aNaturalQuestionWithNoQuestionOffersTheArticleSearch() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val a = Robolectric.buildActivity(QbankActivity::class.java).setup().get()
        // فهرس بنك الأسئلة بيتقرا على خيط تاني، فبنستنى شغله يخلص وبننفّذ اللي رجع على الخيط الرئيسي
        // في كل لفّة. compose.waitUntil مابيدوّرش الخيط الرئيسي، والـloaded بتتحط في بلوك راجع عليه.
        // The question index is read on another thread, so each round waits for that work and runs what
        // came back on the main thread. compose.waitUntil does not turn the main looper, and `loaded` is
        // set in a block that comes back to it.
        awaitLoaded(a)
        assertTrue("فهرس بنك الأسئلة اتقرا", a.loaded)
        a.actions.onQueryChange("تعريف القاعدة القانونية")
        assertEquals("سطر واحد", 1, a.rows.size)
        assertTrue("بيفتح البحث في المواد", a.rows[0].searchInstead)
        assertTrue("وشايل السؤال زي ما اتكتب", a.rows[0].question.contains("تعريف القاعدة القانونية"))
    }

    /**
     * ١٠) المسجل: الشمال بيرجّع واليمين بيقدّم.
     * 10) The recorder: the left button goes back and the right one goes forward.
     */
    @Test fun theRecorderPutsBackOnTheLeft() {
        val a = Robolectric.buildActivity(LecturePlayerActivity::class.java, Intent(ctx, LecturePlayerActivity::class.java)).setup().get()
        settle(200)
        layout(a, 1080, 2400)
        val back = compose.onNodeWithTag("player_back10").fetchSemanticsNode().boundsInRoot.left
        val forward = compose.onNodeWithTag("player_forward10").fetchSemanticsNode().boundsInRoot.left
        assertTrue(
            "الرجوع على الشمال (back=" + back + ", forward=" + forward + ")",
            back < forward
        )
    }

    /**
     * ١١) الذهبي في الثيم الكحلي بقى ذهبي فعلي: #D4AF37 و#E6C464، مش بني زي #C99A2E.
     * 11) The gold in the navy theme is a real gold: #D4AF37 and #E6C464, not the brown #C99A2E.
     */
    @Test fun theNavyThemeGoldIsGold() {
        val navy = android.view.ContextThemeWrapper(ctx, R.style.Theme_Maat_NavyDark)
        val ta = navy.obtainStyledAttributes(intArrayOf(R.attr.maatAccent, R.attr.maatAccent2))
        try {
            assertEquals("ذهبي الأزرار", 0xFFD4AF37.toInt(), ta.getColor(0, 0))
            assertEquals("والذهبي الأفتح", 0xFFE6C464.toInt(), ta.getColor(1, 0))
        } finally {
            ta.recycle()
        }
    }
}
