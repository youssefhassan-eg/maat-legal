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

    private fun assertShot(a: Activity, name: String, h: Int = 2400) {
        val decor = a.window.decorView
        val w = 1080
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        saveShot("$name", bmp)
    }

    /**
     * بينطر الشغل اللي بيرجع على الخيط الرئيسي: الساعة الوهمية بتتقدم بالمدة دي، فكل اللي مستحق فيها
     * بيتنفذ على طول وبنفس النتيجة كل مرة.
     *
     * Waits for the work that comes back on the main thread: the virtual clock advances by this
     * interval, so everything due in it runs at once and with the same result every time.
     */
    private fun settle(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(ms))
    }

    /**
     * بينتظر شغل الخلفية اللي بيجيب الصفوف أو اللي بيرسمها بعد النقر، وبعدها بينفّذ اللي رجع على
     * الخيط الرئيسي.
     *
     * Waits for the background work that brings the rows, or that a tap sets off, then runs what came
     * back on the main thread.
     */
    private fun awaitBackground() {
        com.maat.legal.util.AppExecutors.drain()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }

    /** بينتظر لحد ما شاشة البحث تبقى موجودة، وبيفشل لو ما جتش. / Waits for the search screen, and fails if it never opens. */
    private fun awaitSearch(a: MainActivity): com.maat.legal.ui.SearchFragment {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            awaitBackground()
            (a.supportFragmentManager.findFragmentByTag("search") as? com.maat.legal.ui.SearchFragment)
                ?.let { return it }
        }
        throw AssertionError("شاشة البحث ما فتحتش / the search screen did not open")
    }

    /**
     * بينتظر لحد ما الصف اللي بيتكلم عليه التست يبقى على الشاشة. الصفوف جاية من قاعدة البيانات بعد
     * الزرع اللي بيمشي في الخلفية عند فتح الرئيسية، فالنقر قبل ما توصل كان بيرمي «row not found»
     * على جهاز بطيء.
     *
     * Waits until the row the test is about is on the screen. The rows come from the database after the
     * seed that runs in the background when the main screen opens, so tapping before they arrive threw
     * "row not found" on a slow machine.
     */
    private fun awaitRow(frag: com.maat.legal.ui.SearchFragment, text: String) {
        val deadline = System.currentTimeMillis() + 30_000
        while (frag.rowTextsForTest().none { it.contains(text) } && System.currentTimeMillis() < deadline) {
            awaitBackground()
        }
    }

    private fun assertDialogShot(name: String) {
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
        saveShot("$name", bmp)
    }

    @Test
    fun taxScreens() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val frag = awaitSearch(a)
        // The list is drawn in Compose; the click goes through the row action it invokes.
        fun clickRow(text: String) {
            awaitRow(frag, text)
            if (!frag.clickRowForTest(text)) throw AssertionError("row not found: " + text + " rows=" + frag.rowTextsForTest().map { it.take(25) })
            awaitBackground()
            settle(200)
        }
        clickRow("القوانين الضريبية")
        assertShot(a, "tax_laws")
        clickRow("الضريبة على الدخل")
        assertShot(a, "tax_income_articles")
        // the header text the screen actually shows for this law
        val headerTexts = StringBuilder()
        frag.rowTextsForTest().filter { it.contains("حالة التحقق") || it.contains("ثانوية تجارية") }
            .forEach { headerTexts.append(it).append("\n===\n") }
        java.io.File("/tmp/tax_header.txt").writeText(headerTexts.toString())

        val db = com.maat.legal.data.Db.search(a)
        fun dump(name: String, lawId: String, number: String) {
            val art = db.searchArticles(number, lawId).first { it.articleNumber == number }
            ArticleActions.showArticle(a, art)
            settle(300)
            java.io.File("/tmp/$name.txt").writeText(
                "marker=" + art.marker + "\n" + art.statusBlock() + "\n---\n" +art.bodyText.take(240) + "\n---\n" + art.provenanceLines()
            )
            assertDialogShot(name)
        }
        dump("tax_dlg_uncompared", "eg_incometax_91_2005", "2")
        dump("tax_dlg_partial", "eg_incometax_91_2005", "1")
        dump("tax_dlg_repealed", "eg_incometax_91_2005", "7")
        dump("tax_dlg_proc58", "eg_taxproc_206_2020", "58")
    }
}
