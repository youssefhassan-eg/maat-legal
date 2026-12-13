package com.maat.legal

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.calls.MicGuard
import com.maat.legal.data.ArticleRows
import com.maat.legal.data.Governorates
import com.maat.legal.data.UserSettings
import com.maat.legal.lessons.LessonGate
import com.maat.legal.lessons.VerifyResend
import com.maat.legal.lessons.WhatToDoRepository
import com.maat.legal.ui.AdminErrors
import com.maat.legal.ui.ExternalLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * بنود مراجعة ١٠ ديسمبر ٢٠٢٦، كل بند باختبار بيمنع رجوعه.
 *
 * كل اختبار هنا بيفشل على الشجرة اللي قبل الإصلاح وبينجح على اللي بعده، إلا اللي مكتوب عليه إنه
 * بيحرس سلوك كان شغال بالفعل.
 *
 * The review items of 10 December 2026, one test each, so none of them can come back.
 *
 * Every test here fails on the tree before the fix and passes on the tree after it, except where it
 * says it guards behaviour that already worked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReviewFixesTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** جذر المستودع: الاختبار بيشتغل من مجلد الموديول، فبندور فوق لحد `settings.gradle.kts`. */
    private fun repoRoot(): File {
        var dir: File? = File(".").absoluteFile
        var depth = 0
        while (dir != null && depth < 6) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
            depth++
        }
        return File(".").absoluteFile
    }

    // ------------------------------------------------ VerifyResend: clock and overflow

    @Test fun aClockThatMovedBackwardsDoesNotLockTheResendButton() {
        // الساعة رجعت ساعة كاملة لورا: الفرق سالب، والزرار لازم يبقى مفتوح مش مقفول لساعات.
        // The clock moved a full hour back: the difference is negative, and the button has to be
        // open, not locked for hours.
        VerifyResend.noteSent(ctx, 1_700_000_000_000L)
        assertEquals(0, VerifyResend.secondsToWait(ctx, 1_699_996_400_000L))
    }

    @Test fun aHugeForwardJumpDoesNotOverflowTheWait() {
        VerifyResend.noteSent(ctx, 1L)
        assertEquals(0, VerifyResend.secondsToWait(ctx, Long.MAX_VALUE))
    }

    @Test fun noRecordedSendMeansNoWait() {
        VerifyResend.noteSent(ctx, 0L)
        assertEquals(0, VerifyResend.secondsToWait(ctx))
    }

    @Test fun theWaitCountsDownFromSixtyAndStopsAtZero() {
        val now = 1_700_000_000_000L
        VerifyResend.noteSent(ctx, now)
        assertEquals(60, VerifyResend.secondsToWait(ctx, now))
        assertEquals(40, VerifyResend.secondsToWait(ctx, now + 20_000L))
        assertEquals(1, VerifyResend.secondsToWait(ctx, now + 59_000L))
        assertEquals(0, VerifyResend.secondsToWait(ctx, now + 60_000L))
        assertEquals(0, VerifyResend.secondsToWait(ctx, now + 600_000L))
    }

    // ------------------------------------------------ AdminErrors: the locale of uppercase()

    @Test fun aSmallLetterRefusalIsStillReadInATurkishLocale() {
        // في التركية `i` الكبيرة `İ`، فالمقارنة بالنص الكبير كانت بتفشل والرفض بيعدّي كأنه خطأ تاني.
        // In Turkish a small `i` upper-cases to `İ`, so the comparison against the capital form
        // failed and the refusal passed as an unrelated failure.
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertTrue(AdminErrors.refused("permission_denied"))
            assertTrue(AdminErrors.refused("PERMISSION_DENIED"))
            assertFalse(AdminErrors.refused("unavailable"))
        } finally {
            Locale.setDefault(saved)
        }
    }

    // ------------------------------------------------ ArticleRows: columns by name, NULL safe

    private fun articleTable(): SQLiteDatabase {
        val db = SQLiteDatabase.create(null)
        db.execSQL(
            "CREATE TABLE t (id INTEGER, law_id TEXT, law_title TEXT, article_number TEXT, " +
                "chapter TEXT, text TEXT, sort_order INTEGER, marker TEXT, note TEXT, " +
                "amendment_text TEXT, status_line TEXT, status_warn INTEGER, source_official INTEGER, " +
                "verification TEXT, last_verified_at TEXT, amend_history TEXT, source_url TEXT, " +
                "in_force INTEGER)"
        )
        // الصف فيه أعمدة فاضية بالقصد: قيم NULL في SQL مكانش ليها حق ترمي NullPointerException.
        // The row leaves columns NULL on purpose: a NULL in SQL must not throw a NullPointerException.
        db.execSQL(
            "INSERT INTO t VALUES (7, 'civil', NULL, '53', NULL, 'نص المادة', 0, NULL, NULL, NULL, " +
                "'ساري', 1, 1, NULL, NULL, NULL, NULL, 1)"
        )
        return db
    }

    private val selectAll = "SELECT id, law_id, law_title, article_number, chapter, text, sort_order, " +
        "marker, note, amendment_text, status_line, status_warn, source_official, verification, " +
        "last_verified_at, amend_history, source_url, in_force FROM t"

    @Test fun aNullColumnReadsAsEmptyInsteadOfCrashing() {
        val rows = ArticleRows.map(articleTable().rawQuery(selectAll, null))
        assertEquals(1, rows.size)
        val a = rows[0]
        assertEquals(7L, a.id)
        assertEquals("civil", a.lawId)
        assertEquals("", a.lawTitle)
        assertEquals("", a.chapter)
        assertEquals("نص المادة", a.text)
        assertEquals("", a.marker)
        assertEquals("", a.note)
        assertEquals("", a.amendmentText)
        assertEquals("", a.lawVerification)
        assertEquals("", a.lastVerifiedAt)
        assertEquals("", a.amendmentHistory)
        assertEquals("", a.lawSourceUrl)
        // status_warn = 1، فالنص بيتعرض؛ ولو كان صفر كان بيرجع نص فاضي.
        assertEquals("ساري", a.lawWarning)
        // in_force = 1 في الصف، فالقانون ساري.
        assertTrue(a.lawInForce)
    }

    @Test fun theSameRowReadInADifferentColumnOrderIsStillTheSameArticle() {
        // ده اللي كان بيخلط البيانات في صمت قبل الإصلاح: نفس الأعمدة بترتيب تاني.
        // This is what used to mix data silently before the fix: the same columns, another order.
        val reordered = ArticleRows.map(
            articleTable().rawQuery(
                "SELECT text, id, law_id, law_title, article_number, chapter, sort_order, marker, note, " +
                    "amendment_text, status_line, status_warn, source_official, verification, " +
                    "last_verified_at, amend_history, source_url, in_force FROM t",
                null
            )
        )
        assertEquals("نص المادة", reordered[0].text)
        assertEquals("civil", reordered[0].lawId)
        assertEquals("53", reordered[0].articleNumber)
        assertEquals(7L, reordered[0].id)
    }

    @Test fun aQueryThatDropsAColumnStopsInsteadOfMappingTheWrongText() {
        try {
            ArticleRows.map(articleTable().rawQuery("SELECT id, law_id, text FROM t", null))
            fail("الاستعلام الناقص كان لازم يوقف التحويل / a query missing columns has to stop the mapping")
        } catch (e: IllegalArgumentException) {
            // getColumnIndexOrThrow: اسم العمود الناقص في الرسالة.
        }
    }

    // ------------------------------------------------ WhatToDo: one read, cached

    @Test fun theWhatToDoFileIsReadOnceAndTheCacheCanBeCleared() {
        WhatToDoRepository.reset()
        val first = WhatToDoRepository.load(ctx)
        assertNotNull(first)
        assertSame("الملف بيتقرا مرة واحدة", first, WhatToDoRepository.load(ctx))
        WhatToDoRepository.reset()
        assertNotSame("reset بيفضّي الكاش", first, WhatToDoRepository.load(ctx))
    }

    @Test fun anEmptyStepIsNotAnEmptyLineForTheScreenReader() {
        val section = WhatToDoRepository.parse(
            """{"section_ar":"قسم","disclaimer":"تنبيه","entries":[
                 {"id":"x","question":"سؤال","steps":["خطوة",""],"documents":null,"sources":[""]}
               ]}"""
        )
        assertEquals(1, section.cases.size)
        assertEquals(listOf("خطوة"), section.cases[0].steps)
        assertTrue(section.cases[0].documents.isEmpty())
        assertTrue(section.cases[0].sources.isEmpty())
    }

    // ------------------------------------------------ ExternalLink: only web addresses open

    @Test fun onlyWebAddressesAreOpened() {
        val activity = Robolectric.buildActivity(android.app.Activity::class.java).get()
        assertFalse(ExternalLink.open(activity, ""))
        assertFalse(ExternalLink.open(activity, "   "))
        assertFalse(ExternalLink.open(activity, "javascript:alert(1)"))
        assertFalse(ExternalLink.open(activity, "file:///data/local/tmp/secret.txt"))
        assertFalse(ExternalLink.open(activity, "content://com.maat.legal/secret"))
        assertNull("مفيش حاجة اتفتحت", shadowOf(activity).nextStartedActivity)

        assertTrue(ExternalLink.open(activity, "https://portal.gafi.gov.eg/RulesInvestmentsAndBusinessComponent"))
        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://portal.gafi.gov.eg/RulesInvestmentsAndBusinessComponent",
            started.dataString
        )
    }

    // ------------------------------------------------ LessonGate: the teacher check is a parameter

    @Test fun theTeacherShortCircuitNeedsNoAccount() {
        // المعامل ده اللي بيخلي القفل يتختبر من غير حساب ولا سحابة.
        // This parameter is what lets the gate be tested with no account and no cloud.
        assertNull(LessonGate.blocker(ctx, "uid", "lesson-2", all = emptyList(), isTeacher = true))
    }

    // ------------------------------------------------ MicGuard: stop is safe in any order

    @Test fun theMicrophoneGuardCanBeStoppedBeforeItStarts() {
        val guard = MicGuard(ctx) { }
        guard.stop()
        guard.start()
        guard.stop()
        guard.stop()
    }

    // ------------------------------------------------ the small consistency items

    @Test fun thereAreTwentySevenGovernoratesAndTheLookupAgrees() {
        assertEquals(27, Governorates.ALL.size)
        assertEquals(27, Governorates.ALL.toSet().size)
        assertTrue(Governorates.isValid("القاهرة"))
        assertTrue(Governorates.isValid("جنوب سيناء"))
        assertFalse(Governorates.isValid("جزر القمر"))
    }

    @Test fun theThemeKeysAreTheOnesTheThemeManagerReads() {
        assertEquals(
            listOf(com.maat.legal.util.ThemeManager.COLOUR_NAVY, com.maat.legal.util.ThemeManager.COLOUR_GOLD),
            UserSettings.THEME_KEYS
        )
        assertEquals(UserSettings.THEME_KEY_NAVY, UserSettings().themeKey)
    }

    @Test fun proguardDoesNotKeepWholeFirebaseOrPlayServices() {
        val text = File(repoRoot(), "app/proguard-rules.pro").readText()
        assertFalse(
            "قاعدة واسعة بتعطّل التصغير / a broad rule that stops the shrinker",
            text.contains("-keep class com.google.firebase.**")
        )
        assertFalse(text.contains("-keep class com.google.android.gms.**"))
        assertTrue("التحذيرات لسه متجاهلة", text.contains("-dontwarn com.google.firebase.**"))
        assertTrue(text.contains("-keep class com.k2fsa.sherpa.onnx.** { *; }"))
    }
}
