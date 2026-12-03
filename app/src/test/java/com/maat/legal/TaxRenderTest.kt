package com.maat.legal

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.maat.legal.ui.ArticleActions
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class TaxRenderTest {

    private fun shot(a: Activity, name: String, h: Int = 2400) {
        val decor = a.window.decorView
        val w = 1080
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        java.io.FileOutputStream("/tmp/$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
    }

    private fun dialogShot(name: String) {
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() ?: return
        val decor = d.window!!.decorView
        val w = 1000
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val h = if (decor.measuredHeight > 2000) 2000 else decor.measuredHeight
        decor.layout(0, 0, w, decor.measuredHeight)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(android.graphics.Color.WHITE)
        decor.draw(c)
        java.io.FileOutputStream("/tmp/$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun taxScreens() {
        com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(3000)
        val frag = a.supportFragmentManager.findFragmentByTag("search") as com.maat.legal.ui.SearchFragment
        fun clickRow(text: String) {
            val rv = frag.view!!.findViewById<RecyclerView>(R.id.list)
            rv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
            rv.layout(0, 0, 1080, 2000)
            for (i in 0 until rv.childCount) {
                val tv = rv.getChildAt(i).findViewById<android.widget.TextView>(R.id.rowText)
                if (tv.text.toString().contains(text)) { tv.performClick(); settle(1500); return }
            }
            throw AssertionError("row not found: " + text)
        }
        clickRow("القوانين الضريبية")
        shot(a, "tax_laws")
        clickRow("الضريبة على الدخل")
        shot(a, "tax_income_articles")
        // the header text the screen actually shows for this law
        val headerTexts = StringBuilder()
        val root = a.window.decorView
        fun walk(v: View) {
            if (v is android.widget.TextView) {
                val t = v.text.toString()
                if (t.contains("حالة التحقق") || t.contains("ثانوية تجارية")) headerTexts.append(t).append("\n===\n")
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        java.io.File("/tmp/tax_header.txt").writeText(headerTexts.toString())

        val db = com.maat.legal.data.LegalDatabaseHelper.getInstance(a)
        fun dump(name: String, lawId: String, number: String) {
            val art = db.searchArticles(number, lawId).first { it.articleNumber == number }
            ArticleActions.showArticle(a, art)
            settle(300)
            java.io.File("/tmp/$name.txt").writeText(
                "marker=" + art.marker + "\n" + art.statusBlock() + "\n---\n" + art.bodyText.take(240) + "\n---\n" + art.provenanceLines()
            )
            dialogShot(name)
        }
        dump("tax_dlg_uncompared", "eg_incometax_91_2005", "2")
        dump("tax_dlg_partial", "eg_incometax_91_2005", "1")
        dump("tax_dlg_repealed", "eg_incometax_91_2005", "7")
        dump("tax_dlg_proc58", "eg_taxproc_206_2020", "58")
    }
}
