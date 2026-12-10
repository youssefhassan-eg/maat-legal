package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** الباك إند بيسجّل الكارت اللي بيتبعت، عشان الفحص يشوف مين كتب كارت وبأي مكان. */
/** The backend records the card it is handed, so the test can see who published one and with what place. */
class CardFake(user: SignedInUser?) : FakeBackend(user) {
    /**
     * الكروت اللي اتبعتت: (المعرّف، الاسم، البريد، الكلية). والكارت لازم يروح دليل المعلمين مش دليل
     * الطلبة، عشان كده الكارت الطلابي بيتسجل لوحده هنا.
     *
     * The cards sent: (id, name, address, faculty). The card must go to the teachers' directory, not
     * the student one, so a student card is recorded separately here.
     */
    val cards = mutableListOf<List<String>>()
    val studentCards = mutableListOf<String>()

    override fun publishTeacherCard(user: SignedInUser, faculty: String, done: (Result<Unit>) -> Unit) {
        cards += listOf(user.uid, user.name, user.email, faculty)
        done(Result.success(Unit))
    }

    override fun publishDirectoryCard(
        user: SignedInUser,
        faculty: String,
        university: String,
        done: (Result<Unit>) -> Unit
    ) {
        studentCards += user.uid
        done(Result.success(Unit))
    }
}

/**
 * كارت المعلم بيتكتب في دليل المعلمين عند الدخول، مش لما يفتح قسم التواصل بس: قايمة الطالب بتتكمل
 * لوحدها. وحساب الطالب ما بيكتبش كارت خالص.
 *
 * A teacher's card is written into the teachers' directory at sign-in, not only when they open the
 * contacts section, so the student's list fills by itself. A student's account publishes no card.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class TeacherCardAtSignInTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun clean() {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        clean()
    }

    private fun fake(user: SignedInUser, teacher: Boolean): CardFake {
        clean()
        val f = CardFake(user)
        f.accountState = AccountState(
            suspended = false,
            approvedTeacher = teacher,
            requestStatus = null,
            faculty = "حقوق",
            university = "جامعة القاهرة"
        )
        SubmissionService.backend = f
        SubmissionService.onlineOverride = true
        return f
    }

    @Test fun aTeacherPublishesTheirCardAtSignIn() {
        val f = fake(SignedInUser("t1", "teacher@example.com", "أ. أحمد"), teacher = true)
        Accounts.sync(ctx)
        assertEquals(1, f.cards.size)
        assertEquals(listOf("t1", "أ. أحمد", "teacher@example.com", "حقوق"), f.cards[0])
        assertTrue("الكارت بيروح دليل المعلمين بس / the card goes to the teachers' directory only",
            f.studentCards.isEmpty())
    }

    @Test fun aStudentPublishesNoCard() {
        val f = fake(SignedInUser("s1", "student@example.com", "يوسف"), teacher = false)
        Accounts.sync(ctx)
        assertTrue("الطالب مابينشرش كارت / a student publishes no card: ${f.cards}", f.cards.isEmpty())
    }

    @Test fun aTeacherWhoseDocumentHasNoFacultyKeepsTheLastKnownOneOnTheCard() {
        val f = fake(SignedInUser("t1", "teacher@example.com", "أ. أحمد"), teacher = true)
        // الكاش فيه كلية من قراءة قديمة، والمستند الجديد ناقص: الكارت مايمسحهاش.
        // The cache holds a faculty from an older read and the new document is missing it: the card
        // does not wipe it.
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit()
            .putString("faculty_t1", "اقتصاد وعلوم سياسية")
            .putString("university_t1", "جامعة القاهرة")
            .apply()
        f.accountState = AccountState(suspended = false, approvedTeacher = true, requestStatus = null)
        Accounts.sync(ctx)
        assertEquals(1, f.cards.size)
        assertEquals("اقتصاد وعلوم سياسية", f.cards[0][3])
    }
}
