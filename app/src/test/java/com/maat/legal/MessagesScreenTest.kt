package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.TeacherMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.channelFlow
import com.maat.legal.ui.MessagesActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** رسايل بتتحفظ في الذاكرة وتتفتح على الشاشة زي ما السحابة بتعمل. / Messages kept in memory and pushed to the screen. */
open class MessageFake(user: SignedInUser?) : FakeBackend(user) {
    val all = ArrayList<TeacherMessage>()
    val sent = ArrayList<TeacherMessage>()

    /** إشارة إن القايمة اتغيرت، وبتبعت لكل اللي بيستمع زي السحابة. */
    /** A signal that the list changed, pushed to whoever listens the way the cloud does. */
    private val changed = MutableSharedFlow<Unit>(extraBufferCapacity = 64)

    fun seed(m: TeacherMessage) { all.add(m); changed.tryEmit(Unit) }

    override suspend fun sendMessage(m: TeacherMessage): Result<String> {
        val id = "m" + (all.size + 1)
        val threadId = m.threadId.ifEmpty { id }
        val stored = m.copy(id = id, threadId = threadId)
        sent.add(stored); all.add(stored)
        changed.tryEmit(Unit)
        return Result.success(threadId)
    }

    override fun watchMyMessages(user: SignedInUser, teacherInbox: Boolean): Flow<Result<List<TeacherMessage>>> = channelFlow {
        // القايمة اللي موجودة بتتبعت أول ما الجمع يبدأ (التستات بتحطّ رسايل في all على طول)، وبعدها
        // كل تغيير بيوصل من live. الجمع بيفضل مفتوح لحد ما الشاشة تتقفل.
        // The list that is already there goes out as soon as collection starts (the tests put messages
        // into all directly), and every change after that arrives from live. Collection stays open until
        // the screen closes.
        trySend(Result.success(all.toList()))
        // كل إشارة بتقرا all نفسها، مش قيمة محفوظة جنبها: التستات بتحط رسايل في all على طول، ولو
        // بعتنا قيمة قديمة كانت هتمسح القايمة اللي لسه بعتناها.
        // Every signal reads all itself, not a value kept beside it: the tests put messages into all
        // directly, and sending a kept value would wipe the list that just went out.
        changed.collect { trySend(Result.success(all.toList())) }
    }

    override suspend fun markMessageRead(id: String): Result<Unit> = Result.success(Unit)
}

/**
 * شاشة الرسائل: المحادثة بتفتح، والرد بيروح لصاحب الرسالة بس، والرد الفاضي ما بيتبعتش.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class MessagesScreenTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val student = SignedInUser("s1", "s@example.com", "منى")
    private val teacher = SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")
    private val fake = MessageFake(teacher)

    init {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
        SubmissionService.backend = fake
        // دليل الطلبة بيتحفظ عشر دقايق، فبيتفرّغ قبل الفحص عشان ما يجيش من فحص تاني.
        // The students' directory is kept for ten minutes, so it is dropped before the check so it
        // never arrives from another one.
        com.maat.legal.lessons.PeopleDirectory.clear()
        // رسالة من الطالبة لصندوق المعلمين، قبل ما الشاشة تفتح.
        // A message from the student to the teachers' inbox, before the screen opens.
        fake.all.add(
            TeacherMessage(
                id = "m1", threadId = "m1",
                fromUid = student.uid, fromEmail = student.email, fromName = student.name,
                toUid = "", toEmail = "", lessonId = "l1",
                body = "ممكن توضيح الدرس؟", sentAt = 1_800_000_000_000L,
                readAt = null, fromTeacher = false, toRole = "teacher"
            )
        )
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<MessagesActivity>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        com.maat.legal.lessons.PeopleDirectory.clear()
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun theTeacherSeesTheStudentMessageAndAnswersOnlyHer() {
        // القائمة فيها المحادثة، وبعنوانها اسم الطالبة.
        // The list holds the conversation, titled with the student's name.
        compose.onNodeWithTag("msg_thread_0").assertExists()
        // علامة «جديد» جوه الصف، والصف نفسه بيتقري كله في وصف واحد، فبنقراها من الشجرة غير المدمجة.
        // The "new" mark sits inside the row, which is read as one description, so it is read from
        // the unmerged tree.
        compose.onNodeWithTag("msg_unread_0", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("msg_thread_0").performClick()

        compose.onNodeWithTag("msg_bubble_0").assertExists()
        compose.onNodeWithTag("msg_reply").performTextReplacement("أكيد، الدرس بيشرح كذا")
        compose.onNodeWithTag("msg_send").performClick()

        assertEquals("one reply went out", 1, fake.sent.size)
        val reply = fake.sent.single()
        // الرد بيروح للطالبة اللي كتبت بس.
        // The reply goes to the student who wrote, and to nobody else.
        assertEquals(student.uid, reply.toUid)
        assertEquals(student.email, reply.toEmail)
        assertEquals("the reply stays in her conversation", "m1", reply.threadId)
        assertTrue("the writer is the teacher", reply.fromTeacher)
    }

    @Test fun anEmptyReplyIsNotSent() {
        compose.onNodeWithTag("msg_thread_0").performClick()
        compose.onNodeWithTag("msg_send").performClick()
        assertEquals("nothing goes out with no text", 0, fake.sent.size)
        assertEquals(ctx.getString(R.string.msg_need_text), compose.activity.uiState.status)
    }
}

/**
 * صندوق إشعارات الطالب: الدرجة والملاحظة بيتقروا، واللي ملوش درجة ولا ملاحظة ما بيظهرش.
 * The student's notifications: the grade and the note are shown, and a submission with neither does
 * not appear.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class NotificationsScreenTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val student = SignedInUser("s1", "s@example.com", "منى")
    private val fake = NoticesFake(student)

    init {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        SubmissionService.backend = fake
    }
    @get:org.junit.Rule val compose =createAndroidComposeRule<com.maat.legal.ui.NotificationsActivity>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun theGradeAndTheTeacherNoteAreShown() {
        compose.onNodeWithTag("notice_row_0").assertExists()
        compose.onNodeWithTag("notice_grade_0").assertExists()
        compose.onNodeWithTag("notice_note_0").assertExists()
        // اللي ملوش درجة ولا ملاحظة ما بياخدش صف.
        // A submission with no grade and no note gets no row.
        compose.onNodeWithTag("notice_row_1").assertDoesNotExist()
        compose.onNodeWithTag("notice_empty").assertDoesNotExist()
    }
}

/** تسليمات الطالب زي ما السحابة بترجّ عها. / The student's submissions as the cloud returns them. */class NoticesFake(user: SignedInUser?) : FakeBackend(user) {
    override fun listMySubmissions(user: SignedInUser, done:(Result<List<com.maat.legal.lessons.SubmissionRow>>) -> Unit) {
        done(
            Result.success(
                listOf(
                    com.maat.legal.lessons.SubmissionRow(
                        docId = "d1", userId = user.uid, lessonId = "l1", email = user.email,
                        essay = "مقال", note = "شغل كويس", answers = emptyList(), essayScore =8,
                        createdAtMillis = 1_800_000_000_000L, gradedAtMillis =1_800_000_100_000L
                    ),
                    com.maat.legal.lessons.SubmissionRow(
                        docId = "d2", userId = user.uid, lessonId = "l2", email = user.email,
                        essay = null, note = null, answers = emptyList(), essayScore = null,
                        createdAtMillis = 1_800_000_000_000L, gradedAtMillis = null
                    )
                )
            )
        )
    }
}
