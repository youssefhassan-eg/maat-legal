package com.maat.legal

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.SettingsStore
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.EditProfileActivity
import com.maat.legal.ui.ProfileActivity
import org.junit.After
import org.junit.Assert.assertEquals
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
 * شاشة تعديل الملف الشخصي: الزرار في البروفايل، والتعديل بيتكتب على المستند في فايرستور ويرجع يظهر،
 * والتعديل الناقص بيتمنع وبيقول السبب.
 *
 * The profile edit screen: the button on the profile, an edit that goes to the document in Firestore
 * and shows back, and an incomplete edit that is refused with its reason.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class EditProfileTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = FakeBackend(SignedInUser("u1", "s@example.com", "يوسف"))

    @Before fun setUp() {
        SettingsStore.clear(ctx)
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        fake.user = SignedInUser("u1", "s@example.com", "يوسف")
        fake.accountState = AccountState(
            suspended = false, approvedTeacher = false, requestStatus = null, admin = false,
            gender = "male", name = "يوسف", email = "s@example.com",
            birthdate = "2005-11-22", blind = "blind",
            governorate = "القاهرة", university = "جامعة القاهرة"
        )
        fake.displayName = null
        fake.registered = null
        fake.savedPlace = null
        SubmissionService.backend = fake
        SubmissionService.onlineOverride = true
    }

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        SettingsStore.clear(ctx)
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun view(a: EditProfileActivity, tag: String): View? = a.window.decorView.findViewWithTag(tag)

    @Test fun theProfileScreenHasTheEditButton() {
        val p = Robolectric.buildActivity(ProfileActivity::class.java).setup().get()
        assertEquals("تعديل الملف الشخصي", p.uiState.editLabel)
    }

    @Test fun editingTheNameAndTheUniversityWritesThemAndTheyShowBack() {
        val a = Robolectric.buildActivity(EditProfileActivity::class.java).setup().get()
        // القيم اللي على الشاشة جاية من مستند المستخدم.
        assertEquals("يوسف", (view(a, "auth_name") as EditText).text.toString())
        (view(a, "auth_name") as EditText).setText("يوسف حسن")
        // الجامعة بتتختار من القايمة اللي بيفتحها الزرار.
        (view(a, "edit_university") as Button).performClick()
        val d = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        d.listView.performItemClick(null, 0, d.listView.adapter.getItemId(0))
        (view(a, "edit_save") as Button).performClick()

        assertEquals("الاسم على الحساب", "يوسف حسن", fake.displayName)
        assertEquals("الاسم على مستند المستخدم", "يوسف حسن", fake.registered?.name)
        val place = fake.savedPlace
        assertNotNull("مكان الدراسة اتكتب على المستند", place)
        assertEquals("المحافظة زي ما هي", "القاهرة", place!![0])
        assertTrue("الجامعة اتغيرت لاختيار من القايمة", place[1].isNotEmpty())
        assertEquals("الكلية نص ثابت", "كلية الحقوق", place[2])
        assertTrue("الشاشة اتقفلت بعد الحفظ", a.isFinishing)
    }

    @Test fun anIncompleteEditIsRefusedAndSaysWhy() {
        val a = Robolectric.buildActivity(EditProfileActivity::class.java).setup().get()
        (view(a, "auth_name") as EditText).setText("")
        (view(a, "edit_save") as Button).performClick()
        assertNull("مفيش كتابة للاسم", fake.displayName)
        assertNull("ولا كتابة لمكان الدراسة", fake.savedPlace)
        assertFalse("الشاشة لسه مفتوحة", a.isFinishing)
        val m = (view(a, "edit_message") as TextView).text.toString()
        assertTrue("السبب مكتوب: " + m, m.contains("لازم الاسم"))
    }
}
