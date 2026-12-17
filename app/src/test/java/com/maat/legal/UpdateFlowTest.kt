package com.maat.legal

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.compose.MaatTheme
import com.maat.legal.ui.compose.UpdateActions
import com.maat.legal.ui.compose.UpdateScreen
import com.maat.legal.ui.compose.UpdateTags
import com.maat.legal.ui.compose.UpdateUi
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.UpdateChecker
import com.maat.legal.update.UpdateProgress
import com.maat.legal.update.UpdateText
import com.maat.legal.update.displayVersionOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * مسار التحديث: الكلام اللي بيتقال للمستخدم، وإعلان العدّاد على خطوات، وسؤال التثبيت اللي بيظهر بعد
 * اكتمال التنزيل بس.
 *
 * The update path: the words said to the user, the counter announced on steps, and the install
 * question that only appears once the download is complete.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class UpdateFlowTest {

    @get:Rule val rule = createComposeRule()

    private val ctx: Context = ApplicationProvider.getApplicationContext<Context>()

    // ------------------------------------------------------------ الكلام / the words

    /** إصدار رقم بنائه ٤٩ ورقم نسخته ١.٢: اللي بيتقال للمستخدم هو ١.٢ بس. */
    private fun named() = ReleaseInfo(49, "v49", "https://example.invalid/maat.apk", "", 1L, displayVersion = "1.2")

    /** إصدار مش ناشر اسم نسخة: بيتوصف من غير أي رقم خالص. */
    private fun unnamed() = ReleaseInfo(49, "v49", "https://example.invalid/maat.apk", "", 1L)

    @Test fun noBuildNumberAnywhereInTheUpdatePath() {
        val info = named()
        val texts = listOf(
            UpdateText.version(info),
            UpdateText.versionLine(ctx, info),
            UpdateText.available(ctx, info),
            UpdateText.downloadLabel(ctx, info),
            UpdateText.question(ctx, info),
            UpdateText.downloading(ctx, 40),
            UpdateText.percent(ctx, 40),
            UpdateText.progressDescription(ctx, 40),
            UpdateText.downloaded(ctx, info.displayVersion),
            UpdateText.installLabel(ctx, info.displayVersion)
        )
        for (t in texts) {
            assertFalse("رقم البناء ظهر في: $t", t.contains("49") || t.contains("٤٩"))
        }
        // ورقم النسخة اللي ناشرها صاحب التطبيق بيتقال.
        assertTrue(
            UpdateText.available(ctx, info),
            UpdateText.available(ctx, info).contains("1.2") || UpdateText.available(ctx, info).contains("١.٢")
        )
        // والإصدار اللي مش ناشر اسم نسخة بيتوصف من غير رقم، مش برقم بناء.
        assertEquals("", UpdateText.version(unnamed()))
        for (t in listOf(
            UpdateText.available(ctx, unnamed()),
            UpdateText.downloadLabel(ctx, unnamed()),
            UpdateText.question(ctx, unnamed()),
            UpdateText.downloaded(ctx, ""),
            UpdateText.installLabel(ctx, "")
        )) {
            assertFalse("رقم البناء ظهر في: $t", t.contains("49") || t.contains("٤٩"))
        }
    }

    @Test fun theVersionNameComesFromTheReleaseNameNotTheBuildTag() {
        assertEquals("1.1.1", displayVersionOf("ماعت 1.1.1 · Maat 1.1.1", "v48"))
        assertEquals("1.0", displayVersionOf("1.0", "v43"))
        // تاج زي «v1.2» هو نفسه رقم نسخة، فبيتنفع بديل؛ تاج زي «v48» رقم بناء ومابيتقالش.
        assertEquals("1.2", displayVersionOf("", "v1.2"))
        assertEquals("", displayVersionOf("", "v48"))
        val parsed = UpdateChecker.parse(
            """{"tag_name":"v49","name":"ماعت 1.2 · Maat 1.2","body":"","assets":[{"name":"app-universal-release.apk","browser_download_url":"https://example.invalid/a.apk","size":1}]}"""
        )
        assertEquals("1.2", parsed!!.displayVersion)
        assertEquals(49, parsed.versionCode)
    }

    // ------------------------------------------------------------ العدّاد / the counter

    @Test fun theReaderHearsStepsNotEveryPercent() {
        assertNull("٣٪ مش خطوة", UpdateProgress.milestone(3, 0))
        assertEquals(10, UpdateProgress.milestone(10, 0))
        assertNull("١٢٪ جوه نفس الخطوة", UpdateProgress.milestone(12, 10))
        assertEquals(20, UpdateProgress.milestone(29, 10))
        assertNull(UpdateProgress.milestone(30, 30))
        assertEquals(100, UpdateProgress.milestone(100, 90))
    }

    // ------------------------------------------------------------ الشاشة / the screen

    private var ui by mutableStateOf(downloading(percent = 12, step = 10))
    private var installYes = 0
    private var installNo = 0
    private var retries = 0

    private val actions = object : UpdateActions {
        override fun onRetry() { retries++ }
        override fun onOpenPermission() {}
        override fun onInstallYes() { installYes++ }
        override fun onInstallNo() { installNo++ }
    }

    private fun downloading(percent: Int, step: Int): UpdateUi = UpdateUi(
        heading = "تنزيل التحديث",
        versionText = "النسخة ١.٢",
        statusText = UpdateText.downloading(ctx, step),
        percent = percent,
        percentText = UpdateText.percent(ctx, percent),
        progressDescription = UpdateText.progressDescription(ctx, percent),
        installQuestion = null,
        explainer = null,
        explainerAction = null,
        error = null,
        retryLabel = null
    )

    private fun ready(): UpdateUi = UpdateUi(
        heading = "تنزيل التحديث",
        versionText = "النسخة ١.٢",
        statusText = UpdateText.downloaded(ctx, "1.2"),
        percent = null,
        percentText = "",
        progressDescription = "",
        installQuestion = ctx.getString(R.string.update_install_question),
        explainer = null,
        explainerAction = null,
        error = null,
        retryLabel = null
    )

    private fun render() {
        rule.setContent { MaatTheme { UpdateScreen(ui, actions) } }
    }

    @Test fun theCounterMovesWithEveryPercentAndTheStatusAnnouncesTheStep() {
        ui = downloading(percent = 12, step = 10)
        render()
        // الحالة بتقول ١٠ — الخطوة اللي اتعلنت — والعدّاد الظاهر بيقول ١٢.
        rule.onNodeWithTag(UpdateTags.STATUS).assertTextEquals(UpdateText.downloading(ctx, 10))
        rule.onNodeWithTag(UpdateTags.COUNTER).assertTextEquals(UpdateText.percent(ctx, 12))
        rule.onNodeWithTag(UpdateTags.STATUS)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        rule.onNodeWithTag(UpdateTags.PROGRESS)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        // مفيش إعلان مع كل نسبة: جملة ١٢ مابتتقالش.
        rule.onNodeWithText(UpdateText.downloading(ctx, 12)).assertDoesNotExist()
    }

    @Test fun theInstallQuestionComesOnlyAfterTheDownloadCompletes() {
        ui = downloading(percent = 100, step = 100)
        render()
        rule.onNodeWithText(ctx.getString(R.string.update_install_question)).assertDoesNotExist()
        rule.onNodeWithTag(UpdateTags.INSTALL_YES).assertDoesNotExist()
        // التنزيل خلص: السؤال و«نعم» و«لا».
        ui = ready()
        rule.waitForIdle()
        rule.onNodeWithText(ctx.getString(R.string.update_install_question)).assertExists()
        rule.onNodeWithTag(UpdateTags.INSTALL_YES).performClick()
        rule.onNodeWithTag(UpdateTags.INSTALL_NO).performClick()
        assertEquals(1, installYes)
        assertEquals(1, installNo)
    }

    @Test fun theInstallQuestionNeverPointsAtTheSettingsScreen() {
        ui = ready()
        render()
        // «لا» مابتدلّش على الإعدادات: السؤال والزرار مابيذكروش الشاشة دي خالص.
        // "No" points nowhere near the settings: the question and its answer never mention it.
        rule.onNodeWithText("الإعدادات", substring = true).assertDoesNotExist()
        rule.onNodeWithTag(UpdateTags.INSTALL_NO).performClick()
        assertEquals(1, installNo)
    }

    @Test fun thePermissionIsExplainedInWordsBeforeTheSystemSettingOpens() {
        ui = ready().copy(
            installQuestion = null,
            explainer = ctx.getString(R.string.update_permission_explainer),
            explainerAction = ctx.getString(R.string.update_open_permission)
        )
        render()
        rule.onNodeWithText(ctx.getString(R.string.update_permission_explainer)).assertExists()
        rule.onNodeWithTag(UpdateTags.EXPLAINER_ACTION).assertExists()
        // والسؤال مابيظهرش قبل ما الإذن يتفعّل.
        rule.onNodeWithText(ctx.getString(R.string.update_install_question)).assertDoesNotExist()
    }

    @Test fun aFailedDownloadSaysWhyAndOffersRetry() {
        ui = UpdateUi(
            heading = "تنزيل التحديث",
            versionText = "",
            statusText = "",
            percent = null,
            percentText = "",
            progressDescription = "",
            installQuestion = null,
            explainer = null,
            explainerAction = null,
            error = "تعذر تنزيل التحديث (HTTP 404)",
            retryLabel = ctx.getString(R.string.update_retry)
        )
        render()
        rule.onNodeWithText("تعذر تنزيل التحديث (HTTP 404)").assertExists()
        rule.onNodeWithTag(UpdateTags.RETRY).performClick()
        assertEquals(1, retries)
    }
}
