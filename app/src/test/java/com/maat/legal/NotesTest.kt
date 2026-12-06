package com.maat.legal

import android.content.Context
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.data.PreferencesManager
import com.maat.legal.ui.ArticleActions
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class NotesTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun firstArticle(): com.maat.legal.model.LawArticle {
        AssetJsonLoader(ctx).seedIfNeeded()
        val db = LegalDatabaseHelper.getInstance(ctx)
        val c = db.readableDatabase.rawQuery("SELECT law_id, article_number FROM articles ORDER BY id LIMIT 1", null)
        c.moveToFirst(); val l = c.getString(0); val n = c.getString(1); c.close()
        return db.getArticleByNumber(l, n)!!
    }

    @Test fun noteIsSavedEditedAndRemovedByEmptyText() {
        val a = firstArticle(); val db = LegalDatabaseHelper.getInstance(ctx)
        assertEquals("", db.getNote(a.lawId, a.articleNumber))
        db.setNote(a.lawId, a.articleNumber, " ملاحظة أولى ")
        assertEquals("ملاحظة أولى", db.getNote(a.lawId, a.articleNumber))
        assertEquals(listOf(a.articleNumber), db.getNotedArticles().filter { it.lawId ==a.lawId }.map { it.articleNumber })
        db.setNote(a.lawId, a.articleNumber, "ملاحظة معدلة")
        assertEquals("ملاحظة معدلة", db.getNote(a.lawId, a.articleNumber))
        db.setNote(a.lawId, a.articleNumber, " ")
        assertEquals("", db.getNote(a.lawId, a.articleNumber))
        assertTrue(db.getNotedArticles().isEmpty())
    }
    @Test fun noteSurvivesAContentReseedAndShowsInTheArticle() {
        val a = firstArticle(); val db = LegalDatabaseHelper.getInstance(ctx)
        db.setNote(a.lawId, a.articleNumber, "ملاحظتي الباقية")
        PreferencesManager(ctx).contentDataVersion = 0
        AssetJsonLoader(ctx).seedIfNeeded()
        assertEquals("ملاحظتي الباقية", db.getNote(a.lawId, a.articleNumber))
        val v = ArticleActions.articleView(ctx, a)
        val t = v.findViewWithTag<android.widget.TextView>("my_note")
        assertTrue(t.text.contains("ملاحظتي الباقية")); assertTrue(t.isFocusable)
        db.setNote(a.lawId, a.articleNumber, "")
    }

    @Test fun editorDialogSavesAndLastReadIsRecorded() {
        val a = firstArticle(); val db = LegalDatabaseHelper.getInstance(ctx)
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ArticleActions.editNote(act, a)
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val f = d.window!!.decorView.findViewWithTag<EditText>("note_field")
        assertTrue(f.contentDescription.isNotBlank())
        f.setText("من المحرر")
        d.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals("من المحرر", db.getNote(a.lawId, a.articleNumber))
        db.setNote(a.lawId, a.articleNumber, "")
        ArticleActions.showArticle(act, a)
        assertEquals(a.lawId + "|" + a.articleNumber, PreferencesManager(ctx).lastRead)
        assertEquals(a.articleNumber, db.getArticleByNumber(a.lawId, a.articleNumber)!!.articleNumber)
    }

    @Test fun pdfExportWritesAFileWithEveryChosenArticleAndTheDisclaimer() {
        val a = firstArticle()
        val entries = com.maat.legal.util.PdfExport.entries(ctx, listOf(a, a))
        assertEquals(2, entries.size)
        assertTrue(entries[0].title.contains(a.displayNumber))
        assertTrue(entries[0].body.contains(ctx.getString(R.string.disclaimer)))
        assertTrue(entries[0].body.contains(a.bodyText.take(20)))
        // PdfDocument itself cannot run under Robolectric (it throws "document is closed" on startPage),
        // so the file writing is NOT covered here and has to be checked on a real phone.
    }
}
