package com.maat.legal

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.Db
import com.maat.legal.data.LawyerStore
import com.maat.legal.data.MaatDatabase
import com.maat.legal.ui.LawyerViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * أرشيف الموكلين بيتوصل لآخره: الصفحة بتتقري بحد وإزاحة من الاستعلام، وزرار «حمّل باقي الموكلين»
 * بيجيب اللي بعدها، فمفيش موكل بيقف عند حد أول صفحة من غير ما حد يعرف.
 *
 * The clients archive is reached to its end: a page is read with its own limit and offset, and the
 * "load the rest" button brings the next one, so no client stops at a first page nobody knows about.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArchivePagingTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun resetDatabaseSingletons() {
        val field = MaatDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        (field.get(null) as? MaatDatabase)?.close()
        field.set(null, null)
        Db.reset()
    }

    @Before fun setUp() {
        shadowOf(Looper.getMainLooper()).idle()
        com.maat.legal.util.AppExecutors.drain()
        com.maat.legal.data.maatDatabaseFileName =
            "maat_paging_" + java.util.UUID.randomUUID().toString().replace("-", "") + ".db"
        resetDatabaseSingletons()
    }

    @After fun tearDown() {
        resetDatabaseSingletons()
    }

    private fun settle(timeoutMs: Long = 5000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
            if (condition()) return
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
        assertTrue("الشرط ما اتحققش في الوقت / the condition did not hold in time", condition())
    }

    @Test
    fun pagesDoNotRepeatOrLoseRows() {
        val lawyer = Db.lawyer(ctx)
        val ids = (1..5).map { lawyer.insertClient("موكل رقم $it", "C$it", "")!! }
        val first = lawyer.search("", limit = 2, offset = 0)
        val second = lawyer.search("", limit = 2, offset = 2)
        val third = lawyer.search("", limit = 2, offset = 4)
        assertEquals("الصفحة الأولى / the first page", 2, first.size)
        assertEquals("التانية / the second", 2, second.size)
        assertEquals("التالتة / the third", 1, third.size)
        val seen = (first + second + third).map { it.id }
        assertEquals("كل موكل مرة واحدة / every client once", ids.toSet(), seen.toSet())
        assertEquals("مفيش تكرار / no repeats", seen.size, seen.toSet().size)
    }

    @Test
    fun theArchiveLoadsPageAfterPageUntilTheEnd() {
        val lawyer = Db.lawyer(ctx)
        val total = LawyerStore.PAGE_SIZE + 7
        for (i in 1..total) lawyer.insertClient("موكل $i", "C$i", "")

        val vm = LawyerViewModel(ctx)
        settle { !vm.state.value.loading }
        assertEquals("الصفحة الأولى / the first page", LawyerStore.PAGE_SIZE, vm.state.value.clients.size)
        assertTrue("فيه كمان / there is more", vm.state.value.hasMore)

        vm.loadMore()
        settle { !vm.state.value.loadingMore && vm.state.value.clients.size > LawyerStore.PAGE_SIZE }
        assertEquals("الأرشيف كله / the whole archive", total, vm.state.value.clients.size)
        assertFalse("وخلص / and it ended", vm.state.value.hasMore)
        assertEquals(
            "كل موكل مرة واحدة / every client once",
            total,
            vm.state.value.clients.map { it.id }.toSet().size
        )
    }
}
