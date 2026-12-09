package com.maat.legal

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The About screen after its move to Compose: same sections, same version line, headings
 * still spoken as headings. Runs on Robolectric with native graphics.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AboutScreenTest {
    @get:Rule val rule = createAndroidComposeRule<com.maat.legal.ui.AboutActivity>()

    @Test fun showsEverySectionAndTheBuildVersion() {
        // عنوان الشاشة مش في القايمة دي عن قصد: بقى في الشريط العلوي، وبنختبره تحت لوحده
        // إنه بيظهر مرة واحدة بس.
        // The screen title is deliberately not in this list: it lives in the top bar now, and it is
        // checked below on its own, that it shows exactly once.
        val texts = listOf(
            R.string.about_app_tagline,
            R.string.about_what_h, R.string.about_idea_h, R.string.about_who_h,
            R.string.about_access_h, R.string.about_story_h,
            R.string.about_content_h, R.string.about_rulings_h
        ).map { rule.activity.getString(it) }
        // Exists, not displayed: sections below the fold are still in the semantics tree,
        // and that tree is what TalkBack reads.
        for (t in texts) rule.onNodeWithText(t).assertExists()
        // العنوان في الشريط العلوي مرة واحدة، مش في الشريط وفي المحتوى.
        // The title in the top bar, once — not in the bar and again in the content.
        rule.onAllNodesWithText(rule.activity.getString(R.string.about_screen_title)).assertCountEquals(1)
        val version = rule.activity.getString(
            R.string.about_version_b, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toString()
        )
        // سطر الإصدار بيظهر مرة واحدة بس، تحت العالمة زي ما في الملف. قبل كده كان بيظهر مرتين:
        // مرة تحت العالمة ومرة تحت عنوان «النسخة» اللي فضل من الشاشة القديمة.
        // The version line appears exactly once, under the logo as the design file has it. It used
        // to appear twice: once under the logo and once under the old screen's «النسخة» heading.
        rule.onAllNodesWithText(version).assertCountEquals(1)
        // العالمة بقت في لوحة فوق، وسطر اسم التطبيق اتشال (بقى في الشاشة الافتتاحية وفي الوصف الصوتي للعالمة).
        // The logo now sits in a panel above, and the app-name line is gone (it lives on the splash
        // screen and in the logo's spoken description).
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.about_logo_desc)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.about_app_name)).assertDoesNotExist()
        // السطر الحرفي لمصدر الأحكام والرابط بتاعه، والاتنين بيتقروا كنص.
        // The exact rulings-source line and its link, both read as text.
        rule.onNodeWithText(rule.activity.getString(R.string.rulings_source_line)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.rulings_source_line_2)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.rulings_scc_url)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.rulings_site_url)).assertExists()
    }
}
