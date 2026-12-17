package com.maat.legal

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.compose.ConstitutionRow
import com.maat.legal.ui.compose.ConstitutionRowStatus
import com.maat.legal.ui.compose.ForeignLawActions
import com.maat.legal.ui.compose.ForeignLawScreen
import com.maat.legal.ui.compose.ForeignLawUiState
import com.maat.legal.ui.compose.MaatTheme
import com.maat.legal.ui.compose.UsConstitutionActions
import com.maat.legal.ui.compose.UsConstitutionScreen
import com.maat.legal.ui.compose.UsConstitutionUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * قسم القانون الأجنبي: بيظهر في التنقل، والتنبيه إن النصوص إنجليزي والبحث برقم المادة أو بالاسم
 * الإنجليزي ظاهر على الشاشة، والولاية اللي مش متحمّلة بتطلب تحميل واللي متحمّلة بتفتح.
 *
 * The foreign-law section: it shows in the navigation, the notice that the texts are English and
 * search works by article number or English name is on the screen, and a state that is not
 * downloaded asks for a download while one that is opens.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class ForeignLawSectionTest {

    @get:Rule val rule = createComposeRule()

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun sectionState() = ForeignLawUiState(
        intro = ctx.getString(R.string.foreign_intro),
        noticeTitle = ctx.getString(R.string.foreign_notice_title),
        notice = ctx.getString(R.string.foreign_notice),
        countriesTitle = ctx.getString(R.string.foreign_countries_title),
        countryName = ctx.getString(R.string.foreign_us_name),
        countryDesc = ctx.getString(R.string.foreign_us_desc),
        countryOpenDesc = ctx.getString(R.string.foreign_us_open)
    )

    @Test fun theSectionIsInTheNavigation() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        ShadowLooper.idleMainLooper()
        a.openDrawer()
        ShadowLooper.idleMainLooper()
        val box = a.findViewById<ViewGroup>(R.id.drawerItems) ?: error("مفيش قائمة")
        val title = ctx.getString(R.string.foreign_title)
        val row = (0 until box.childCount).map { box.getChildAt(it) }
            .firstOrNull { it.contentDescription?.toString().orEmpty().startsWith(title) }
            ?: error("القسم مش في التنقل: " + title)
        assertTrue("البند مستخبي على الموبايل", row.visibility == View.VISIBLE)
        assertTrue("البند مالوش ضغطة", row.hasOnClickListeners())
    }

    @Test fun theNoticeAboutEnglishTextAndSearchIsOnTheScreen() {
        rule.setContent {
            MaatTheme {
                ForeignLawScreen(sectionState(), object : ForeignLawActions {
                    override fun onOpenCountry() {}
                })
            }
        }
        rule.onNodeWithText(ctx.getString(R.string.foreign_notice)).assertIsDisplayed()
        // النص بيقول الحاجتين: إنجليزي، وبرقم المادة أو الاسم الإنجليزي.
        val notice = ctx.getString(R.string.foreign_notice)
        assertTrue(notice.contains("إنجليزي"))
        assertTrue(notice.contains("Article 5"))
        rule.onNodeWithTag("foreign_country_us").assertIsDisplayed()
    }

    @Test fun aStateBeforeTheDownloadAsksForOneAndAfterItOpens() {
        val state = UsConstitutionUiState(
            intro = ctx.getString(R.string.foreign_us_intro),
            noticeTitle = ctx.getString(R.string.foreign_notice_title),
            notice = ctx.getString(R.string.foreign_notice),
            federalTitle = ctx.getString(R.string.foreign_federal_title),
            statesTitle = ctx.getString(R.string.foreign_states_title)
        )
        state.rows = listOf(
            ConstitutionRow("US", "The Constitution of the United States", "", 51659, ConstitutionRowStatus.BUNDLED),
            ConstitutionRow("AL", "Alabama (AL)", "", 801827, ConstitutionRowStatus.NOT_DOWNLOADED),
            ConstitutionRow("AK", "Alaska (AK)", "", 117468, ConstitutionRowStatus.READY)
        )
        rule.setContent {
            MaatTheme {
                UsConstitutionScreen(state, object : UsConstitutionActions {
                    override fun onRow(row: ConstitutionRow) {}
                })
            }
        }
        val before = spoken("foreign_row_AL")
        assertTrue("الولاية قبل التحميل لازم تطلب تحميل: " + before, before.contains(ctx.getString(R.string.foreign_download)))
        val after = spoken("foreign_row_AK")
        assertTrue("بعد التحميل لازم تفتح: " + after, after.contains(ctx.getString(R.string.foreign_open)))
        // اللي مش مذكور تاريخه بيقول كده بالنص، مش بتاريخ مخترع.
        assertTrue(before.contains(ctx.getString(R.string.foreign_amended_unknown)))
    }

    private fun spoken(tag: String): String =
        rule.onNodeWithTag(tag).fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)
            ?.joinToString(" ")
            .orEmpty()
}
