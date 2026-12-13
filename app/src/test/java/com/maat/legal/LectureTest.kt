package com.maat.legal

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.Lecture
import com.maat.legal.lessons.LectureStore
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.LecturePlayerActivity
import com.maat.legal.ui.LecturesActivity
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A cloud that keeps lecture chunks in memory, with a switch to make one chunk fail. */class LectureFake(user: SignedInUser?) : FakeBackend(user) {
    val audio = HashMap<String, ByteArray>()
    val lectures = mutableListOf<Lecture>()
    var failAtChunk = -1
    var reads = 0
    var publishCalls = 0

    override fun publishLecture(
        title: String,
        audio: ByteArray,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        done: (Result<Lecture>) -> Unit
    ) {
        publishCalls++
        val id = "lec${lectures.size + 1}"
        val total = (audio.size + Lecture.CHUNK_BYTES - 1) / Lecture.CHUNK_BYTES
        this.audio[id] = audio.copyOf()
        for (i in 1..total) onProgress?.invoke(i, total)
        val l = Lecture(id, title, lectures.size + 1, System.currentTimeMillis() +lectures.size, durationSeconds, audio.size.toLong(), total)
        lectures += l
        done(Result.success(l))
    }

    override fun listLectures(done: (Result<List<Lecture>>) -> Unit) =
        done(Result.success(lectures.sortedByDescending { it.createdAtMillis }))

    override fun fetchLectureChunk(lectureId: String, index: Int, done: (Result<ByteArray>) -> Unit) {
        reads++
        if (index == failAtChunk) return done(Result.failure(IllegalStateException("offline")))
        val all = audio[lectureId] ?: return done(Result.failure(IllegalStateException("missing")))
        val from = index * Lecture.CHUNK_BYTES
        if (from >= all.size) return done(Result.failure(IllegalStateException("out of range")))
        done(Result.success(all.copyOfRange(from, minOf(all.size, from +Lecture.CHUNK_BYTES))))
    }

    override fun deleteLecture(id: String, done: (Result<Unit>) -> Unit) {
        lectures.removeAll { it.id == id }; audio.remove(id); done(Result.success(Unit))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class LectureTest {

    // الدور بقى من مستند صلاحية في Firestore، فالكاش بيتظبط قبل كل فحص زي ما بيتظبط عند تسجيل الدخول.
    // The role now comes from a permission document in Firestore, so the cache is seeded before each test the way sign-in seeds it.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var fake: LectureFake

    @Before fun setUp() {
        fake = LectureFake(SignedInUser("t1", TEST_ADMIN_EMAIL, "المعلم"))
        SubmissionService.backend = fake
    }

    @After fun tearDown() {
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
    }

    private fun bytes(size: Int): ByteArray = ByteArray(size) { (it % 251).toByte() }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(20)
        }
        fail("Timed out waiting for $what")
    }

    @Test fun aLectureIsSplitIntoChunksAndComesBackWhole() {
        val data = bytes(1_600_000)
        var published: Lecture? = null
        fake.publishLecture("١ محاضرة", data, 900, null) { r -> published = r.getOrNull() }
        val l = published!!
        assertEquals(3, l.chunkCount)
        assertEquals(data.size.toLong(), l.sizeBytes)

        val store = LectureStore(ctx)
        store.delete(l)
        var file: java.io.File? = null
        store.download(fake, l, onProgress = { _, _ -> }) { r -> file = r.getOrNull() }
        waitFor("the download") { file != null }
        assertArrayEquals(data, file!!.readBytes())
        assertTrue(store.isDownloaded(l))
        assertFalse(store.hasPartial(l))
        store.delete(l)
    }

    @Test fun aDroppedConnectionKeepsWhatWasDownloadedAndResumes() {
        val data = bytes(1_600_000)
        var published: Lecture? = null
        fake.publishLecture("٢ محاضرة", data, 900, null) { r -> published = r.getOrNull() }
        val l = published!!
        val store = LectureStore(ctx)
        store.delete(l)

        fake.failAtChunk = 2
        var failed: Throwable? = null
        store.download(fake, l, onProgress = { _, _ -> }) { r -> failed = r.exceptionOrNull() }
        waitFor("the first failure") { failed != null }
        assertEquals(2, store.doneChunks(l))
        assertTrue(store.hasPartial(l))
        assertFalse(store.isDownloaded(l))
        fake.failAtChunk = -1
        var file: java.io.File? = null
        store.download(fake, l, onProgress = { _, _ -> }) { r -> file = r.getOrNull() }
        waitFor("the resumed download") { file != null }
        assertArrayEquals(data, file!!.readBytes())
        assertTrue(store.isDownloaded(l))
        store.delete(l)
    }

    @Test fun theListShowsNewestFirstWithItsSizeAndLength() {
        fake.publishLecture("١ محاضرة", bytes(700_000), 300, null) { }
        fake.publishLecture("٢ محاضرة", bytes(1_400_000), 600, null) { }
        val act = Robolectric.buildActivity(LecturesActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val second = fake.lectures.last()
        val first = fake.lectures.first()
        // الشاشة بقت Compose، فبنقرا السطور اللي بترسمها بدل الـviews.
        // The screen is Compose now, so we read the lines it draws instead of the views.
        val lineFirst = act.renderedLines["lec_row_${first.id}"].orEmpty()
        val lineSecond = act.renderedLines["lec_row_${second.id}"].orEmpty()
        assertTrue(lineFirst.isNotBlank()); assertTrue(lineSecond.isNotBlank())
        assertTrue(lineFirst.contains("١ محاضرة"))
        assertTrue(lineFirst.contains("ميجابايت"))
        assertTrue(lineFirst.contains("دقيقة"))
        // Newest is listed first: compare their order as drawn.
        assertTrue(act.renderedOrder.indexOf(second.id) < act.renderedOrder.indexOf(first.id))

        // The one action on the card names the size before anything is downloaded.
        val dl = act.renderedActions["lec_action_${first.id}"].orEmpty()
        assertTrue(dl.isNotBlank())
        assertTrue(act.renderedLines["lec_detail_${first.id}"].orEmpty().contains("ميجابايت"))
    }

    @Test fun thePlayCircleIsGoldInBothLooks() {
        val f = java.io.File(ctx.filesDir, "lecture_navy.m4a").apply { writeBytes(bytes(1000)) }
        fun openPlayer(): Button {
            val act = Robolectric.buildActivity(
                LecturePlayerActivity::class.java,
                android.content.Intent(ctx, LecturePlayerActivity::class.java)
                    .putExtra(LecturePlayerActivity.EXTRA_FILE, f.absolutePath)
                    .putExtra(LecturePlayerActivity.EXTRA_TITLE, "محاضرة")
                    .putExtra(LecturePlayerActivity.EXTRA_DURATION, 600)
            ).setup().get()
            return act.findViewById<View>(android.R.id.content).findViewWithTag<Button>("player_play")!!
        }
        fun circle(b: Button): Int =
            ((b.background as? android.graphics.drawable.GradientDrawable)?.color?.defaultColor) ?: 0

        // زرار التشغيل بياخد ذهب السمة في النسختين (D2B26A): الأزرق الفاتح اللي كان في الكحلي
        // كان بره بالِت التطبيق، وملف تصميم سميرة مابيحددش لون أزرق لزرار التشغيل.
        // The play circle takes the theme's gold in both looks (D2B26A): the light blue it had in navy
        // was outside the app's palette, and Samira's design file names no blue for it.
        com.maat.legal.util.ThemeManager.setColour(ctx, com.maat.legal.util.ThemeManager.COLOUR_NAVY)
        com.maat.legal.util.ThemeManager.setMode(ctx, com.maat.legal.util.ThemeManager.MODE_DARK)
        assertEquals(0xFFD2B26A.toInt(), circle(openPlayer()))

        com.maat.legal.util.ThemeManager.setMode(ctx, com.maat.legal.util.ThemeManager.MODE_LIGHT)
        assertEquals(0xFFD2B26A.toInt(), circle(openPlayer()))

        // ونرجع الافتراضي (كحلي داكن) عشان التيستات اللي بعده.
        // Back to the default (navy, dark) so the tests after this one see it.
        com.maat.legal.util.ThemeManager.setColour(ctx, com.maat.legal.util.ThemeManager.COLOUR_NAVY)
        com.maat.legal.util.ThemeManager.setMode(ctx, com.maat.legal.util.ThemeManager.MODE_DARK)
    }

    @Test fun thePlayerHasFourNamedControlsAndAWorkingSpeedCycle() {
        val f = java.io.File(ctx.filesDir, "lecture_test.m4a").apply { writeBytes(bytes(1000)) }
        val act = Robolectric.buildActivity(
            LecturePlayerActivity::class.java,
            android.content.Intent(ctx, LecturePlayerActivity::class.java)
                .putExtra(LecturePlayerActivity.EXTRA_FILE, f.absolutePath)
                .putExtra(LecturePlayerActivity.EXTRA_TITLE, "٣ محاضرة")
                .putExtra(LecturePlayerActivity.EXTRA_DURATION, 900)
        ).setup().get()
        val root = act.findViewById<View>(android.R.id.content)
        for (tag in listOf("player_back10", "player_play", "player_forward10", "player_speed")) {
            val b = root.findViewWithTag<Button>(tag)
            assertNotNull("missing $tag", b)
            assertTrue("$tag has no spoken name", b!!.contentDescription.isNotBlank())
            // زراير التشغيل والرجوع والتقديم بقت دايرة بأيقونة واسم قصير تحتها، فالاسم المسموع
            // هو الوصف الكامل، واللي مكتوب تحتها اسم قصير. زر السرعة اسمه هو اللي مكتوب عليه.
            // Play, back and forward are round buttons with an icon and a short label, so the full
            // spoken name lives in the description while a short label sits under the icon; the
            // speed button still shows exactly what it says.
            if (tag == "player_speed") assertEquals(b.text.toString(), b.contentDescription.toString())
            else assertTrue("$tag has no visible label", b.text.isNotBlank())
        }
        val speed = root.findViewWithTag<Button>("player_speed")
        assertTrue(speed!!.text.toString().contains("١"))
        speed.performClick()
        assertTrue(speed.text.toString().contains("١٫٥"))
        speed.performClick()
        assertTrue(speed.text.toString().contains("٢"))
        speed.performClick()
        assertTrue(speed.text.toString().contains("١"))
        val heading = root.findViewWithTag<TextView>("player_heading")
        assertEquals("٣ محاضرة", heading!!.text.toString())
    }

    @Test fun aStudentSeesNoDeleteButtonAndTheTeacherDoes() {
        fake.publishLecture("٤ محاضرة", bytes(700_000), 300, null) { }
        val l = fake.lectures.first()
        val teacherAct = Robolectric.buildActivity(LecturesActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(teacherAct.renderedActions.containsKey("lec_delete_${l.id}"))

        fake.user = SignedInUser("s1", "student@example.com")
        val studentAct = Robolectric.buildActivity(LecturesActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse(studentAct.renderedActions.containsKey("lec_delete_${l.id}"))
        assertTrue(studentAct.renderedActions.containsKey("lec_action_${l.id}"))
    }

    @Test fun anEmptyListSaysSoInsteadOfShowingNothing() {
        val act = Robolectric.buildActivity(LecturesActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val empty = act.renderedLines["lec_empty"].orEmpty()
        assertTrue(empty.isNotBlank())
    }
}
