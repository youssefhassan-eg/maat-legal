package com.maat.legal

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.Db
import com.maat.legal.data.MaatDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * جدول الجلسات على قاعدة البيانات الحقيقية: الإضافة والتعديل والحذف، والترتيب المخزَّن، والترقية من
 * الإصدار ١٠ اللي مالوش جدول جلسات — الموكلين بيفضلوا والجدول بيتضاف.
 *
 * The session table on the real database: adding, editing and deleting, the stored order, and the
 * upgrade from version 10, which has no session table — the clients stay and the table is added.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionStoreTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun resetDatabaseSingletons() {
        val field = MaatDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        (field.get(null) as? MaatDatabase)?.close()
        field.set(null, null)
        Db.reset()
    }

    @Before fun setUp() {
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        com.maat.legal.util.AppExecutors.drain()
        com.maat.legal.data.maatDatabaseFileName =
            "maat_sessions_" + java.util.UUID.randomUUID().toString().replace("-", "") + ".db"
        resetDatabaseSingletons()
    }

    @After fun tearDown() {
        resetDatabaseSingletons()
    }

    @Test fun aSessionIsAddedEditedAndDeleted() {
        val store = Db.lawyer(ctx)
        val id = store.addSession(
            clientName = "أحمد",
            court = "محكمة الجيزة",
            day = "2026-03-01",
            time = "10:00",
            note = "ملاحظة",
            remindMinutes = 60
        )
        assertEquals(1, store.sessions().size)
        assertEquals("أحمد", store.session(id)?.clientName)
        assertEquals(60, store.session(id)?.remindMinutes)

        assertTrue(store.updateSession(id, "أحمد", "محكمة القاهرة", "2026-03-02", "11:30", "", 5))
        assertEquals("2026-03-02", store.session(id)?.day)
        assertEquals("11:30", store.session(id)?.time)
        assertEquals(5, store.session(id)?.remindMinutes)

        store.deleteSession(id)
        assertNull(store.session(id))
        assertEquals(0, store.sessions().size)
    }

    @Test fun sessionsComeBackInDayAndTimeOrder() {
        val store = Db.lawyer(ctx)
        store.addSession("", "ب", "2026-05-02", "09:00", "", 0)
        store.addSession("", "أ", "2026-05-01", "12:00", "", 0)
        store.addSession("", "ج", "2026-05-01", "08:00", "", 0)
        assertEquals(listOf("ج", "أ", "ب"), store.sessions().map { it.court })
    }

    @Test fun upgradingFromVersionTenKeepsTheClientsAndAddsTheTable() {
        val name = com.maat.legal.data.maatDatabaseFileName!!
        val file = ctx.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val old = SQLiteDatabase.openOrCreateDatabase(file, null)
        old.execSQL(
            "CREATE TABLE lawyer_clients (" +
                "id TEXT PRIMARY KEY, name TEXT NOT NULL, name_search TEXT NOT NULL DEFAULT '', " +
                "code TEXT NOT NULL, code_search TEXT NOT NULL DEFAULT '', " +
                "phone TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', " +
                "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)"
        )
        old.execSQL(
            "INSERT INTO lawyer_clients (id, name, name_search, code, code_search, phone, note, " +
                "created_at, updated_at) VALUES ('c1', 'موكل قديم', 'موكلقديم', '123456', '123456', '', '', 1, 1)"
        )
        old.version = 10
        old.close()
        resetDatabaseSingletons()

        val store = Db.lawyer(ctx)
        assertEquals(1, store.search("").size)
        assertEquals("موكل قديم", store.search("").first().name)
        assertEquals(0, store.sessions().size)
        val id = store.addSession("", "محكمة", "2026-06-01", "09:00", "", 0)
        assertEquals(1, store.sessions().size)
        assertEquals(id, store.sessions().first().id)
    }
}
