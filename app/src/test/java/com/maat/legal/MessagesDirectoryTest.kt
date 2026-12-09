package com.maat.legal

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.AccessCode
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.PeopleDirectory
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.TeacherMessage
import com.maat.legal.lessons.UserRow
import com.maat.legal.ui.MessagesActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * الدليل زي السحابة: الحسابات كلها، وفيها حساب معلم بيتشال من القايمة.
 * The directory as the cloud has it: every account, with a teacher account that is taken out of the list.
 */
class DirectoryFake(user: SignedInUser?) : MessageFake(user) {
    val people = ArrayList<UserRow>()
    /** عدد مرات قراءة الدليل: الفحص بيتأكد إنها صفر لحساب مش معلم. */
    /** How many times the directory was read: the check makes sure it is zero for a non-teacher. */
    var userReads = 0
    var teacherReads = 0
    override fun adminListUsers(done: (Result<List<UserRow>>) -> Unit) {
        userReads++
        done(Result.success(people.toList()))
    }
    override fun adminListTeacherEmails(done: (Result<Set<String>>) -> Unit) {
        teacherReads++
        done(Result.success(setOf(TEST_ADMIN_EMAIL, "teacher2@example.com")))
    }
}

/**
 * قايمة رسايل المعلم: كل الطلبة بيظهروا مش المحادثات بس، والبحث بيلاقي واحد بالاسم، والرسالة
 * بتروح لصاحب الصف اللي اتفتح، وجوه المحادثة فيه زرار مكالمة بوصف فيه اسم اللي بترن عليه.
 *
 * A teacher's messages list: every student shows, not only the conversations; the search finds one by
 * name; the message goes to the person whose row was opened; and inside a conversation there is a call
 * button whose description names the person it rings.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class MessagesDirectoryTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val teacher = SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")
    private val fake = DirectoryFake(teacher)

    init {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
        // الدليل بيتحفظ عشر دقايق، فبيتفرّغ قبل كل فحص عشان كل فحص يشوف اللي هو حاطه.
        // The directory is kept for ten minutes, so it is dropped before each check so that each one
        // sees what it set.
        PeopleDirectory.clear()
        SubmissionService.backend = fake
        fake.people.addAll((1..10).map {
            UserRow(
                uid = "s$it",
                email = "s$it@example.com",
                name = "طالب رقم $it",
                suspended = false,
                lastSeenMillis = null
            )
        })
        // حساب معلم لسه ما اتضافش لمجموعة المعلمين: نوع كوده بيقول إنه معلم، فما يظهرش كطالب.
        // A teacher account whose document is not in the teachers collection yet: its code type says
        // it is a teacher, so it does not show as a student.
        fake.people.add(
            UserRow(
                uid = "t9",
                email = "newteacher@example.com",
                name = "معلم جديد",
                suspended = false,
                lastSeenMillis = null,
                codeType = AccessCode.TYPE_TEACHER,
                code = "T-9"
            )
        )
        // واحدة من الطلبة عندها محادثة قايمة، والباقي لأ.
        // One of the students has a conversation already, and the rest do not.
        fake.all.add(
            TeacherMessage(
                id = "m1", threadId = "m1",
                fromUid = "s1", fromEmail = "s1@example.com", fromName = "طالب رقم 1",
                toUid = "", toEmail = "", lessonId = "",
                body = "ممكن توضيح الدرس؟", sentAt = 1_800_000_000_000L,
                readAt = null, fromTeacher = false, toRole = "teacher"
            )
        )
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<MessagesActivity>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        PeopleDirectory.clear()
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** اللي قارئ الشاشة بيقوله على العنصر ده. / What the screen reader says on this element. */
    private fun said(tag: String): String =
        compose.onNodeWithTag(tag).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()

    @Test fun everyStudentIsListedAndATeacherAccountIsNot() {
        // عشرة صفوف: المحادثة القايمة الأول، وبعدها التسعة اللي مالهمش محادثة.
        // Ten rows: the existing conversation first, then the nine with no conversation.
        assertEquals("row for the conversation plus one per student", 10, compose.activity.uiState.rows.size)
        compose.onNodeWithTag("msg_thread_0").assertExists()
        compose.onNodeWithTag("msg_thread_9").assertExists()
        assertTrue(
            "the teacher account is not a student",
            compose.activity.uiState.rows.none { it.uid == "t9" }
        )
        // الصف اللي مالوش محادثة بيتقري باسمه بس، من غير نقط فاضية.
        // A row with no conversation is read with its name only, with no empty dots.
        assertEquals("طالب رقم 10", said("msg_thread_1"))
        // والقايمة طويلة، فالبحث ظهر.
        // The list is long, so the search showed.
        compose.onNodeWithTag("msg_search").assertExists()
    }

    @Test fun theSearchNarrowsByNameAndTheMessageGoesToTheStudentWhoWasOpened() {
        compose.onNodeWithTag("msg_search").performTextReplacement("طالب رقم 7")
        assertEquals("one student with that name", 1, compose.activity.uiState.rows.size)
        compose.onNodeWithTag("msg_thread_0").performClick()
        compose.onNodeWithTag("msg_reply").performTextReplacement("أهلاً بيك")
        compose.onNodeWithTag("msg_send").performClick()

        assertEquals("one message went out", 1, fake.sent.size)
        val sent = fake.sent.single()
        assertEquals("the message goes to the student whose row was opened", "s7", sent.toUid)
        assertEquals("and to his own address", "s7@example.com", sent.toEmail)
        assertTrue("the writer is the teacher", sent.fromTeacher)
    }

    @Test fun aSearchThatFindsNobodySaysSo() {
        compose.onNodeWithTag("msg_search").performTextReplacement("مفيش طالب كده")
        assertTrue(compose.activity.uiState.rows.isEmpty())
        compose.onNodeWithTag("msg_empty").assertExists()
        assertEquals(ctx.getString(R.string.msg_search_empty), said("msg_empty"))
    }

    @Test fun theConversationCarriesAVoiceCallButtonThatNamesTheStudent() {
        compose.onNodeWithTag("msg_thread_0").performClick()
        compose.onNodeWithTag("msg_call").assertExists()
        val description = said("msg_call")
        assertTrue("the call button says who it rings: $description", description.contains("طالب رقم 1"))
        assertTrue("and it says it is a voice call: $description", description.contains("مكالمة صوتية"))
        // والمحادثة اللي لسه ما اتفتحتش مع حد معروف مالهاش زرار مكالمة في القايمة.
        // And the list itself has no call button, only an open conversation with a known person does.
        compose.activity.actions.onBack()
        compose.onNodeWithTag("msg_call").assertDoesNotExist()
        assertFalse("no call from the list", compose.activity.uiState.canCall)
    }
}
