package com.maat.legal.ui

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import com.maat.legal.R
import com.maat.legal.data.Governorates
import com.maat.legal.data.Universities
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.compose.EditProfileActions
import com.maat.legal.ui.compose.EditProfileScreen
import com.maat.legal.ui.compose.EditProfileUiState
import com.maat.legal.util.AccessibilityHelper
import java.util.Calendar

/**
 * شاشة تعديل الملف الشخصي: الاسم والمحافظة والجامعة والنوع وتاريخ الميلاد وكفيف أو مبصر، والكلية
 * نص ثابت «كلية الحقوق» مش قابل للتعديل. الحفظ بيكتب على مستند المستخدم في فايرستور، والبروفايل
 * بيعيد القراءة لما ترجع فالتعديل بيبان على طول.
 *
 * The edit-profile screen: name, governorate, university, gender, birthdate and blind or sighted, and
 * the faculty is a fixed «كلية الحقوق» line that cannot be edited. Saving writes to the user's
 * Firestore document, and the profile re-reads when you come back so the change shows at once.
 *
 * الشاشة على كومبوز: النشاط بيحمل الحالة والنداءات، والتركيب بيرسم.
 *
 * The screen is Compose: the activity holds the state and the calls, and the composition draws.
 */
class EditProfileActivity : BaseActivity() {

    internal lateinit var state: EditProfileUiState
    internal lateinit var actions: EditProfileActions

    private lateinit var backend: SubmissionBackend
    private lateinit var user: SignedInUser

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.profile_edit)
        backend = SubmissionService.backend
        val me = backend.currentUser()
        if (me == null) { finish(); return }
        user = me
        state = EditProfileUiState(
            intro = getString(R.string.profile_edit_intro),
            nameLabel = getString(R.string.auth_name),
            genderLabel = getString(R.string.auth_gender),
            maleLabel = getString(R.string.auth_male),
            femaleLabel = getString(R.string.auth_female),
            birthLabel = getString(R.string.auth_pick_birthdate),
            birthSetFormat = getString(R.string.auth_birthdate_set),
            sightLabel = getString(R.string.auth_sight),
            blindLabel = getString(R.string.auth_blind),
            sightedLabel = getString(R.string.auth_sighted),
            pickGovernorate = getString(R.string.auth_pick_governorate),
            pickUniversity = getString(R.string.auth_pick_university),
            facultyLine = getString(R.string.auth_faculty_line, getString(R.string.faculty_fixed)),
            saveLabel = getString(R.string.profile_edit_save)
        )
        actions = Actions()
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { EditProfileScreen(state, actions) }
        // القيم اللي على الشاشة بتتقرا من المستند، مش من حالة محلية ناقصة.
        // The values on the screen come from the document, not from an incomplete local state.
        backend.fetchAccount(me) { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.getOrNull()?.let { fill(it) }
            }
        }
    }

    /** بيملا الشاشة بالقيم اللي على المستند. / Fills the screen with the values on the document. */
    private fun fill(doc: AccountState) {
        if (doc.name.isNotBlank()) state.name = doc.name
        when (doc.gender) {
            "male" -> state.gender = "male"
            "female" -> state.gender = "female"
        }
        if (doc.birthdate.isNotBlank()) state.birth = doc.birthdate
        when (doc.blind) {
            "blind" -> state.sight = "blind"
            "sighted" -> state.sight = "sighted"
        }
        if (doc.governorate.isNotBlank()) state.governorate = doc.governorate
        if (doc.university.isNotBlank()) state.university = doc.university
    }

    /**
     * الحفظ: الاسم على الحساب وعلى المستند، والأربعة والمحافظة والجامعة على المستند، والكلية ثابتة.
     * والأربعة إجباريين زي التسجيل — لو واحد فاضي مفيش كتابة والرسالة بتقول السبب.
     */
    private fun commit() {
        if (!formComplete()) { say(getString(R.string.edit_need_fields)); return }
        if (state.governorate.isEmpty() || state.university.isEmpty()) { say(getString(R.string.auth_need_study)); return }
        if (!SubmissionService.isOnline(this)) { say(getString(R.string.auth_need_network)); return }
        state.message = ""
        state.busy = true
        val faculty = getString(R.string.faculty_fixed)
        val updated = user.copy(
            name = state.name,
            gender = state.gender,
            birthdate = state.birth,
            blind = state.sight
        )
        backend.setDisplayName(state.name) {
            // الاسم والأربعة على المستند كمان، مش على الحساب بس، عشان البروفايل يقراهم من المستند.
            // The name and the four go on the document too, not only on the account, so the profile
            // reads them from the document.
            backend.registerUser(updated) {
                backend.saveStudyPlace(state.governorate, state.university, faculty) { place ->
                    runOnUiThread {
                        state.busy = false
                        val bad = place.exceptionOrNull()
                        if (bad != null) {
                            say(AuthMessages.describe(this, bad))
                        } else {
                            AccessibilityHelper.announce(this, getString(R.string.edit_saved))
                            finish()
                        }
                    }
                }
            }
        }
    }

    /** الأربعة الإجباريين. / The four that are required. */
    private fun formComplete(): Boolean =
        state.name.isNotBlank() && state.gender.isNotBlank() &&
            state.birth.isNotBlank() && state.sight.isNotBlank()

    private fun say(text: String) {
        state.message = text
        AccessibilityHelper.announce(this, text)
    }

    /** منتقي تاريخ الميلاد: نفس الحوار اللي الشاشة القديمة كانت بتفتحه. / The birthdate picker, the same dialog as before. */
    private fun pickBirth() {
        val now = Calendar.getInstance()
        val dlg = DatePickerDialog(
            this,
            { _, y, m, d -> state.birth = "%02d/%02d/%04d".format(d, m + 1, y) },
            now.get(Calendar.YEAR) - 18,
            now.get(Calendar.MONTH),
            now.get(Calendar.DAY_OF_MONTH)
        )
        dlg.show()
    }

    /** قايمة اختيار واحدة: بيفتح نافذة فيها الاختيارات ويسلم اللي اتختار. */
    /** One choice list: it opens a window with the options and hands back the pick. */
    private fun choose(title: String, items: List<String>, current: String, onPick: (String) -> Unit) {
        try {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(items.toTypedArray(), items.indexOf(current)) { d, which ->
                    if (which in items.indices) onPick(items[which])
                    d.dismiss()
                }
                .create()
                .show()
        } catch (e: Throwable) { /* قايمة فاضية مش بتوقف التعديل. / An empty list does not stop the edit. */ }
    }

    private inner class Actions : EditProfileActions {
        override fun onNameChange(text: String) { state.name = text }
        override fun onGender(value: String) { state.gender = value }
        override fun onPickBirth() = pickBirth()
        override fun onSight(value: String) { state.sight = value }
        override fun onPickGovernorate() = choose(
            getString(R.string.settings_governorate_heading), Governorates.ALL, state.governorate
        ) { state.governorate = it }
        override fun onPickUniversity() =
            // الجامعة اختيار مستقل تمامًا عن المحافظة: الطالب بيتنسّق في جامعة مش بالضرورة في محافظته.
            // The university is a choice of its own, separate from the governorate.
            choose(getString(R.string.settings_university_heading), Universities.choices(), state.university) {
                state.university = it
            }
        override fun onSave() = commit()
    }
}
