package com.maat.legal

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.Db
import com.maat.legal.data.MaatDatabase
import com.maat.legal.lawyer.sessions.SessionDraft
import com.maat.legal.ui.SessionViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * ربط الجلسة بملف موكل: الاسم في الجلسة المربوطة هو اسم الملف ومش بيتغيّر، والموكل اللي اتشال من
 * الأرشيف بيسيب الجلسة باسمها من غير ربط، والضغط مرتين على «إضافة» بيعمل جلسة واحدة، وخانة بحث
 * فاضية مش نتيجة بحث.
 *
 * Linking a session to a client file: the name on a linked session is the file's name and does not
 * change, a client removed from the archive leaves the session with its name and no link, two taps
 * on "add" write one session, and an empty search box is not a search result.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionClientLinkTest {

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
            "maat_session_link_" + java.util.UUID.randomUUID().toString().replace("-", "") + ".db"
        resetDatabaseSingletons()
    }

    @After fun tearDown() {
        resetDatabaseSingletons()
    }

    /** بينتظر لحد ما الشرط يتحقق، وهو بينفّذ شغل الخيط الرئيسي وبيكمّل الساعة عشان المؤجّل يشتغل. */
    /** Waits for the condition, running the main thread's work and moving the clock so delayed work runs. */
    private fun settle(timeoutMs: Long = 4000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
            if (condition()) return
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
        assertTrue("الشرط ما اتحققش في الوقت / the condition did not hold in time", condition())
    }

    private fun validDraft() = SessionDraft(
        court = "محكمة الجيزة",
        day = "2026-03-01",
        time = "10:00",
        remindMinutes = 60
    )

    @Test
    fun aLinkedSessionKeepsTheClientsNameAndCannotBeSavedWithAnother() {
        val clientId = Db.lawyer(ctx).addClient("أحمد محمود", "", "")!!
        val vm = SessionViewModel(ctx)
        settle { !vm.state.value.loading }

        vm.pickClient(clientId)
        settle { vm.state.value.selectedClient != null }
        assertEquals("الاسم جه من الملف / the name came from the file", "أحمد محمود", vm.state.value.form.clientName)

        // محاولة كتابة اسم تاني في نفس الجلسة المربوطة.
        // An attempt to write another name on the same linked session.
        vm.onFormChange(vm.state.value.form.copy(clientName = "حد تاني خالص"))
        assertEquals(
            "الاسم في الجلسة المربوطة اسم الملف / a linked session carries the file's name",
            "أحمد محمود",
            vm.state.value.form.clientName
        )
        assertEquals("والربط زي ما هو / the link is unchanged", clientId, vm.state.value.form.clientId)

        vm.onFormChange(
            vm.state.value.form.copy(court = "محكمة الجيزة", day = "2026-03-01", time = "10:00")
        )
        vm.save()
        settle { Db.sessions(ctx).sessions().isNotEmpty() }

        val saved = Db.sessions(ctx).sessions().single()
        assertEquals("الجلسة اتحفظت مربوطة / the session is saved linked", clientId, saved.clientId)
        assertEquals("وباسم الموكل / and with the client's name", "أحمد محمود", saved.clientName)
    }

    @Test
    fun aSessionWhoseClientIsGoneOpensWithItsNameAndNoLink() {
        // صف قديم من نسخة قبل الإصلاح: معرّف موكل مش موجود في الأرشيف.
        // An old row from before the fix: a client id that is not in the archive.
        val clientId = Db.lawyer(ctx).addClient("منى حسن", "", "")!!
        val id = Db.sessions(ctx).add(
            SessionDraft(
                clientId = clientId,
                clientName = "منى حسن",
                court = "محكمة القاهرة",
                day = "2026-04-02",
                time = "09:00"
            )
        )
        MaatDatabase.getInstance(ctx).writableDatabase.execSQL(
            "UPDATE lawyer_sessions SET client_id = ? WHERE id = ?",
            arrayOf("موكل-اتشال", id)
        )
        val vm = SessionViewModel(ctx)
        settle { !vm.state.value.loading }

        vm.startEdit(Db.sessions(ctx).session(id)!!)
        settle { vm.state.value.form.clientId.isEmpty() }

        assertEquals("مفيش ربط ميت في الخانات / no dead link in the fields", "", vm.state.value.form.clientId)
        assertEquals("والاسم فضل زي ما هو / the name stayed", "منى حسن", vm.state.value.form.clientName)
        assertEquals(
            "والشاشة بتقول إن الموكل مش موجود / the screen says the client is gone",
            R.string.session_client_missing,
            vm.state.value.notice
        )

        vm.save()
        settle { Db.sessions(ctx).session(id)!!.clientId.isEmpty() }
        assertEquals("الجلسة المخزَّنة من غير ربط / the stored session has no link", "", Db.sessions(ctx).session(id)!!.clientId)
    }

    @Test
    fun twoQuickTapsOnSaveWriteOneSession() {
        val vm = SessionViewModel(ctx)
        settle { !vm.state.value.loading }
        vm.onFormChange(validDraft())

        vm.save()
        vm.save()
        settle { Db.sessions(ctx).sessions().isNotEmpty() }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))

        assertEquals("ضغطتين = جلسة واحدة / two taps = one session", 1, Db.sessions(ctx).sessions().size)
    }

    @Test
    fun anEmptyClientSearchIsNotTheWholeArchive() {
        Db.lawyer(ctx).addClient("أحمد محمود", "", "")
        Db.lawyer(ctx).addClient("منى حسن", "", "")
        val vm = SessionViewModel(ctx)
        settle { !vm.state.value.loading }

        vm.onClientQueryChange("")
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        assertTrue(
            "خانة فاضية مابتجيبش الأرشيف / an empty box does not return the archive: " +
                vm.state.value.clientMatches.size,
            vm.state.value.clientMatches.isEmpty()
        )

        vm.onClientQueryChange("منى")
        settle { vm.state.value.clientMatches.isNotEmpty() }
        assertEquals("البحث بالاسم بيلاقي / the name search finds", "منى حسن", vm.state.value.clientMatches.first().name)
    }

    @Test
    fun aRenamedClientFileDoesNotChangeTheNameRecordedOnTheSession() {
        val lawyer = Db.lawyer(ctx)
        val clientId = lawyer.addClient("أحمد محمود", "", "")!!
        val sessionId = Db.sessions(ctx).add(
            SessionDraft(
                clientId = clientId,
                clientName = "أحمد محمود",
                court = "محكمة الجيزة",
                day = "2026-06-01",
                time = "10:00"
            )
        )
        // اسم الملف في الأرشيف اتغيّر بعد الجلسة.
        // The archive's name changed after the session was made.
        lawyer.updateClientName(clientId, "أحمد محمود علي", "")

        val vm = SessionViewModel(ctx)
        settle { !vm.state.value.loading }
        vm.startEdit(Db.sessions(ctx).session(sessionId)!!)
        settle { vm.state.value.selectedClient != null }

        assertEquals(
            "الاسم المسجل على الجلسة هو اللي في الخانات / the recorded name is what the fields carry",
            "أحمد محمود",
            vm.state.value.form.clientName
        )
        assertEquals(
            "واسم الملف الحالي معروف للشاشة / the file's current name is there for the screen",
            "أحمد محمود علي",
            vm.state.value.selectedClient!!.name
        )

        vm.onFormChange(vm.state.value.form.copy(note = "ملاحظة جديدة"))
        vm.save()
        settle { Db.sessions(ctx).session(sessionId)!!.note == "ملاحظة جديدة" }
        assertEquals(
            "الحفظ من غير تعديل الاسم بيفضل على الاسم المسجل / saving without an edit keeps the recorded name",
            "أحمد محمود",
            Db.sessions(ctx).session(sessionId)!!.clientName
        )
    }

    @Test
    fun clearingThePickLetsTheNameBeTypedAndSaved() {
        val clientId = Db.lawyer(ctx).addClient("أحمد محمود", "", "")!!
        val vm = SessionViewModel(ctx)
        settle { !vm.state.value.loading }

        vm.pickClient(clientId)
        settle { vm.state.value.selectedClient != null }

        vm.clearClient()
        assertTrue("الاختيار اتشال / the pick is gone", vm.state.value.selectedClient == null)
        vm.onFormChange(
            vm.state.value.form.copy(
                clientName = "سميرة السيد",
                court = "محكمة القاهرة",
                day = "2026-07-01",
                time = "12:00"
            )
        )
        vm.save()
        settle { Db.sessions(ctx).sessions().isNotEmpty() }

        val saved = Db.sessions(ctx).sessions().single()
        assertEquals("الاسم المكتوب بالإيد / the typed name", "سميرة السيد", saved.clientName)
        assertEquals("ومن غير ربط / and no link", "", saved.clientId)
    }

    /**
     * التنبيه اللي مش هيظهر لازم يقول حالته. الإشعارات مقفولة، فالمنبّه بيتظبط والساعة هتصحّي
     * النظام، بس مفيش حاجة هتظهر، والشاشة بتقول كده بدل ما تسيب المحامي مستني تنبيه مش جاي.
     *
     * A reminder that will not show has to say so. With notifications off the alarm is still set and
     * the clock still wakes the system, but nothing appears, and the screen says so instead of
     * leaving the lawyer waiting for a reminder that never comes.
     */
    @Test
    fun aReminderThatCannotShowSaysSoInsteadOfTheSaveFailing() {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        shadowOf(nm).setNotificationsEnabled(false)
        try {
            val vm = SessionViewModel(ctx)
            settle { !vm.state.value.loading }
            val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .format(java.util.Date(System.currentTimeMillis() + 3L * 24 * 60 * 60 * 1000))
            vm.onFormChange(validDraft().copy(day = day))
            vm.save()
            settle { !vm.state.value.saving && vm.state.value.notice != 0 }
            assertEquals(
                "رسالة التنبيه مش رسالة فشل الحفظ / the reminder message, not a failed save",
                R.string.session_saved_no_reminder,
                vm.state.value.notice
            )
            assertEquals("الحفظ مش فشل / the save did not fail", 0, vm.state.value.error)
            assertEquals("الجلسة اتخزنت / the session was stored", 1, Db.sessions(ctx).sessions().size)
        } finally {
            shadowOf(nm).setNotificationsEnabled(true)
        }
    }

    /**
     * مسار فشل الحفظ: لو الكتابة رمت، الشاشة بتقول إن الحفظ فشل، والزرار بيرجع شغال، والجلسة ما
     * بتتسجلش. الجدول بيتشال هنا عشان الفشل يبقى حقيقي مش متظاهر.
     *
     * The save failure path: if the write throws, the screen says the save failed, the button works
     * again, and no session is stored. The table is dropped here so the failure is real, not staged.
     */
    @Test
    fun aFailedSaveSaysSoAndLeavesTheSaveButtonWorking() {
        val vm = SessionViewModel(ctx)
        settle { !vm.state.value.loading }
        vm.onFormChange(validDraft())
        MaatDatabase.getInstance(ctx).writableDatabase.execSQL("DROP TABLE IF EXISTS lawyer_sessions")

        vm.save()
        settle { !vm.state.value.saving && vm.state.value.error != 0 }

        assertEquals(
            "رسالة فشل الحفظ / the failed-save message",
            R.string.session_save_failed,
            vm.state.value.error
        )
        assertEquals("الحفظ مش معلّق / the save is not stuck", false, vm.state.value.saving)
        assertEquals("مفيش رسالة نجاح / no success message", 0, vm.state.value.notice)
    }

    /**
     * بحث اختيار الموكل بيتوقف عند حد، والشاشة بتقول إن دي نتايج بحث مش الأرشيف، عشان المحامي ما
     * يفتكرش إن ده كل موكليه.
     *
     * The client search stops at a bound, and the screen says these are search results rather than
     * the archive, so the lawyer does not think these are all their clients.
     */
    @Test
    fun theClientSearchSaysWhenItStoppedAtItsBound() {
        val lawyer = Db.lawyer(ctx)
        for (i in 1..25) lawyer.insertClient("موكل $i", "S$i", "")
        val vm = SessionViewModel(ctx)
        settle { !vm.state.value.loading }

        vm.onClientQueryChange("موكل")
        settle { vm.state.value.clientMatches.isNotEmpty() }

        assertEquals("الحد / the bound", 20, vm.state.value.clientMatches.size)
        assertTrue("الشاشة بتقول / the screen says so", vm.state.value.clientSearchCapped)
    }

    @Test
    fun pickingAClientThatWentAwaySaysSoWithoutTalkingAboutASave() {
        val vm = SessionViewModel(ctx)
        settle { !vm.state.value.loading }

        vm.pickClient("موكل-مش-موجود")
        settle { vm.state.value.error != 0 }

        assertEquals(
            "الرسالة عن الاختيار مش عن الحفظ / the message is about the pick, not a save",
            R.string.session_client_pick_missing,
            vm.state.value.error
        )
    }

    @Test
    fun clearingThePickKeepsTheRecordedName() {
        val clientId = Db.lawyer(ctx).addClient("أحمد محمود", "", "")!!
        val vm = SessionViewModel(ctx)
        settle { !vm.state.value.loading }

        vm.pickClient(clientId)
        settle { vm.state.value.selectedClient != null }
        vm.clearClient()

        assertEquals("الربط اتفك / the link is gone", "", vm.state.value.form.clientId)
        assertEquals(
            "والاسم المسجل فضل في خانته / the recorded name stayed in its field",
            "أحمد محمود",
            vm.state.value.form.clientName
        )
        assertTrue("والاختيار اتشال / the pick is cleared", vm.state.value.selectedClient == null)
    }

    @Test
    fun deletingAClientUnlinksItsSessionsAndKeepsTheirNames() {
        val lawyer = Db.lawyer(ctx)
        val clientId = lawyer.addClient("أحمد محمود", "", "")!!
        val sessionId = Db.sessions(ctx).add(
            SessionDraft(
                clientId = clientId,
                clientName = "أحمد محمود",
                court = "محكمة الجيزة",
                day = "2026-05-05",
                time = "11:00"
            )
        )

        lawyer.deleteClient(clientId)

        val after = Db.sessions(ctx).session(sessionId)!!
        assertEquals("الربط اتفك / the link is gone", "", after.clientId)
        assertEquals("والاسم فضل / the name stayed", "أحمد محمود", after.clientName)
    }
}
