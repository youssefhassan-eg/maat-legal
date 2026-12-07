package com.maat.legal

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import kotlin.math.abs

/**
 * المحفوظات بعد قائمة تعديلات التصميم (بند ٧): كروت الأقسام التلاتة مربعات ١:١ بعرض المحتوى
 * الكامل، وكرت متابعة القراءة فضل شريط عريض قصير ما بقاش مربع، ومحتوى كل كرت لسه موجود ومقروء.
 *
 * The saved screen after the design list (item 7): the three section cards are 1:1 squares as wide
 * as the content, the continue-reading card stays a short wide bar and does not become a square,
 * and each card's content is still there and readable.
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

    @Test fun everySectionCardIsASquareAsWideAsTheContent() {
        open()
        val first = rule.onNodeWithTag("fav_card_0").getUnclippedBoundsInRoot()
        val second = rule.onNodeWithTag("fav_card_1").getUnclippedBoundsInRoot()
        val third = rule.onNodeWithTag("fav_card_2").getUnclippedBoundsInRoot()
        val last = rule.onNodeWithTag("fav_last_read").getUnclippedBoundsInRoot()
        // كل كرت قسم مربع ١:١، والتلاتة بنفس العرض الكامل.
        // Every section card is a 1:1 square, and all three share the full width.
        assertTrue("الأول مربع", abs(first.width.value - first.height.value) <= 1f)
        assertTrue("التاني مربع", abs(second.width.value - second.height.value) <= 1f)
        assertTrue("التالت مربع", abs(third.width.value - third.height.value) <= 1f)
        assertEquals(first.width.value, second.width.value, 1f)
        assertEquals(first.width.value, third.width.value, 1f)
        assertEquals("الكرت بعرض المحتوى الكامل", last.width.value, first.width.value, 1f)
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
