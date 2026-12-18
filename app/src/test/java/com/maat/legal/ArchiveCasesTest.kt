package com.maat.legal

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.Db
import com.maat.legal.data.MaatDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * أرشيف الموكلين على قاعدة البيانات الحقيقية: نوع القضية بيتحفظ وبيتعدّل، ورقم القضية بيوصل لصاحبه
 * بالبحث، والترقية من الإصدار ١١ بتضيف خانة النوع والقضايا المحفوظة بتفضل مكانها.
 *
 * The client archive on the real database: the case type is saved and edited, a case number reaches
 * its owner through the search, and the upgrade from version 11 adds the type field while the saved
 * cases stay where they are.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArchiveCasesTest {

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
            "maat_cases_" + java.util.UUID.randomUUID().toString().replace("-", "") + ".db"
        resetDatabaseSingletons()
    }

    @After fun tearDown() {
        resetDatabaseSingletons()
    }

    @Test fun aCaseTypeIsSavedAndEdited() {
        val store = Db.lawyer(ctx)
        val client = store.insertClient("أحمد", "١٢٣٤٥٦", "")!!
        val caseId = store.addCase(
            client,
            com.maat.legal.lawyer.CaseDraft(
                title = "خلاف إيجار",
                caseType = "مدني",
                court = "محكمة الجيزة",
                number = "١٢٣٤/٢٠٢٦"
            )
        )
        assertEquals("مدني", store.caseFile(caseId)?.caseType)
        assertEquals("مدني", store.cases(client).first().caseType)

        assertTrue(
            store.updateCase(
                caseId,
                com.maat.legal.lawyer.CaseDraft(
                    title = "خلاف إيجار",
                    caseType = "إيجارات",
                    court = "محكمة الجيزة",
                    number = "١٢٣٤/٢٠٢٦",
                    description = "شرح",
                    note = "ملاحظة"
                )
            )
        )
        assertEquals("إيجارات", store.caseFile(caseId)?.caseType)
        assertEquals("شرح", store.caseFile(caseId)?.description)
    }

    @Test fun aCaseNumberFindsItsClientInEitherDigitForm() {
        val store = Db.lawyer(ctx)
        val client = store.insertClient("منى", "٦٥٤٣٢١", "")!!
        store.addCase(
            client,
            com.maat.legal.lawyer.CaseDraft(
                title = "قضية", caseType = "جنائي", court = "محكمة", number = "١٢٣٤/٢٠٢٦"
            )
        )
        val other = store.insertClient("سامي", "١١١٢٢٢", "")!!
        store.addCase(
            other,
            com.maat.legal.lawyer.CaseDraft(
                title = "قضية تانية", caseType = "مدني", court = "محكمة", number = "٩٩٩٩/٢٠٢٥"
            )
        )

        assertEquals(listOf("منى"), store.search("1234").map { it.name })
        assertEquals(listOf("منى"), store.search("١٢٣٤").map { it.name })
        assertEquals(listOf("منى"), store.search("1234/2026").map { it.name })
        assertEquals(listOf("سامي"), store.search("9999").map { it.name })
        assertEquals(listOf("منى"), store.search("منى").map { it.name })
    }

    @Test fun upgradingFromElevenAddsTheCaseTypeAndKeepsTheCases() {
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
            "CREATE TABLE lawyer_cases (" +
                "id TEXT PRIMARY KEY, client_id TEXT NOT NULL, title TEXT NOT NULL, " +
                "court TEXT NOT NULL DEFAULT '', case_number TEXT NOT NULL DEFAULT '', " +
                "description TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', " +
                "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)"
        )
        old.execSQL(
            "INSERT INTO lawyer_clients (id, name, name_search, code, code_search, phone, note, " +
                "created_at, updated_at) VALUES ('c1', 'موكل قديم', 'موكلقديم', '123456', '123456', '', '', 1, 1)"
        )
        old.execSQL(
            "INSERT INTO lawyer_cases (id, client_id, title, court, case_number, description, note, " +
                "created_at, updated_at) VALUES ('k1', 'c1', 'قضية قديمة', 'محكمة', '555', 'شرح', 'ملاحظة', 1, 1)"
        )
        old.version = 11
        old.close()
        resetDatabaseSingletons()

        val store = Db.lawyer(ctx)
        val kept = store.caseFile("k1")
        assertEquals("قضية قديمة", kept?.title)
        assertEquals("", kept?.caseType)
        assertEquals("شرح", kept?.description)

        assertTrue(
            store.updateCase(
                "k1",
                com.maat.legal.lawyer.CaseDraft(
                    title = "قضية قديمة",
                    caseType = "تجاري",
                    court = "محكمة",
                    number = "555",
                    description = "شرح",
                    note = "ملاحظة"
                )
            )
        )
        assertEquals("تجاري", store.caseFile("k1")?.caseType)
        assertEquals(listOf("موكل قديم"), store.search("555").map { it.name })
    }
}
