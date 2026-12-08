package com.maat.legal

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.LessonGate
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.LessonActivity
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * شاشة الدرس بتفتح نفس شاشة الدخول المشتركة اللي بيفتحها التطبيق كله، ورسالة فشل الدخول منها
 * بتحتوي على الكود — مفيش نافذة دخول خاصة بالدرس، ومفيش نسخة تانية من ترجمة أخطاء الدخول.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class LessonAuthTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** باك إند بيفشل الدخول بخطأ معروف، عشان كوده يبان في الرسالة. */
    private class FailSignIn(user: SignedInUser?) : FakeBackend(user) {
        override fun signIn(email: String, password: String, done: (Result<SignedInUser>) -> Unit) =
            done(Result.failure(IllegalStateException("boom")))
    }

    @Before fun setUp() {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        SubmissionService.onlineOverride = true
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
    }

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun openLesson(): LessonActivity {
        val id = LessonGate.curriculumLessons(ctx).first { it.available }.lessonId!!
        val i = Intent(ctx, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, id)
        return Robolectric.buildActivity(LessonActivity::class.java, i).setup().get()
    }

    private fun view(a: LessonActivity, tag: String): View? = a.window.decorView.findViewWithTag(tag)

    private fun inDialog(tag: String): View? =
        ShadowDialog.getLatestDialog().window?.decorView?.findViewWithTag(tag)

    /** بينفّذ الرسايل اللي على الطابور الرئيسي لحد ما الوقت يخلص. / Drains the main looper for a while. */
    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
    }

    @Test fun theLessonGateOpensTheSharedSignInScreen() {
        SubmissionService.backend = FakeBackend(null)
        val a = openLesson()
        assertNotNull("البوابة ظاهرة في الدرس", view(a, "gate_button"))
        (view(a, "gate_button") as Button).performClick()
        assertNotNull("شاشة الدخول المشتركة اتفتحت", inDialog("auth_login_button"))
        assertNotNull("وفيها خانة البريد", inDialog("auth_email"))
        // شاشة الدخول وحدها: خانات التسجيل مكانها الشاشة التانية.
        // The sign-in screen on its own: the registration fields belong to the other screen.
        assertNull("مفيش خانة اسم في الدخول", inDialog("auth_name"))
        assertNull("مفيش نوع في الدخول", inDialog("auth_gender"))
    }

    @Test fun aFailedSignInFromTheLessonScreenCarriesTheCode() {
        SubmissionService.backend = FailSignIn(null)
        val a = openLesson()
        (view(a, "gate_button") as Button).performClick()
        (inDialog("auth_email") as EditText).setText("s@example.com")
        (inDialog("auth_password") as EditText).setText("secret1")
        (inDialog("auth_login_button") as Button).performClick()

        val msg = (inDialog("auth_message") as TextView).text.toString()
        assertTrue("الرسالة فيها كود الخطأ: " + msg, msg.contains("(ERROR_UNKNOWN"))
        // واسم الكلاس الخام مكانه اللوج، مش الشاشة اللي بتتقري بصوت عالي.
        // The raw class name belongs in the log, not on a screen that is read aloud.
        assertFalse("ومفيش اسم كلاس خام على الشاشة: " + msg, msg.contains("IllegalStateException"))
        assertNotNull("لسه على البوابة، مفيش دخول", view(a, "gate_button"))
    }

    /**
     * الزائر اللي بيدوس على تاب الدروس بياخد شاشة الدخول المشتركة، والتاب ما بيتفتحش:
     * مفيش طريقة تفتح درس من غير حساب.
     *
     * A guest who taps the lessons tab gets the shared sign-in screen and the tab does not open:
     * there is no way into a lesson without an account.
     */
    @Test fun aGuestTappingTheLessonsTabGetsTheSignInScreen() {
        SubmissionService.backend = FakeBackend(null)
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1200)
        a.openMenu()
        val box = a.findViewById<android.view.ViewGroup>(R.id.drawerItems)
        var tapped = false
        for (i in 0 until box.childCount) {
            val v = box.getChildAt(i)
            if (v.contentDescription?.toString()?.startsWith("اللغة القانونية") == true) {
                v.performClick()
                tapped = true
            }
        }
        assertTrue("تاب الدروس في القائمة", tapped)
        settle(300)
        val lessons = a.supportFragmentManager.findFragmentByTag("lessons")
        assertTrue("الدروس مش معروضة للزائر", lessons == null || lessons.isHidden)
        assertNotNull("شاشة الدخول المشتركة هي اللي اتفتحت", inDialog("auth_login_button"))
    }

    @Test fun aSuccessfulSignInFromTheLessonScreenOpensTheLesson() {
        SubmissionService.backend = FakeBackend(null)
        val a = openLesson()
        (view(a, "gate_button") as Button).performClick()
        (inDialog("auth_email") as EditText).setText("s@example.com")
        (inDialog("auth_password") as EditText).setText("secret1")
        (inDialog("auth_login_button") as Button).performClick()
        assertNull("البوابة اختفت بعد الدخول", view(a, "gate_button"))
    }
}
