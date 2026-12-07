package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.LawUpdate
import com.maat.legal.data.PreferencesManager
import com.maat.legal.model.LawArticle
import com.maat.legal.ui.ArticleActions
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Published corrections to the bundled law text: applied, versioned, and harmless when anything fails. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class LawUpdateTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    // المخازن الأربعة، كل واحد للحاجة اللي بيقراها الاختبار ده.
    // The four stores, one per thing this test reads.
    private val db get() = com.maat.legal.data.Db.content(ctx)
    private val search get() = com.maat.legal.data.Db.search(ctx)
    private val user get() = com.maat.legal.data.Db.user(ctx)
    private val updates get() = com.maat.legal.data.Db.updates(ctx)
    private val raw get() = com.maat.legal.data.MaatDatabase.getInstance(ctx)

    private fun seededArticle(): LawArticle {
        AssetJsonLoader(ctx).seedIfNeeded()
        val c = raw.readableDatabase.rawQuery("SELECT law_id, article_number FROM articles ORDER BY id LIMIT 1", null)
        c.moveToFirst(); val l = c.getString(0); val n = c.getString(1); c.close()
        return db.getArticleByNumber(l, n)!!
    }

    private fun payload(version: Int, a: LawArticle, text: String) = LawUpdate.Payload(
        version,
        listOf(LawUpdate.Item(a.lawId, a.articleNumber, text))
    )

    private fun json(version: Int, body: String) =
        """{"version":$version,"articles":[$body]}"""

    /** Robolectric keeps the app's database between test methods in a class, so start from the bundled text. */
    @Before fun resetContent() {
        try {
            raw.writableDatabase.execSQL("DELETE FROM article_updates")
        } catch (e: Throwable) {
            // The table does not exist yet on a fresh install.
        }
        val prefs = PreferencesManager(ctx)
        prefs.lawUpdateVersion = 0
        prefs.contentDataVersion = 0
        AssetJsonLoader(ctx).seedIfNeeded()
    }

    @After fun clearOverride() {
        LawUpdate.sourceOverride = null
    }

    // ------------------------------------------------------------ parsing

    @Test fun parseTakesAWellFormedDocumentAndRejectsBrokenOnes() {
        val good = LawUpdate.parse(json(3, """{"lawId":"l1","articleNumber":"5","text":"نص مصحح"}"""))
        assertNotNull(good)
        assertEquals(3, good!!.version)
        assertEquals(1, good.items.size)
        assertEquals("نص مصحح", good.items[0].text)

        // No version, version zero, no article list, empty list: all refused.
        assertNull(LawUpdate.parse("""{"articles":[{"lawId":"l1","articleNumber":"5","text":"x"}]}"""))
        assertNull(LawUpdate.parse(json(0, """ {"lawId":"l1","articleNumber":"5","text":"x"}""")))
        assertNull(LawUpdate.parse("""{"version":2}"""))
        assertNull(LawUpdate.parse(json(2, "")))
        // Not JSON at all.
        assertNull(LawUpdate.parse("<html>error</html>"))
        // Entries missing a law, a number or a text are dropped; nothing left means no update.
        assertNull(LawUpdate.parse(json(2, """{"lawId":"","articleNumber":"5","text":"x"}, {"lawId":"l1","articleNumber":"5","text":" "}""")))
        // A mixed document keeps the usable entries only.
        val mixed = LawUpdate.parse(json(2, """{"lawId":"l1","articleNumber":"5","text":"x"}, {"lawId":"l1","articleNumber":"6","text":" "}"""))
        assertNotNull(mixed)
        assertEquals(1, mixed!!.items.size)
    }

    @Test fun parseRefusesAnAbsurdlyLargeDocument() {
        val many = (1..(LawUpdate.MAX_ITEMS + 1)).joinToString(",") {
            """{"lawId":"l1","articleNumber":"$it","text":"x"}"""
        }
        assertNull(LawUpdate.parse(json(4, many)))
    }

    // ------------------------------------------------------------ applying

    @Test fun correctedTextReplacesTheBundledTextEverywhere() {
        val a = seededArticle()
        user.toggleFavorite(a.lawId, a.articleNumber)
        val newText = "٩٨٧٦ نص مصحح لأجل الاختبار رقم"
        assertEquals(1, LawUpdate.applyIfNewer(ctx, payload(2, a, newText)))

        val after = db.getArticleByNumber(a.lawId, a.articleNumber)!!
        assertEquals(newText, after.text)
        assertTrue(updates.hasArticleUpdate(a.lawId, a.articleNumber))
        // Search finds the new text and no longer the old body.
        assertTrue(search.searchArticles("٩٨٧٦", null).any { it.lawId == a.lawId &&it.articleNumber == a.articleNumber })
        assertFalse(search.searchArticles(a.text.take(40), a.lawId).any { it.articleNumber ==a.articleNumber })
        // The user's own data still points at the same article.
        assertTrue(user.isFavorite(a.lawId, a.articleNumber))
        user.toggleFavorite(a.lawId, a.articleNumber)
    }

    @Test fun onlyANewerVersionIsApplied() {
        val a = seededArticle()
        assertEquals(1, LawUpdate.applyIfNewer(ctx, payload(5, a, "نسخة خمسة")))
        assertEquals(5, PreferencesManager(ctx).lawUpdateVersion)
        // Same version again, and an older one, change nothing.
        assertEquals(0, LawUpdate.applyIfNewer(ctx, payload(5, a, "نسخة خمسة مرة أخرى")))
        assertEquals(0, LawUpdate.applyIfNewer(ctx, payload(4, a, "نسخة أربعة")))
        assertEquals("نسخة خمسة", db.getArticleByNumber(a.lawId, a.articleNumber)!!.text)
        // A newer one lands.
        assertEquals(1, LawUpdate.applyIfNewer(ctx, payload(6, a, "نسخة ستة")))
        assertEquals(6, PreferencesManager(ctx).lawUpdateVersion)
        assertEquals("نسخة ستة", db.getArticleByNumber(a.lawId, a.articleNumber)!!.text)
    }

    @Test fun aFailedCheckChangesNothingAtAll() {
        val a = seededArticle()
        val before = a.text
        LawUpdate.sourceOverride = { Result.failure(IllegalStateException("offline")) }
        LawUpdate.sync(ctx)
        assertEquals(0, PreferencesManager(ctx).lawUpdateVersion)
        assertEquals(before, db.getArticleByNumber(a.lawId, a.articleNumber)!!.text)
        assertFalse(updates.hasArticleUpdate(a.lawId, a.articleNumber))

        // No document at all is equally harmless.
        LawUpdate.sourceOverride = { Result.success(null) }
        LawUpdate.sync(ctx)
        assertEquals(before, db.getArticleByNumber(a.lawId, a.articleNumber)!!.text)
    }

    @Test fun aSuccessfulCheckAppliesOnItsOwn() {
        val a = seededArticle()
        LawUpdate.sourceOverride = { Result.success(payload(7, a, "نص من الشبكة")) }
        LawUpdate.sync(ctx)
        waitUntil { db.getArticleByNumber(a.lawId, a.articleNumber)?.text == "نص من الشبكة" }
        assertEquals("نص من الشبكة", db.getArticleByNumber(a.lawId, a.articleNumber)!!.text)
        assertEquals(7, PreferencesManager(ctx).lawUpdateVersion)
    }

    @Test fun anUnknownLawIsSkippedAndANewArticleNeedsAChapter() {
        val a = seededArticle()
        val unknown = LawUpdate.Payload(2, listOf(LawUpdate.Item("law-that-does-not-exist", "1", "نص", "باب")))
        assertEquals(0, LawUpdate.applyIfNewer(ctx, unknown))
        assertEquals(0, PreferencesManager(ctx).lawUpdateVersion)

        val noChapter = LawUpdate.Payload(3, listOf(LawUpdate.Item(a.lawId, "999999", "مادة جديدة")))
        assertEquals(0, LawUpdate.applyIfNewer(ctx, noChapter))
        assertNull(db.getArticleByNumber(a.lawId, "999999"))
    }

    @Test fun aCorrectionSurvivesAContentReseed() {
        val a = seededArticle()
        LawUpdate.applyIfNewer(ctx, payload(2, a, "نص يبقى بعد إعادة التهيئة"))
        PreferencesManager(ctx).contentDataVersion = 0
        AssetJsonLoader(ctx).seedIfNeeded()
        assertEquals("نص يبقى بعد إعادة التهيئة", db.getArticleByNumber(a.lawId, a.articleNumber)!!.text)
        assertTrue(updates.hasArticleUpdate(a.lawId, a.articleNumber))
    }

    // ---------------------------------------------------------------- voice

    @Test fun theArticleSaysWhenItsTextCameFromAnUpdate() {
        val a = seededArticle()
        val before = ArticleActions.articleView(ctx, a)
        assertNull(before.findViewWithTag<android.widget.TextView>("update_marker"))

        LawUpdate.applyIfNewer(ctx, payload(2, a, "نص محدث"))
        val view = ArticleActions.articleView(ctx, db.getArticleByNumber(a.lawId, a.articleNumber)!!)
        val marker = view.findViewWithTag<android.widget.TextView>("update_marker")
        assertNotNull(marker)
        assertTrue(marker!!.text.isNotBlank())
        assertTrue(marker.isFocusable)
        assertTrue(marker.importantForAccessibility ==android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES)
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(50)
        }
        fail("The update was not applied in time")
    }
}
