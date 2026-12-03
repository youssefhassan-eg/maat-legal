package com.maat.legal

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.ScrollView
import com.maat.legal.ui.AboutActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class RenderTest {
    private fun shot(a: Activity, name: String, fullScroll: Boolean) {
        val decor = a.window.decorView
        val w = 1080
        var h = 2400
        if (fullScroll) {
            val sv = decor.findViewById<View>(android.R.id.content).let { findScroll(it) }
            if (sv != null) {
                decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                h = sv.getChildAt(0).measuredHeight + 200
            }
        }
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        java.io.FileOutputStream("/tmp/$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun findScroll(v: View): ScrollView? {
        if (v is ScrollView) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
        return null
    }
    @Test fun about() {
        val a = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        shot(a, "about_top", false)
        shot(a, "about_full", true)
    }

    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
    }
    @Test fun smart() {
        com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val a = Robolectric.buildActivity(com.maat.legal.ui.SmartSearchActivity::class.java).setup().get()
        shot(a, "smart_empty", false)
        a.findViewById<android.widget.EditText>(R.id.queryInput).setText("ما هي شروط الترشح لرئاسة الجمهورية")
        a.findViewById<View>(R.id.searchButton).performClick()
        settle(4000)
        shot(a, "smart_results", false)
        a.findViewById<android.widget.EditText>(R.id.queryInput).setText("ظظظظ")
        a.findViewById<View>(R.id.searchButton).performClick()
        settle(2000)
        shot(a, "smart_none", false)
        a.findViewById<android.widget.EditText>(R.id.queryInput).setText("حرامي سرق مني")
        a.findViewById<View>(R.id.searchButton).performClick()
        settle(4000)
        shot(a, "smart_colloquial", false)
    }
    @Test fun mainScreen() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(5000)
        shot(a, "main", false)
    }

    @Test fun lawScreens() {
        com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(3000)
        val db = com.maat.legal.data.LegalDatabaseHelper.getInstance(a)
        // law list for the criminal section and the labour section
        val frag = a.supportFragmentManager.findFragmentByTag("search") as com.maat.legal.ui.SearchFragment
        fun clickRow(text: String) {
            val rv = frag.view!!.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.list)
            rv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY)); rv.layout(0,0,1080,2000)
            for (i in 0 until rv.childCount) {
                val tv = rv.getChildAt(i).findViewById<android.widget.TextView>(R.id.rowText)
                if (tv.text.toString().contains(text)) { tv.performClick(); settle(1500); return }
            }
            throw AssertionError("row not found: " + text)
        }
        shot(a, "sections", false)
        clickRow("القانون الجنائي")
        shot(a, "criminal_laws", false)
        clickRow("الإجراءات الجنائية")
        shot(a, "crimproc_articles", false)
        fun back() { a.onBackPressedDispatcher.onBackPressed(); settle(1000) }
        back(); back()
        clickRow("القانون الجنائي"); clickRow("العقوبات"); shot(a, "penal_articles", false)
        back(); back(); clickRow("قانون العمل"); shot(a, "labour_laws", false)
        clickRow("العمل"); shot(a, "labour_articles", false)
        back(); back(); clickRow("حقوق ذوي الهمم"); shot(a, "disability_laws", false)
        clickRow("ذوي"); shot(a, "disability_articles", false)
        back(); back(); clickRow("التعليم العالي"); shot(a, "he_laws", false)
        back(); back(); clickRow("القانون الجنائي"); shot(a, "criminal_laws", false)
        clickRow("الجديد"); shot(a, "crimproc174_law", false)
        back(); back(); clickRow("الأحوال الشخصية"); shot(a, "personal_laws", false)
        clickRow("100 لسنة 1985"); shot(a, "law100_1985", false)
        val lw = db.searchArticles("7", "eg_labour_14_2025").first { it.articleNumber == "7" }
        com.maat.legal.ui.ArticleActions.showArticle(a, lw); settle(500)
        java.io.File("/tmp/dlg_labour7.txt").writeText(lw.statusBlock() + lw.bodyText.take(200) + "\n\n" + lw.provenanceLines() + "\nmarker=" + lw.marker)
        val lw1 = db.searchArticles("1", "eg_labour_14_2025").first { it.articleNumber == "1" }
        java.io.File("/tmp/dlg_labour1.txt").writeText(lw1.marker + "\n" + lw1.provenanceLines())
        // article dialog for a repealed penal article and an unofficial one
        val rep = db.searchArticles("64", "eg_penal_58_1937").first { it.articleNumber == "64" }
        com.maat.legal.ui.ArticleActions.showArticle(a, rep)
        settle(500)
        java.io.File("/tmp/dlg_repealed.txt").writeText(rep.statusBlock() + rep.bodyText + "\n\n" + rep.provenanceLines())
        val cp = db.searchArticles("1", "eg_crimproc_150_1950").first { it.articleNumber == "1" }
        java.io.File("/tmp/dlg_crimproc.txt").writeText(cp.statusBlock() + cp.bodyText.take(100) + "\n\n" + cp.provenanceLines())
        val dd = db.searchArticles("50 مكررا", "eg_disability_10_2018").first { it.articleNumber.startsWith("50 ") }
        java.io.File("/tmp/dlg_50.txt").writeText(dd.statusBlock() + dd.bodyText.take(80) + "\n\n" + dd.provenanceLines())
        val un = db.searchArticles("110", "eg_universities_49_1972").first { it.articleNumber == "110" }
        java.io.File("/tmp/dlg_110.txt").writeText(un.statusBlock() + un.bodyText.take(400) + "\n\n" + un.provenanceLines())
    }

    private fun dialogShot(name: String): View {
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val decor = d.window!!.decorView
        val w = 1000; val h = 1500
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST))
        decor.layout(0, 0, w, decor.measuredHeight)
        val bmp = Bitmap.createBitmap(w, decor.measuredHeight, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        java.io.FileOutputStream("/tmp/$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // full-length snapshot of the dialog body (the dialog window itself clips at its scroll area)
        val sv = decor.findViewWithTag<View>("amendment").parent.parent as android.widget.ScrollView
        val child = sv.getChildAt(0)
        child.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        child.layout(0, 0, 900, child.measuredHeight)
        val b2 = Bitmap.createBitmap(900, child.measuredHeight, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b2); cv.drawColor(android.graphics.Color.WHITE); child.draw(cv)
        java.io.FileOutputStream("/tmp/${name}_full.png").use { b2.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return decor
    }

    @Test fun amendmentDialogs() {
        com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val db = com.maat.legal.data.LegalDatabaseHelper.getInstance(a)
        val with = db.searchArticles("102", "eg_const_2014").first { it.articleNumber == "102" }
        com.maat.legal.ui.ArticleActions.showArticle(a, with); settle(300)
        val d1 = dialogShot("dlg_amended")
        val t1 = d1.findViewWithTag<android.widget.TextView>("amendment")
        org.junit.Assert.assertTrue(t1.text.startsWith("سجل التعديل"))
        org.junit.Assert.assertTrue(t1.isFocusable)
        val without = db.searchArticles("1", "eg_const_2014").first { it.articleNumber == "1" }
        com.maat.legal.ui.ArticleActions.showArticle(a, without); settle(300)
        val d2 = dialogShot("dlg_unamended")
        val t2 = d2.findViewWithTag<android.widget.TextView>("amendment")
        org.junit.Assert.assertEquals("تاريخ التعديل غير موثق.", t2.text.toString())
        org.junit.Assert.assertTrue(without.toCitation().contains("تاريخ التعديل غير موثق."))
        org.junit.Assert.assertTrue(with.toCitation().contains("سجل التعديل"))
    }

    @Test fun lessonScreens() {
        com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.maat.legal.lessons.SubmissionService.onlineOverride = false
        val fb = FakeBackend()
        com.maat.legal.lessons.SubmissionService.backend = fb
        fun lesson() = Robolectric.buildActivity(com.maat.legal.ui.LessonActivity::class.java, android.content.Intent(ctx, com.maat.legal.ui.LessonActivity::class.java).putExtra("lesson_id", "ll-09-parties")).setup().get()
        val g = lesson()
        shot(g, "lesson_gate", false)
        fb.user = com.maat.legal.lessons.SignedInUser("render-uid", "student@example.com")
        val a = lesson()
        fun find(t: String) = a.window.decorView.findViewWithTag<View>(t)
        find("exam_o_0_1").performClick()
        find("exam_o_1_0").performClick()
        settle(200)
        shot(a, "exam_mid_full", true)
        for (i in 2 until 10) find("exam_o_${i}_0").performClick()
        find("exam_finish").performClick()
        settle(300)
        shot(a, "exam_summary_full", true)
    }
}
