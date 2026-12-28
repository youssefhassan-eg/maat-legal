package com.maat.legal

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.Db
import com.maat.legal.data.LawyerStore
import com.maat.legal.data.MaatDatabase
import com.maat.legal.ui.LawyerViewModel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
        assertEquals(
            "اللي اتضاف في آخر صفحة / what the last page added",
            total - LawyerStore.PAGE_SIZE,
            vm.state.value.addedCount
        )
        assertEquals("الإجمالي / the total", total, vm.state.value.totalCount)
        assertFalse("وخلص / and it ended", vm.state.value.hasMore)
        assertEquals(
            "كل موكل مرة واحدة / every client once",
            total,
            vm.state.value.clients.map { it.id }.toSet().size
        )
    }

    /**
     * صفين بنفس وقت التعديل ليهم ترتيب واحد ثابت، فالإزاحة ما بتكررش صف ولا بتوه واحد.
     *
     * Two rows with the same update time have one fixed order, so the offset neither repeats a row
     * nor loses one.
     */
    @Test
    fun rowsWithTheSameTimeDoNotRepeatOrGetLostBetweenPages() {
        val lawyer = Db.lawyer(ctx)
        val now = 1_800_000_000_000L
        val ids = (1..7).map { lawyer.insertClient("موكل $it", "T$it", "", now)!! }
        val seen = ArrayList<String>()
        var offset = 0
        while (offset < ids.size) {
            val page = lawyer.search("", limit = 3, offset = offset)
            seen += page.map { it.id }
            offset += 3
        }
        assertEquals("كل موكل مرة واحدة / every client once", ids.size, seen.size)
        assertEquals("مفيش تكرار / no repeats", ids.size, seen.toSet().size)
        assertEquals("نفس المجموعة / the same set", ids.toSet(), seen.toSet())
    }

    /**
     * صفحة اتبعتت لبحث قديم ما بتدخلش تحت بحث جديد لو الاتنين اشتغلوا في نفس الوقت.
     *
     * A page requested for an older search never lands under a newer one when the two run at the
     * same time.
     */
    @Test
    fun aPageFromAnOldSearchNeverLandsInANewOne() {
        val lawyer = Db.lawyer(ctx)
        for (i in 1..LawyerStore.PAGE_SIZE + 5) lawyer.insertClient("قديم $i", "Q$i", "")
        lawyer.insertClient("جديد واحد", "N1", "")
        lawyer.insertClient("جديد اتنين", "N2", "")

        val vm = LawyerViewModel(ctx)
        settle { !vm.state.value.loading }
        assertTrue("الأرشيف أطول من صفحة / the archive is longer than a page", vm.state.value.hasMore)

        val entered = CountDownLatch(1)
        val gate = CountDownLatch(1)
        val returned = CountDownLatch(1)
        vm.searchOverride = { query, limit, offset ->
            if (query.isEmpty()) {
                entered.countDown()
                gate.await(5, TimeUnit.SECONDS)
            }
            try {
                Db.lawyer(ctx).search(query, limit, offset)
            } finally {
                if (query.isEmpty()) returned.countDown()
            }
        }

        vm.loadMore()
        val end = System.currentTimeMillis() + 4000
        while (!entered.await(50, TimeUnit.MILLISECONDS) && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
        }
        assertTrue("الصفحة القديمة بدأت فعلًا / the old page really started", entered.count == 0L)

        vm.onQueryChange("جديد")
        gate.countDown()
        // بنستنى البحث الجديد يوصل بنتايج ٢، مش بس إن الصفوف القديمة لسه موجودة.
        // We wait for the new search to land its two rows, not for the old rows to still be there.
        settle { vm.state.value.clients.size == 2 && !vm.state.value.loadingMore }

        // الصفحة القديمة رجعت فعلًا واترفضت، مش إن الانتظار خلص قبل ما توصل.
        // The old page really came back and was rejected, rather than the wait ending before it arrived.
        assertTrue("الصفحة القديمة رجعت / the old page came back", returned.await(3, TimeUnit.SECONDS))

        assertEquals("نتايج البحث الجديد بس / the new search's results only", 2, vm.state.value.clients.size)
        assertTrue(
            "مفيش صف من البحث القديم / no row from the old search",
            vm.state.value.clients.all { it.name.startsWith("جديد") }
        )
    }

    /**
     * صفحة اتطلبت جوه مهلة الكتابة: النص اتغير والبحث الجديد لسه ما بدأش، فالصفوف اللي على الشاشة
     * لسه بتاعة البحث القديم. الصفحة دي ما بتتطلبش أصلًا، عشان ما تتحسبش بالبحث الجديد على إزاحة
     * قديمة.
     *
     * A page requested inside the typing pause: the text changed and the new search has not started,
     * so the rows on screen still belong to the old one. That page is not requested at all, so it is
     * never read with the new search on an old offset.
     */
    @Test
    fun aPageRequestedInsideTheTypingPauseIsNotAdded() {
        val lawyer = Db.lawyer(ctx)
        for (i in 1..LawyerStore.PAGE_SIZE + 5) lawyer.insertClient("قديم $i", "P$i", "")
        lawyer.insertClient("جديد واحد", "N1", "")
        lawyer.insertClient("جديد اتنين", "N2", "")

        val vm = LawyerViewModel(ctx)
        settle { !vm.state.value.loading }
        assertTrue("فيه صفحة تانية قبل التغيير / there is a next page before the change", vm.state.value.hasMore)

        val reads = java.util.Collections.synchronizedList(ArrayList<Pair<String, Int>>())
        vm.searchOverride = { query, limit, offset ->
            reads += query to offset
            Db.lawyer(ctx).search(query, limit, offset)
        }

        vm.onQueryChange("جديد")
        // جوه المهلة: البحث الجديد لسه ما بدأش. / Inside the pause: the new search has not started.
        vm.loadMore()

        settle { vm.state.value.query == "جديد" && vm.state.value.clients.size == 2 }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))

        assertTrue(
            "مفيش قراءة بإزاحة قديمة على البحث الجديد / no read of the new search on an old offset: " + reads,
            reads.none { it.first == "جديد" && it.second > 0 }
        )
        assertEquals("نتايج البحث الجديد بس / the new search's results only", 2, vm.state.value.clients.size)
        assertTrue(
            "مفيش صف من البحث القديم / no row from the old search",
            vm.state.value.clients.all { it.name.startsWith("جديد") }
        )
        assertEquals("مفيش تحميل معلّق / nothing left loading", false, vm.state.value.loadingMore)
    }

    /**
     * الحد الآمن: الشاشة بتحمل لحد معين، والباقي بيتوصل بالبحث، والشاشة بتقول كده.
     *
     * The safe bound: the screen loads up to a bound, the rest is reached by search, and the screen
     * says so.
     */
    @Test
    fun theArchiveStopsAtTheSafeBoundAndSaysSo() {
        val lawyer = Db.lawyer(ctx)
        val total = LawyerViewModel.MAX_LOADED + 20
        for (i in 1..total) lawyer.insertClient("موكل $i", "B$i", "")

        val vm = LawyerViewModel(ctx)
        settle { !vm.state.value.loading }
        var guard = 0
        while (vm.state.value.hasMore && guard < 40) {
            vm.loadMore()
            settle { !vm.state.value.loadingMore }
            guard++
        }
        assertEquals(
            "الحد الآمن / the safe bound",
            LawyerViewModel.MAX_LOADED,
            vm.state.value.clients.size
        )
        assertTrue("الشاشة بتقول الباقي بالبحث / the screen says the rest is a search", vm.state.value.capReached)
        assertFalse("مفيش زرار زيادة / no further button", vm.state.value.hasMore)
        assertEquals(
            "مفيش صف مكرر / no repeated row",
            LawyerViewModel.MAX_LOADED,
            vm.state.value.clients.map { it.id }.toSet().size
        )
    }

    @Test
    fun twoQuickTapsOnAddWriteOneClient() {
        val vm = LawyerViewModel(ctx)
        settle { !vm.state.value.loading }
        vm.addClient("موكل جديد", "", "") { }
        vm.addClient("موكل جديد", "", "") { }
        settle { Db.lawyer(ctx).search("").size > 0 }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
        assertEquals(
            "ضغطتين = موكل واحد / two taps = one client",
            1,
            Db.lawyer(ctx).search("").size
        )
    }
}
