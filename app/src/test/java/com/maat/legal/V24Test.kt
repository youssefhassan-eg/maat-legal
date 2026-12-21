package com.maat.legal

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.DefinitionRepository
import com.maat.legal.ui.ArticleActivity
import com.maat.legal.ui.DefinitionActivity
import com.maat.legal.ui.StudentFileActivity
import com.maat.legal.util.DefinitionSearch
import com.maat.legal.util.ErrorLog
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V24Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun everyScreenThatIsOpenedByIntentIsKnownToThePackageManager() {
        for (c in listOf(DefinitionActivity::class.java, ArticleActivity::class.java, StudentFileActivity::class.java)) {
            assertNotNull("${c.simpleName} is not declared in the manifest",
                ctx.packageManager.resolveActivity(Intent(ctx, c), 0))
        }
    }

    @Test fun theCanonicalRuleDefinitionAnswersBySearch() {
        val all = DefinitionRepository.all(ctx)
        assertTrue(all.size == 42)
        assertTrue("every entry is checked against the page image", all.all { it.verification == "page_image" })
        val canonical = all.first { it.id == "def-051" }
        assertTrue(canonical.canonical)
        for (q in listOf("تعريف القاعدة القانونية", "ما هي القاعدة القانونية")) {
            val ids = DefinitionSearch(ctx).find(q, 5).mapNotNull { it.definitionId }
            assertTrue("$q must land on def-051, got $ids", ids.firstOrNull() == "def-051")
        }
    }

    @Test fun aCrashWritesItsFullStackToAFile() {
        ErrorLog.clear(ctx)
        ErrorLog.recordCrash(ctx, Thread.currentThread(), IllegalStateException("boom", RuntimeException("root cause")))
        val trace = ErrorLog.lastCrashTrace(ctx)
        assertTrue(trace.contains("IllegalStateException") && trace.contains("root cause") &&trace.contains("V24Test"))
        assertTrue(ErrorLog.reportText(ctx).contains("آخر انهيار"))
        assertTrue(ErrorLog.recent(ctx).last().contains("crash"))
    }

    @Test fun aDenoisePassAlwaysEndsWithAnAnswer() {
        val junk = java.io.File(ctx.cacheDir, "junk.m4a").apply { writeBytes(ByteArray(2000) { it.toByte() }) }
        val pass = com.maat.legal.record.DenoisePass(ctx)
        val done = java.util.concurrent.CountDownLatch(1)
        val calls = java.util.concurrent.atomic.AtomicInteger(0)
        var result: java.io.File? = junk
        pass.run(junk, 0f, { }, { f -> result = f; calls.incrementAndGet(); done.countDown() })
        assertTrue("the pass must finish or say it failed", done.await(30, java.util.concurrent.TimeUnit.SECONDS))
        // الشغل بيخلص على خيط تاني بعد ما بينادي onDone، فبنستنى الحالة بدل نوم ٣٠٠ مللي ثابتة.
        // The work finishes on another thread after it calls onDone, so the state is waited for instead
        // of a fixed 300 ms sleep.
        val deadline = System.currentTimeMillis() + 10_000
        while (pass.isRunning() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
        }
        assertNull(result)
        assertEquals("onDone exactly once", 1, calls.get())
        assertNotNull(pass.lastError)
        assertFalse(pass.isRunning())
    }

    @Test fun theMenuHasNoSeparateProfileRow() {
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.MainActivity::class.java).setup().get ()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        // شاشات الحساب (الملف الشخصي، الإعدادات، عن التطبيق) اتنقلت لصندوق تحت القائمة، فالسطور بتتجمع من الاتنين.
        // The account screens (profile, settings, about) moved to the bottom box, so the rows are read from both.
        // القائمة الرئيسية مفيهاش سطر ملف شخصي — الحساب اللي فوق هو اللي بيفتحه.
        // The main list carries no profile row: the account at the top opens it.
        val items = a.findViewById<android.view.ViewGroup>(R.id.drawerItems)
        val itemLabels = (0 until items.childCount).map { items.getChildAt(it).contentDescription?.toString().orEmpty() }
        assertTrue(itemLabels.none { it.startsWith("الملف الشخصي") })
        // وتحت القائمة تلات شاشات الحساب بالترتيب اللي في الملف: الملف الشخصي، الإعدادات، عن التطبيق.
        // Under the list sit the three account screens in the design file's order: profile, settings, about.
        val bottom = a.findViewById<android.view.ViewGroup>(R.id.drawerBottom)
        val bottomLabels = (0 until bottom.childCount).map { bottom.getChildAt(it).contentDescription?.toString().orEmpty() }
            .filter { it.isNotEmpty() }
        // الملف الشخصي اتشال من تحت القائمة كمان (بيفتحه صورة الحساب فوق)، وصفحة المصادر في
        // الصندوق، فالسطور بقت تلاتة بالترتيب ده.
        // Profile left the bottom box too (the account picture above opens it), and the sources page
        // sits in the box, so the rows are three in this order.
        assertEquals(listOf("الإعدادات", "المصادر", "حول التطبيق"), bottomLabels)
        assertTrue("no profile row at the foot either", bottomLabels.none { it.startsWith("الملف الشخصي") })
        assertTrue(a.findViewById<android.view.View> (R.id.drawerAccount).hasOnClickListeners())
    }
}
