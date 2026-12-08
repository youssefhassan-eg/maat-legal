package com.maat.legal

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.compose.FavCard
import com.maat.legal.ui.compose.FavItem
import com.maat.legal.ui.compose.FavoritesScreen
import com.maat.legal.ui.compose.MaatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * المحفوظات بعد قائمة تعديلات التصميم (بند ٧ وجولة سميرة التانية): كروت الأقسام التلاتة بعرض
 * المحتوى الكامل وارتفاع بين ١٦٨ و٢٢٠، فبيبان أكتر من كرت على الشاشة، وكرت متابعة القراءة فضل
 * شريط عريض قصير، ومحتوى كل كرت لسه موجود ومقروء.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FavoritesScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun open() {
        rule.setContent {
            MaatTheme {
                FavoritesScreen(
                    lastRead = "مادة القراءة الأخيرة",
                    onLastRead = {},
                    cards = listOf(
                        FavCard(
                            title = "المواد المفضلة",
                            helper = "بتتضاف من زر الحفظ في المادة",
                            icon = R.drawable.ic_bookmark,
                            count = 2,
                            empty = "لا يوجد شيء بعد",
                            items = listOf(FavItem("مادة أولى", "قانون", {}), FavItem("مادة تانية", "قانون", {}))
                        ),
                        FavCard(
                            title = "ملاحظاتي",
                            helper = "بتتكتب من شاشة المادة",
                            icon = R.drawable.ic_note,
                            count = 1,
                            empty = "لا يوجد شيء بعد",
                            tiles = true,
                            items = listOf(FavItem("ملاحظة", "", {}))
                        ),
                        FavCard(
                            title = "المذكرات المحفوظة",
                            helper = "بتتحفظ من شاشة المذكرة",
                            icon = R.drawable.ic_file,
                            count = 1,
                            empty = "لا يوجد شيء بعد",
                            items = listOf(FavItem("مذكرة", "", {}))
                        )
                    )
                )
            }
        }
    }

    @Test fun everySectionCardTakesTheFullWidthAtASensibleHeight() {
        open()
        val first = rule.onNodeWithTag("fav_card_0").getUnclippedBoundsInRoot()
        val second = rule.onNodeWithTag("fav_card_1").getUnclippedBoundsInRoot()
        val third = rule.onNodeWithTag("fav_card_2").getUnclippedBoundsInRoot()
        val last = rule.onNodeWithTag("fav_last_read").getUnclippedBoundsInRoot()
        val screen = rule.onRoot().getUnclippedBoundsInRoot().height.value
        // التلاتة بنفس العرض الكامل، وارتفاع كل واحد بين ١٦٨ و٢٢٠، والارتفاع ده أصغر من العرض
        // بكتير فما بقتش مربعات.
        // All three share the full width, each one's height is between 168 and 220, and that height
        // is well under the width, so they are not squares any more.
        assertEquals(first.width.value, second.width.value, 1f)
        assertEquals(first.width.value, third.width.value, 1f)
        assertEquals("الكرت بعرض المحتوى الكامل", last.width.value, first.width.value, 1f)
        listOf(first, second, third).forEach {
            assertTrue("الارتفاع مش أقل من ١٦٨", it.height.value >= 168f - 1f)
            assertTrue("الارتفاع مش أكتر من ٢٢٠", it.height.value <= 220f + 1f)
            assertTrue("الكرت مش مربع", it.height.value < it.width.value - 20f)
        }
        // كرتين على الأقل بيدخلوا الشاشة مع المسافة اللي بينهم.
        // At least two cards fit on the screen together with the gap between them.
        assertTrue(
            "كرتين بيدخلوا الشاشة",
            first.height.value + 12f + second.height.value <= screen
        )
        // وكرت متابعة القراءة فضل شريط عريض قصير، ما بقاش مربع.
        // The continue-reading card stays a short wide bar and did not become a square.
        assertTrue("متابعة القراءة مش مربع", last.height.value < last.width.value - 20f)
    }

    @Test fun everyItemInsideTheSquaresIsStillThere() {
        open()
        // المحتوى اللي مش بيسع جوه المربع بيتحرك لجوه، فمفيش عنصر اتشال من الشجرة.
        // Content that does not fit inside the square scrolls inside it, so no item left the tree.
        rule.onNodeWithText("مادة أولى").assertExists()
        rule.onNodeWithText("مادة تانية").assertExists()
        rule.onNodeWithText("ملاحظة").assertExists()
        rule.onNodeWithText("مذكرة").assertExists()
        rule.onNodeWithText("المواد المفضلة").assertExists()
        rule.onNodeWithText("المذكرات المحفوظة").assertExists()
    }
}
