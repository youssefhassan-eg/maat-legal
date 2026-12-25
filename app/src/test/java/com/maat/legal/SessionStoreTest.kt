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
        val store = Db.sessions(ctx)
        val id = store.add(
            com.maat.legal.lawyer.sessions.SessionDraft(
                clientName = "أحمد",
                court = "محكمة الجيزة",
                day = "2026-03-01",
                time = "10:00",
                note = "ملاحظة",
                remindMinutes = 60
            )
        )
        assertEquals(1, store.sessions().size)
        assertEquals("أحمد", store.session(id)?.clientName)
        assertEquals(60, store.session(id)?.remindMinutes)

        assertTrue(
            store.update(
                id,
                com.maat.legal.lawyer.sessions.SessionDraft(
                    clientName = "أحمد",
                    court = "محكمة القاهرة",
                    day = "2026-03-02",
                    time = "11:30",
                    remindMinutes = 5
                )
            )
        )
        assertEquals("2026-03-02", store.session(id)?.day)
        assertEquals("11:30", store.session(id)?.time)
        assertEquals(5, store.session(id)?.remindMinutes)

        store.delete(id)
        assertNull(store.session(id))
        assertEquals(0, store.sessions().size)
    }

    @Test fun sessionsComeBackInDayAndTimeOrder() {
        val store = Db.sessions(ctx)
        store.add(com.maat.legal.lawyer.sessions.SessionDraft(court = "ب", day = "2026-05-02", time = "09:00", remindMinutes = 0))
        store.add(com.maat.legal.lawyer.sessions.SessionDraft(court = "أ", day = "2026-05-01", time = "12:00", remindMinutes = 0))
        store.add(com.maat.legal.lawyer.sessions.SessionDraft(court = "ج", day = "2026-05-01", time = "08:00", remindMinutes = 0))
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
        val sessions = Db.sessions(ctx)
        assertEquals(0, sessions.sessions().size)
        val id = sessions.add(
            com.maat.legal.lawyer.sessions.SessionDraft(court = "محكمة", day = "2026-06-01", time = "09:00", remindMinutes = 0)
        )
        assertEquals(1, sessions.sessions().size)
        assertEquals(id, sessions.sessions().first().id)
    }

    @Test fun aSessionKeepsItsClientAfterTheStoreIsReopened() {
        val lawyer = Db.lawyer(ctx)
        val clientId = lawyer.insertClient("منى حسن", "٦٥٤٣٢١", "")!!
        val sessions = Db.sessions(ctx)
        val id = sessions.add(
            com.maat.legal.lawyer.sessions.SessionDraft(
                clientId = clientId,
                clientName = "منى حسن",
                court = "محكمة القاهرة",
                day = "2026-07-01",
                time = "09:30",
                remindMinutes = 60
            )
        )

        // قفل الاتصال وفتحه من جديد: الربط مكتوب في السطر مش في الذاكرة.
        // Close the connection and open it again: the link is written in the row, not held in memory.
        resetDatabaseSingletons()

        val again = Db.sessions(ctx).session(id)
        assertEquals(clientId, again?.clientId)
        assertEquals("منى حسن", again?.clientName)
    }

    @Test fun aSessionWithoutAClientStillWorksAndCanBeLinkedLater() {
        val lawyer = Db.lawyer(ctx)
        val clientId = lawyer.insertClient("سامي", "١١٢٢٣٣", "")!!
        val sessions = Db.sessions(ctx)
        val id = sessions.add(
            com.maat.legal.lawyer.sessions.SessionDraft(
                clientName = "اسم مكتوب بالإيد",
                court = "محكمة",
                day = "2026-07-02",
                time = "10:00",
                remindMinutes = 0
            )
        )
        assertEquals("", sessions.session(id)?.clientId)
        assertEquals("اسم مكتوب بالإيد", sessions.session(id)?.clientName)

        assertTrue(
            sessions.update(
                id,
                com.maat.legal.lawyer.sessions.SessionDraft(
                    clientId = clientId,
                    clientName = "سامي",
                    court = "محكمة",
                    day = "2026-07-02",
                    time = "10:00",
                    remindMinutes = 0
                )
            )
        )
        assertEquals(clientId, sessions.session(id)?.clientId)
        assertEquals("سامي", sessions.session(id)?.clientName)
    }

    @Test fun aDatabaseFromThePreviousBuildKeepsItsSessions() {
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
            "CREATE TABLE lawyer_sessions (" +
                "id TEXT PRIMARY KEY, client_id TEXT NOT NULL DEFAULT '', " +
                "client_name TEXT NOT NULL DEFAULT '', court TEXT NOT NULL DEFAULT '', " +
                "day TEXT NOT NULL, time TEXT NOT NULL, note TEXT NOT NULL DEFAULT '', " +
                "remind_minutes INTEGER NOT NULL DEFAULT 0, " +
                "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)"
        )
        old.execSQL(
            "INSERT INTO lawyer_clients (id, name, name_search, code, code_search, phone, note, " +
                "created_at, updated_at) VALUES ('c9', 'موكل', 'موكل', '999999', '999999', '', '', 1, 1)"
        )
        old.execSQL(
            "INSERT INTO lawyer_sessions (id, client_id, client_name, court, day, time, note, " +
                "remind_minutes, created_at, updated_at) VALUES " +
                "('s9', '', 'موكل قديم', 'محكمة', '2026-08-01', '09:00', '', 0, 1, 1)"
        )
        old.version = MaatDatabase.DB_VERSION
        old.close()
        resetDatabaseSingletons()

        val sessions = Db.sessions(ctx)
        val kept = sessions.session("s9")
        assertEquals("موكل قديم", kept?.clientName)
        assertEquals("", kept?.clientId)
        assertEquals(1, sessions.sessions().size)

        assertTrue(
            sessions.update(
                "s9",
                com.maat.legal.lawyer.sessions.SessionDraft(
                    clientId = "c9",
                    clientName = "موكل",
                    court = "محكمة",
                    day = "2026-08-01",
                    time = "09:00",
                    remindMinutes = 0
                )
            )
        )
        assertEquals("c9", sessions.session("s9")?.clientId)
    }
}
