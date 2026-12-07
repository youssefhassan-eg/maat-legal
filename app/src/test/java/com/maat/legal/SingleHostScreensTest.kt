package com.maat.legal

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * كل شاشة بقت على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد، مش فيوز فوق فيوز
 * فوق كومبوز. الاختبار بيتأكد من تلات حاجات لكل شاشة: ComposeView واحدة، مفيش غلاف فيوز ولا
 * شريط فيوز، والشريط لسه بيروح لقارئ الشاشة بنفس أوصافه.
 *
 * Every screen is on one Compose host: backdrop, bar and content in a single composition, not Views
 * over Views over Compose. For each screen this checks three things: one ComposeView, no View shell
 * and no View bar, and the bar still reaches the screen reader with the same descriptions.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class SingleHostScreensTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** كل اختبار بيفتح شاشته، فالطقم بيتحط بالإيد حوالين جسم الاختبار. */
    /** Each test opens its own screen, so the rule is applied by hand around the body. */
    private inline fun <reified A : androidx.activity.ComponentActivity> withScreen(crossinline body: (AndroidComposeTestRule<ActivityScenarioRule<A>, A>) -> Unit) {
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        val scenarioRule = ActivityScenarioRule<A>(Intent(ctx, A::class.java))
        val rule = AndroidComposeTestRule(scenarioRule) { r ->
            var a: A? = null
            repeat(50) {
                if (a == null) {
                    try { r.scenario.onActivity { a = it } } catch (e: Throwable) { }
                    if (a == null) org.robolectric.shadows.ShadowLooper.idleMainLooper()
                }
            }
            a ?: error("the screen did not start")
        }
        try {
            rule.apply(object : Statement() {
                override fun evaluate() = body(rule)
            }, Description.EMPTY).evaluate()
        } finally {
            try { scenarioRule.scenario.close() } catch (e: Throwable) { }
        }
    }

    private fun countComposeViews(v: View): Int {
        var n = if (v is ComposeView) 1 else 0
        if (v is ViewGroup) for (i in 0 until v.childCount) n += countComposeViews(v.getChildAt(i))
        return n
    }

    /**
     * مضيف واحد، وغلاف الفيوز خلص، والشريط لسه بوصفه الصوتي.
     * One host, the View shell is gone, and the bar still carries its spoken description.
     */
    private fun <A : androidx.activity.ComponentActivity> assertOneHost(rule: AndroidComposeTestRule<ActivityScenarioRule<A>, A>) {
        val a = rule.activity
        assertEquals("one Compose host on ${a.javaClass.simpleName}", 1, countComposeViews(a.window.decorView))
        assertNull("no View shell on ${a.javaClass.simpleName}", a.findViewById<View>(R.id.screenRoot))
        assertNull("no View bar on ${a.javaClass.simpleName}", a.findViewById<View>(R.id.topTitle))
        rule.onNodeWithContentDescription(ctx.getString(R.string.back_desc)).assertExists()
        rule.onNodeWithContentDescription(ctx.getString(R.string.menu_desc)).assertExists()
        val title = a.title?.toString().orEmpty()
        assertTrue(
            "the title $title is still read on ${a.javaClass.simpleName}",
            rule.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test fun aboutIsOnOneHost() = withScreen<com.maat.legal.ui.AboutActivity> { rule -> assertOneHost(rule) }

    @Test fun sourcesIsOnOneHost() = withScreen<com.maat.legal.ui.SourcesActivity> { rule -> assertOneHost(rule) }

    @Test fun notificationsIsOnOneHost() = withScreen<com.maat.legal.ui.NotificationsActivity> { rule -> assertOneHost(rule) }

    @Test fun contactsIsOnOneHost() = withScreen<com.maat.legal.ui.ContactsActivity> { rule -> assertOneHost(rule) }

    @Test fun accessCodeIsOnOneHost() = withScreen<com.maat.legal.ui.AccessCodeActivity> { rule -> assertOneHost(rule) }

    @Test fun messagesIsOnOneHost() = withScreen<com.maat.legal.ui.MessagesActivity> { rule -> assertOneHost(rule) }

    @Test fun qbankIsOnOneHost() = withScreen<com.maat.legal.ui.QbankActivity> { rule -> assertOneHost(rule) }

    @Test fun lecturesIsOnOneHost() = withScreen<com.maat.legal.ui.LecturesActivity> { rule -> assertOneHost(rule) }

    @Test fun whatToDoIsOnOneHost() = withScreen<com.maat.legal.ui.WhatToDoActivity> { rule -> assertOneHost(rule) }

    @Test fun assignmentsIsOnOneHost() = withScreen<com.maat.legal.ui.AssignmentsActivity> { rule -> assertOneHost(rule) }

    /** شاشة الإدارة بتفتح لدور الأدمن، فالدور بيتحط قبل ما الشاشة تفتح. */
    /** The admin screen opens for the admin role, so the role is set before the screen opens. */
    @Test fun adminIsOnOneHost() {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
        withScreen<com.maat.legal.ui.AdminActivity> { rule -> assertOneHost(rule) }
    }
}
