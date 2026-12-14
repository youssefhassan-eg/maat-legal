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
        fun openPlayer(): LecturePlayerActivity = Robolectric.buildActivity(
            LecturePlayerActivity::class.java,
            android.content.Intent(ctx, LecturePlayerActivity::class.java)
                .putExtra(LecturePlayerActivity.EXTRA_FILE, f.absolutePath)
                .putExtra(LecturePlayerActivity.EXTRA_TITLE, "محاضرة")
                .putExtra(LecturePlayerActivity.EXTRA_DURATION, 600)
        ).setup().get()

        // اللون بيتقاس من البيكسلات اللي اترسمت فعلًا، مش من ثابت في الكود: الشاشة بتترسم في الوضع
        // المطلوب، وبنعدّ بيكسلات الذهب D2B26A في الصورة. لو `CircleControl` خدت `c.accent2`
        // (الأزرق الفاتح 9CC3EE) بدل الذهب، العدّاد بيبقى صفر والتست بيفشل.
        // The colour is measured from the pixels actually drawn, not from a constant in the code: the
        // screen is drawn in the wanted mode and the D2B26A gold pixels are counted in the image. If
        // `CircleControl` took `c.accent2` (the light blue 9CC3EE) instead of the gold, the count is
        // zero and the test fails.
        fun goldPixels(mode: String): Int {
            com.maat.legal.util.ThemeManager.setColour(ctx, com.maat.legal.util.ThemeManager.COLOUR_NAVY)
            com.maat.legal.util.ThemeManager.setMode(ctx, mode)
            val act = openPlayer()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val decor = act.window.decorView
            val w = 1080
            val h = 2000
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, w, h)
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            decor.draw(android.graphics.Canvas(bmp))
            var n = 0
            for (y in 0 until h) {
                for (x in 0 until w) {
                    if (bmp.getPixel(x, y) == 0xFFD2B26A.toInt()) n++
                }
            }
            act.finish()
            return n
        }

        val navy = goldPixels(com.maat.legal.util.ThemeManager.MODE_DARK)
        val light = goldPixels(com.maat.legal.util.ThemeManager.MODE_LIGHT)
        assertTrue("دايرة التشغيل مش ذهبية في الكحلي (بيكسلات ذهب: $navy)", navy > 5000)
        assertTrue("دايرة التشغيل مش ذهبية في الفاتح (بيكسلات ذهب: $light)", light > 5000)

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
        // الشاشة على كومبوز، فالحالة اللي بترسمها هي اللي بتتقري، والأفعال بتتمن اللي الزرار بيعمله.
        // The screen is on Compose, so the state it draws is what is read, and the actions are what
        // the button does.
        assertTrue("الرجوع مالوش اسم", act.ui.backSpoken.isNotBlank())
        assertTrue("التشغيل مالوش اسم", act.ui.playSpoken.isNotBlank())
        assertTrue("التقديم مالوش اسم", act.ui.forwardSpoken.isNotBlank())
        assertTrue("السرعة مالها اسم", act.ui.speedLabel.isNotBlank())
        // زراير التشغيل والرجوع والتقديم دايرة بأيقونة واسم قصير تحتها، فالاسم المسموع كامل
        // واللي مكتوب تحتها اسم قصير؛ زر السرعة اسمه هو اللي مكتوب عليه.
        // Play, back and forward are round buttons with an icon and a short label under it, so the
        // full spoken name is the description; the speed button shows exactly what it says.
        assertTrue("الرجوع مالوش اسم ظاهر", act.ui.backLabel.isNotBlank())
        assertTrue("التشغيل مالوش اسم ظاهر", act.ui.playLabel.isNotBlank())
        assertTrue("التقديم مالوش اسم ظاهر", act.ui.forwardLabel.isNotBlank())
        assertTrue(act.ui.speedLabel.contains("١"))
        act.actions.onSpeed()
        assertTrue("السرعة ماوصلتش ١٫٥: " + act.ui.speedLabel, act.ui.speedLabel.contains("١٫٥"))
        act.actions.onSpeed()
        assertTrue("السرعة ماوصلتش ٢: " + act.ui.speedLabel, act.ui.speedLabel.contains("٢"))
        act.actions.onSpeed()
        assertTrue("السرعة مارجعتش ١: " + act.ui.speedLabel, act.ui.speedLabel.contains("١"))
        assertEquals("٣ محاضرة", act.ui.title)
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
