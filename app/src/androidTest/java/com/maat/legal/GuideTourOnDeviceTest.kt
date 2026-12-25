package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * الجولة على تثبيت جديد: بتفتح لوحدها فوق الرئيسية، وزر التخطي له اسم مقروء، والضغط عليه بيرجّع للرئيسية.
 *
 * ده التست الوحيد اللي من غير [GuideSeenRule] المتعمد: باقي التستات بتسجّل إن الجولة اتشافت عشان تقيس
 * الشاشة اللي بعدها، وده بيثبت إن الجولة نفسها شغالة.
 *
 * The tour on a fresh install: it opens by itself over home, its skip button has a spoken name, and
 * pressing it comes back to home.
 *
 * This is the one test that deliberately leaves [GuideSeenRule] out: the other tests record the tour
 * as seen so they can measure the screen after it, and this one proves the tour itself works.
 */
@RunWith(AndroidJUnit4::class)
class GuideTourOnDeviceTest {

    private val rule = createAndroidComposeRule<MainActivity>()

    // بالعكس: الجولة لسه ما اتشافتش، فالمفروض تفتح لوحدها بعد ما الرئيسية تتركّب.
    // The other way round: the tour has not been seen yet, so it must open by itself after home is
    // composed.
    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(GuideSeenRule(seen = false)).around(rule)

    @Test
    fun theTourOpensOnAFreshInstallAndItsSkipButtonLeadsHome() {
        val skip = rule.onNodeWithTag("guide_skip")
        skip.assertExists()
        // الاسم المسموع بيتقارن بمورد النص نفسه، مش بنص مكتوب في التست.
        // The spoken name is compared with the string resource itself, not with a literal in the test.
        val label = ApplicationProvider.getApplicationContext<Context>().getString(R.string.guide_common_skip)
        assertTrue("زر التخطي مالوش اسم مقروء / the skip control has no spoken name", label.isNotBlank())
        skip.assertTextEquals(label)
        skip.performClick()
        // بعد التخطي الرئيسية هي اللي بتفضل: خانة البحث بتظهر.
        // After skipping, home is what stays: the search box shows up.
        rule.waitUntil(timeoutMillis = 30_000) {
            rule.onAllNodesWithTag("home_search_field").fetchSemanticsNodes().isNotEmpty()
        }
    }
}
