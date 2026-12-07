package com.maat.legal.ui

import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.maat.legal.R
import com.maat.legal.data.Governorates
import com.maat.legal.data.SettingsStore
import com.maat.legal.data.Universities
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.util.AccessibilityHelper

/**
 * شاشة تعديل الملف الشخصي: الاسم والمحافظة والجامعة والنوع وتاريخ الميلاد وكفيف أو مبصر، والكلية
 * نص ثابت «كلية الحقوق» مش قابل للتعديل. الحفظ بيكتب على مستند المستخدم في فايرستور، والبروفايل
 * بيعيد القراءة لما ترجع فالتعديل بيبان على طول.
 *
 * The profile edit screen: the name, the governorate, the university, the gender, the birthdate and
 * blind or sighted, with the faculty as fixed text ("Faculty of Law") that cannot be edited. Saving
 * writes to the user document in Firestore, and the profile reads it again on the way back, so the
 * edit shows at once.
 */
class EditProfileActivity : BaseActivity() {

    private var governorate = ""
    private var university = ""

    private lateinit var msg: TextView
    private lateinit var save: Button
    private lateinit var govButton: Button
    private lateinit var uniButton: Button
    private lateinit var fields: AuthRegisterPrompt.ProfileFields
    private lateinit var user: SignedInUser

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.profile_edit)
        val backend = SubmissionService.backend
        val me = backend.currentUser()
        if (me == null) { finish(); return }
        user = me
        build(backend)
        // القيم اللي على الشاشة بتتقرا من المستند، مش من حالة محلية ناقصة.
        // The values on the screen come from the document, not from an incomplete local state.
        backend.fetchAccount(me) { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.getOrNull()?.let { fill(it) }
            }
        }
    }

    private fun build(backend: SubmissionBackend) {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(24))
        }
        val local = SettingsStore.load(this)
        governorate = local.governorate
        university = local.university

        val intro = TextView(this).apply {
            text = getString(R.string.profile_edit_intro)
            setTextAppearance(R.style.Maat_Body); isFocusable = true; contentDescription = text
        }
        fields = AuthRegisterPrompt.ProfileFields(this, { v: Int -> dp(v) }, user.name)
        govButton = Button(this).apply {
            tag = "edit_governorate"
            text = governorate.ifBlank { getString(R.string.auth_pick_governorate) }
            contentDescription = text; minHeight = dp(56)
        }
        uniButton = Button(this).apply {
            tag = "edit_university"
            text = university.ifBlank { getString(R.string.auth_pick_university) }
            contentDescription = text; minHeight = dp(56)
        }
        // الكلية نص ثابت للتطبيق كله، مش اختيار ومش قابل للتعديل.
        // The faculty is a fixed label for the whole app, not a choice and not editable.
        val facultyLine = TextView(this).apply {
            tag = "edit_faculty"
            text = getString(R.string.auth_faculty_line, getString(R.string.faculty_fixed))
            setTextAppearance(R.style.Maat_Body); isFocusable = true; contentDescription = text
        }
        msg = TextView(this).apply {
            tag = "edit_message"; setTextAppearance(R.style.Maat_Body)
            accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE; isFocusable = true
        }
        save = Button(this).apply {
            tag = "edit_save"; text = getString(R.string.profile_edit_save)
            contentDescription = text; minHeight = dp(56)
        }

        govButton.setOnClickListener {
            choose(getString(R.string.settings_governorate_heading), Governorates.ALL, governorate) { chosen ->
                governorate = chosen
                govButton.text = chosen
                govButton.contentDescription = chosen
                // الجامعة بتتبع المحافظة: جامعة من محافظة تانية بتتشال معاها.
                // The university follows the governorate: one outside it is dropped with it.
                val u = Universities.named(university)
                if (u != null && u.governorate != chosen) {
                    university = ""
                    uniButton.text = getString(R.string.auth_pick_university)
                    uniButton.contentDescription = uniButton.text
                }
            }
        }
        uniButton.setOnClickListener {
            if (governorate.isEmpty()) {
                say(getString(R.string.auth_pick_governorate_first)); return@setOnClickListener
            }
            val list = listOf(Universities.GRADUATE) + Universities.inGovernorate(governorate).map { it.name }
            choose(getString(R.string.settings_university_heading), list, university) { chosen ->
                university = chosen
                uniButton.text = chosen
                uniButton.contentDescription = chosen
            }
        }
        save.setOnClickListener { commit(backend) }

        col.addView(intro)
        for (v in fields.views()) col.addView(v)
        col.addView(govButton); col.addView(uniButton); col.addView(facultyLine)
        col.addView(msg); col.addView(save)
        setContentView(ScrollView(this).apply { addView(col) })
        fields.nameField.requestFocus()
    }

    /** بيملا الشاشة بالقيم اللي على المستند. / Fills the screen with the values on the document. */
    private fun fill(doc: AccountState) {
        if (doc.name.isNotBlank()) fields.nameField.setText(doc.name)
        when (doc.gender) {
            "male" -> fields.maleRadio.isChecked = true
            "female" -> fields.femaleRadio.isChecked = true
        }
        if (doc.birthdate.isNotBlank()) {
            fields.birth = doc.birthdate
            fields.birthButton.text = getString(R.string.auth_birthdate_set, doc.birthdate)
            fields.birthButton.contentDescription = fields.birthButton.text
        }
        when (doc.blind) {
            "blind" -> fields.blindRadio.isChecked = true
            "sighted" -> fields.sightedRadio.isChecked = true
        }
        if (doc.governorate.isNotBlank()) {
            governorate = doc.governorate
            govButton.text = governorate
            govButton.contentDescription = governorate
        }
        if (doc.university.isNotBlank()) {
            university = doc.university
            uniButton.text = university
            uniButton.contentDescription = university
        }
    }

    /**
     * الحفظ: الاسم على الحساب وعلى المستند، والأربعة والمحافظة والجامعة على المستند، والكلية ثابتة.
     * والأربعة إجباريين زي التسجيل — لو واحد فاضي مفيش كتابة والرسالة بتقول السبب.
     *
     * Saving: the name on the account and on the document, the four plus the governorate and the
     * university on the document, with the faculty fixed. The four are mandatory as in registration
     * — with one empty nothing is written and the line says why.
     */
    private fun commit(backend: SubmissionBackend) {
        if (!fields.complete()) { say(getString(R.string.edit_need_fields)); return }
        if (governorate.isEmpty() || university.isEmpty()) { say(getString(R.string.auth_need_study)); return }
        if (!SubmissionService.isOnline(this)) { say(getString(R.string.auth_need_network)); return }
        msg.text = ""
        save.isEnabled = false
        val faculty = getString(R.string.faculty_fixed)
        val updated = user.copy(
            name = fields.name(),
            gender = fields.gender(),
            birthdate = fields.birth,
            blind = fields.sight()
        )
        backend.setDisplayName(fields.name()) {
            // الاسم والأربعة على المستند كمان، مش على الحساب بس، عشان البروفايل يقراهم من المستند.
            // The name and the four go on the document too, not only on the account, so the profile
            // reads them from the document.
            backend.registerUser(updated) {
                backend.saveStudyPlace(governorate, university, faculty) { place ->
                    runOnUiThread {
                        save.isEnabled = true
                        val bad = place.exceptionOrNull()
                        if (bad != null) {
                            say(AuthMessages.describe(this, bad))
                        } else {
                            SettingsStore.saveLocal(
                                this,
                                SettingsStore.load(this).copy(
                                    governorate = governorate, university = university, faculty = faculty
                                )
                            )
                            AccessibilityHelper.announce(this, getString(R.string.edit_saved))
                            finish()
                        }
                    }
                }
            }
        }
    }

    private fun say(text: String) {
        msg.text = text
        AccessibilityHelper.announce(this, text)
    }

    /** قايمة اختيار واحدة: بيفتح نافذة فيها الاختيارات ويسلم اللي اتختار. */
    /** A single-choice list: opens a window with the choices and hands back the one picked. */
    private fun choose(title: String, items: List<String>, current: String, onPick: (String) -> Unit) {
        try {
            val dlg = androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(items.toTypedArray(), items.indexOf(current)) { d, which ->
                    if (which in items.indices) onPick(items[which])
                    d.dismiss()
                }
                .create()
            dlg.show()
        } catch (e: Throwable) { /* قايمة فاضية مش بتوقف التعديل. / An empty list does not stop the edit. */ }
    }
}
