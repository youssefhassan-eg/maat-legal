package com.maat.legal.ui

import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.maat.legal.R
import com.maat.legal.data.Governorates
import com.maat.legal.util.Autofill
import com.maat.legal.data.SettingsStore
import com.maat.legal.data.Universities
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService

/**
 * شاشة إنشاء الحساب وحدها، وشاشة تكميل بيانات حساب جوجل. الشاشتين بياخدوا نفس الأربعة: الاسم
 * والنوع وتاريخ الميلاد وكفيف أو مبصر، وفي التسجيل معاهم البريد وكلمة المرور.
 *
 * The account-creation screen on its own, and the screen that completes a Google account's details.
 * Both take the same four: the name, the gender, the birthdate and blind or sighted, and registration
 * also takes the address and the password.
 */
object AuthRegisterPrompt {

    /** الخانات الأربعة المشتركة بين التسجيل وتكميل بيانات حساب جوجل. */
    /** The four fields shared by registration and by completing a Google account's details. */
    internal class ProfileFields(
        activity: AppCompatActivity,
        dp: (Int) -> Int,
        nameValue: String,
        genderValue: String = "",
        birthValue: String = "",
        sightValue: String = ""
    ) {

        val nameField = EditText(activity).apply {
            tag = "auth_name"; hint = activity.getString(R.string.auth_name); contentDescription = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            minHeight = dp(56)
            setText(nameValue)
            // خانة الاسم بتتقبل الملء كاسم شخص. / The name field fills as a person's name.
            Autofill.name(this)
        }
        val genderLabel = TextView(activity).apply {
            text = activity.getString(R.string.auth_gender); setTextAppearance(R.style.Maat_Body)
            isFocusable = true; contentDescription = text
        }
        val genderGroup = RadioGroup(activity).apply {
            tag = "auth_gender"; orientation = RadioGroup.HORIZONTAL
            contentDescription = activity.getString(R.string.auth_gender)
        }
        val maleRadio = RadioButton(activity).apply {
            id = View.generateViewId(); tag = "auth_male"; text = activity.getString(R.string.auth_male)
            contentDescription = activity.getString(R.string.auth_male)
        }
        val femaleRadio = RadioButton(activity).apply {
            id = View.generateViewId(); tag = "auth_female"; text = activity.getString(R.string.auth_female)
            contentDescription = activity.getString(R.string.auth_female)
        }
        /** تاريخ الميلاد بصيغة yyyy-mm-dd، وفاضي لحد ما يتختار. / The birthdate as yyyy-mm-dd, empty until it is picked. */
        var birth = ""
        val birthButton = Button(activity).apply {
            tag = "auth_birthdate"; text = activity.getString(R.string.auth_pick_date)
            contentDescription = text; minHeight = dp(56)
        }
        val sightLabel = TextView(activity).apply {
            text = activity.getString(R.string.auth_sight); setTextAppearance(R.style.Maat_Body)
            isFocusable = true; contentDescription = text
        }
        val sightGroup = RadioGroup(activity).apply {
            tag = "auth_sight"; orientation = RadioGroup.HORIZONTAL
            contentDescription = activity.getString(R.string.auth_sight)
        }
        val blindRadio = RadioButton(activity).apply {
            id = View.generateViewId(); tag = "auth_blind"; text = activity.getString(R.string.auth_blind)
            contentDescription = activity.getString(R.string.auth_blind)
        }
        val sightedRadio = RadioButton(activity).apply {
            id = View.generateViewId(); tag = "auth_sighted"; text = activity.getString(R.string.auth_sighted)
            contentDescription = activity.getString(R.string.auth_sighted)
        }

        init {
            genderGroup.addView(maleRadio)
            genderGroup.addView(femaleRadio)
            sightGroup.addView(blindRadio)
            sightGroup.addView(sightedRadio)
            // اللي على المستند بيتحط في مكانه: الحساب الناقص بيتكمّل على الموجود بدل ما الطالب
            // يعيد كتابة اللي عنده أصلاً.
            // What the document already carries is put in place: an incomplete account is completed on
            // top of it instead of asking the student to type it again.
            if (genderValue == "male") maleRadio.isChecked = true
            else if (genderValue == "female") femaleRadio.isChecked = true
            if (sightValue == "blind") blindRadio.isChecked = true
            else if (sightValue == "sighted") sightedRadio.isChecked = true
            if (birthValue.isNotEmpty()) {
                birth = birthValue
                birthButton.text = activity.getString(R.string.auth_birthdate_set, birth)
                birthButton.contentDescription = birthButton.text
            }
            birthButton.setOnClickListener {
                val today = java.util.Calendar.getInstance()
                val picker = android.app.DatePickerDialog(activity, { _, y, m, d ->
                    birth = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                    birthButton.text = activity.getString(R.string.auth_birthdate_set, birth)
                    birthButton.contentDescription = birthButton.text
                }, 2000, 0, 1)
                picker.datePicker.maxDate = today.timeInMillis
                picker.show()
            }
        }

        fun name(): String = nameField.text.toString().trim()

        fun gender(): String = when (genderGroup.checkedRadioButtonId) {
            maleRadio.id -> "male"
            femaleRadio.id -> "female"
            else -> ""
        }

        fun sight(): String = when (sightGroup.checkedRadioButtonId) {
            blindRadio.id -> "blind"
            sightedRadio.id -> "sighted"
            else -> ""
        }

        /** الأربعة كلها موجودة. / All four are filled in. */
        fun complete(): Boolean = name().isNotEmpty() && gender().isNotEmpty() && birth.isNotEmpty() && sight().isNotEmpty()

        /** الخانات بترتيب قراءتها على الشاشة. / The fields in the order they are read on the screen. */
        fun views(): List<View> = listOf(nameField, genderLabel, genderGroup, birthButton, sightLabel, sightGroup)
    }

    /** قايمة اختيار واحدة: بيفتح نافذة فيها الاختيارات ويسلم اللي اتختار. */
    /** A single-choice list: opens a window with the choices and hands back the one picked. */
    private fun choose(
        activity: AppCompatActivity,
        title: String,
        items: List<String>,
        current: String,
        onPick: (String) -> Unit
    ) {
        try {
            val labels = items.toTypedArray()
            val dlg = AlertDialog.Builder(activity)
                .setTitle(title)
                .setSingleChoiceItems(labels, items.indexOf(current)) { d, which ->
                    if (which in items.indices) onPick(items[which])
                    d.dismiss()
                }
                .create()
            dlg.show()
        } catch (e: Throwable) { /* قايمة فاضية مش بتوقف التسجيل. / An empty list does not stop registration. */ }
    }

    fun showRegister(activity: AppCompatActivity, onSignedIn: () -> Unit) {
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val intro = TextView(activity).apply {
            text = activity.getString(R.string.auth_register_intro)
            setTextAppearance(R.style.Maat_Body); isFocusable = true; contentDescription = text
        }
        val email = EditText(activity).apply {
            tag = "auth_email"; hint = activity.getString(R.string.auth_email); contentDescription = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            minHeight = dp(56); layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.START
        }
        val pass = EditText(activity).apply {
            tag = "auth_password"; hint = activity.getString(R.string.auth_password); contentDescription = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            minHeight = dp(56); layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.START
        }
        // خانة البريد وخانة الكلمة بيتقبلوا الملء، والاسم جوه `ProfileFields` فوق.
        // The address and the password accept autofill here, and the name does inside `ProfileFields`.
        Autofill.email(email)
        Autofill.password(pass)
        // زرار إظهار وإخفاء الكلمة جنب الخانة، ووصفه بيتغير مع الحالة.
        // The show/hide button sits beside the field, and its description follows the state.
        val passToggle = Button(activity).apply {
            tag = "auth_password_toggle"; minHeight = dp(56); minWidth = dp(56)
        }
        PasswordToggle.attach(activity, pass, passToggle)
        val passRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        passRow.addView(pass, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        passRow.addView(passToggle, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val fields = ProfileFields(activity, { v: Int -> dp(v) }, "")
        val msg = TextView(activity).apply {
            tag = "auth_message"; setTextAppearance(R.style.Maat_Body)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE; isFocusable = true
        }
        // المحافظة والجامعة هنا في التسجيل، والكلية وصف ثابت للتطبيق كله مش سؤال.
        // The governorate and the university are here, in registration, and the faculty is a fixed
        // label for the whole app, not a question.
        var governorate = ""
        var university = ""
        val facultyFixed = activity.getString(R.string.faculty_fixed)
        val govButton = Button(activity).apply {
            tag = "auth_governorate"; text = activity.getString(R.string.auth_pick_governorate)
            contentDescription = text; minHeight = dp(56)
        }
        val uniButton = Button(activity).apply {
            tag = "auth_university"; text = activity.getString(R.string.auth_pick_university)
            contentDescription = text; minHeight = dp(56)
        }
        val facultyLine = TextView(activity).apply {
            tag = "auth_faculty"; text = activity.getString(R.string.auth_faculty_line, facultyFixed)
            setTextAppearance(R.style.Maat_Body); isFocusable = true; contentDescription = text
        }
        govButton.setOnClickListener {
            choose(activity, activity.getString(R.string.settings_governorate_heading), Governorates.ALL, governorate) { chosen ->
                governorate = chosen
                govButton.text = chosen
                govButton.contentDescription = chosen
                // الجامعة بتتبع المحافظة: جامعة من محافظة تانية بتتشال معاها.
                // The university follows the governorate: one outside it is dropped with it.
                val u = Universities.named(university)
                if (u != null && u.governorate != chosen) {
                    university = ""
                    uniButton.text = activity.getString(R.string.auth_pick_university)
                    uniButton.contentDescription = uniButton.text
                }
            }
        }
        uniButton.setOnClickListener {
            if (governorate.isEmpty()) {
                AuthPrompt.say(activity, msg, activity.getString(R.string.auth_pick_governorate_first))
                return@setOnClickListener
            }
            // «خريج» أول اختيار في نفس قايمة جامعات المحافظة، زي ما كان في الإعدادات.
            // "Graduate" is the first choice in the same list of the governorate's universities, as
            // it was in the settings.
            val list = listOf(Universities.GRADUATE) + Universities.inGovernorate(governorate).map { it.name }
            choose(activity, activity.getString(R.string.settings_university_heading), list, university) { chosen ->
                university = chosen
                uniButton.text = chosen
                uniButton.contentDescription = chosen
            }
        }
        val create = Button(activity).apply {
            tag = "auth_create_account"; text = activity.getString(R.string.auth_create_account)
            contentDescription = text; minHeight = dp(56)
        }
        val back = Button(activity).apply {
            tag = "auth_back_to_login"; text = activity.getString(R.string.auth_back_to_login)
            contentDescription = text; minHeight = dp(56)
        }
        col.addView(intro); col.addView(email); col.addView(passRow)
        for (v in fields.views()) col.addView(v)
        col.addView(govButton); col.addView(uniButton); col.addView(facultyLine)
        col.addView(msg); col.addView(create); col.addView(back)
        val dlg = AlertDialog.Builder(activity)
            .setTitle(R.string.auth_register_title)
            .setView(ScrollView(activity).apply { addView(col) })
            .create()
        AuthPrompt.shown(activity, dlg)
        fields.nameField.requestFocus()

        create.setOnClickListener {
            val e = email.text.toString().trim()
            val p = pass.text.toString()
            if (e.isEmpty() || p.isEmpty()) { AuthPrompt.say(activity, msg, AuthPrompt.needFields(activity)); return@setOnClickListener }
            // التسجيل مش بيكمل غير بالأربعة. / Registration does not continue without all four.
            if (!fields.complete()) { AuthPrompt.say(activity, msg, activity.getString(R.string.auth_need_all)); return@setOnClickListener }
            // المحافظة والجامعة جزء من التسجيل دلوقتي، فمفيش حساب من غيرهم.
            // The governorate and the university are part of registration now, so no account without them.
            if (governorate.isEmpty() || university.isEmpty()) {
                AuthPrompt.say(activity, msg, activity.getString(R.string.auth_need_study)); return@setOnClickListener
            }
            if (!SubmissionService.isOnline(activity)) {
                AuthPrompt.say(activity, msg, activity.getString(R.string.auth_need_network)); return@setOnClickListener
            }
            msg.text = ""
            create.isEnabled = false
            val backend = SubmissionService.backend
            backend.signUp(e, p) { r ->
                activity.runOnUiThread {
                    create.isEnabled = true
                    r.fold({
                        backend.setDisplayName(fields.name()) {
                            backend.saveProfile(fields.gender(), fields.birth, fields.sight()) { saved ->
                                val bad = saved.exceptionOrNull()
                                if (bad != null) {
                                    activity.runOnUiThread {
                                        AuthPrompt.say(activity, msg, AuthMessages.describe(activity, bad))
                                    }
                                    return@saveProfile
                                }
                                // المحافظة والجامعة بيتكتبوا على المستند مرة واحدة من هنا، والكلية ثابتة.
                                // The governorate and the university go on the document once, from
                                // here, and the faculty is fixed.
                                backend.saveStudyPlace(governorate, university, facultyFixed) { place ->
                                    activity.runOnUiThread {
                                        val fail = place.exceptionOrNull()
                                        if (fail != null) {
                                            AuthPrompt.say(activity, msg, AuthMessages.describe(activity, fail))
                                        } else {
                                            // ونفس القيم على الجهاز، عشان الدليل وملف الطالب يقرأوها.
                                            // The same values on the device, so the directory and the
                                            // student file read them.
                                            SettingsStore.saveLocal(
                                                activity,
                                                SettingsStore.load(activity).copy(
                                                    governorate = governorate,
                                                    university = university,
                                                    faculty = facultyFixed
                                                )
                                            )
                                            AuthPrompt.finish(activity, dlg, onSignedIn)
                                        }
                                    }
                                }
                            }
                        }
                    }, { t -> AuthPrompt.say(activity, msg, AuthMessages.describe(activity, t)) })
                }
            }
        }

        back.setOnClickListener {
            dlg.dismiss()
            AuthPrompt.showSignIn(activity, onSignedIn)
        }
    }

    /**
     * حساب جوجل بيدخل من غير الستة، والشاشة دي بتجمعهم قبل ما التطبيق يفتح: النوع مستخدم في كل نص
     * موجّه للمستخدم، وتاريخ الميلاد وكفيف أو مبصر جزء من ملفه، والمحافظة والجامعة زي التسجيل
     * بالبريد بالظبط، والكلية نص ثابت.
     *
     * A Google account signs in without the six, and this screen collects them before the app opens:
     * the gender drives every string addressed to the user, the birthdate and blind or sighted are
     * part of the file, and the governorate and the university are exactly as in email registration,
     * with the faculty as a fixed label.
     */
    fun showProfile(
        activity: AppCompatActivity,
        user: SignedInUser,
        state: com.maat.legal.lessons.AccountState? = null,
        onSignedIn: () -> Unit
    ) {
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val intro = TextView(activity).apply {
            text = activity.getString(R.string.auth_profile_intro)
            setTextAppearance(R.style.Maat_Body); isFocusable = true; contentDescription = text
        }
        // النوع وتاريخ الميلاد وكفيف/مبصر من مستند الحساب: الحساب اللي جاي من جوجل ناقص المحافظة
        // بس، فمش منطقي نطلب منه الأربعة من الأول.
        // The gender, birthdate and blind/sighted come from the account document: the account arriving
        // from Google is missing only the governorate, so asking for the four again makes no sense.
        val fields = ProfileFields(
            activity, { v: Int -> dp(v) }, user.name.ifBlank { state?.name.orEmpty() },
            state?.gender.orEmpty(), state?.birthdate.orEmpty(), state?.blind.orEmpty()
        )
        val msg = TextView(activity).apply {
            tag = "auth_message"; setTextAppearance(R.style.Maat_Body)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE; isFocusable = true
        }
        val save = Button(activity).apply {
            tag = "auth_profile_save"; text = activity.getString(R.string.auth_profile_save)
            contentDescription = text; minHeight = dp(56)
        }
        // المحافظة والجامعة زي شاشة التسجيل بالظبط: الكلية نص ثابت، والجامعة بتتبع المحافظة.
        // The governorate and the university exactly as on the registration screen: the faculty is a
        // fixed label, and the university follows the governorate.
        var governorate = ""
        var university = ""
        val facultyFixed = activity.getString(R.string.faculty_fixed)
        val govButton = Button(activity).apply {
            tag = "auth_profile_governorate"; text = activity.getString(R.string.auth_pick_governorate)
            contentDescription = text; minHeight = dp(56)
        }
        val uniButton = Button(activity).apply {
            tag = "auth_profile_university"; text = activity.getString(R.string.auth_pick_university)
            contentDescription = text; minHeight = dp(56)
        }
        val facultyLine = TextView(activity).apply {
            tag = "auth_profile_faculty"; text = activity.getString(R.string.auth_faculty_line, facultyFixed)
            setTextAppearance(R.style.Maat_Body); isFocusable = true; contentDescription = text
        }
        govButton.setOnClickListener {
            choose(activity, activity.getString(R.string.settings_governorate_heading), Governorates.ALL, governorate) { chosen ->
                governorate = chosen
                govButton.text = chosen
                govButton.contentDescription = chosen
                // الجامعة بتتبع المحافظة: جامعة من محافظة تانية بتتشال معاها.
                // The university follows the governorate: one outside it is dropped with it.
                val u = Universities.named(university)
                if (u != null && u.governorate != chosen) {
                    university = ""
                    uniButton.text = activity.getString(R.string.auth_pick_university)
                    uniButton.contentDescription = uniButton.text
                }
            }
        }
        uniButton.setOnClickListener {
            if (governorate.isEmpty()) {
                AuthPrompt.say(activity, msg, activity.getString(R.string.auth_pick_governorate_first))
                return@setOnClickListener
            }
            // «خريج» أول اختيار في نفس قايمة جامعات المحافظة، زي شاشة التسجيل.
            // "Graduate" is the first choice in the same list of the governorate's universities, as on
            // the registration screen.
            val list = listOf(Universities.GRADUATE) + Universities.inGovernorate(governorate).map { it.name }
            choose(activity, activity.getString(R.string.settings_university_heading), list, university) { chosen ->
                university = chosen
                uniButton.text = chosen
                uniButton.contentDescription = chosen
            }
        }
        col.addView(intro)
        for (v in fields.views()) col.addView(v)
        col.addView(govButton); col.addView(uniButton); col.addView(facultyLine)
        col.addView(msg); col.addView(save)
        val dlg = AlertDialog.Builder(activity)
            .setTitle(R.string.auth_profile_title)
            .setView(ScrollView(activity).apply { addView(col) })
            .create()
        AuthPrompt.shown(activity, dlg)
        fields.nameField.requestFocus()

        save.setOnClickListener {
            if (!fields.complete()) {
                AuthPrompt.say(activity, msg, activity.getString(R.string.auth_need_all_profile)); return@setOnClickListener
            }
            // المحافظة والجامعة جزء من الحساب دلوقتي، فمفيش دخول من غيرهم.
            // The governorate and the university are part of the account now, so there is no entry
            // without them.
            if (governorate.isEmpty() || university.isEmpty()) {
                AuthPrompt.say(activity, msg, activity.getString(R.string.auth_need_study)); return@setOnClickListener
            }
            if (!SubmissionService.isOnline(activity)) {
                AuthPrompt.say(activity, msg, activity.getString(R.string.auth_need_network)); return@setOnClickListener
            }
            msg.text = ""
            save.isEnabled = false
            val backend = SubmissionService.backend
            backend.setDisplayName(fields.name()) {
                backend.saveProfile(fields.gender(), fields.birth, fields.sight()) { saved ->
                    val bad = saved.exceptionOrNull()
                    if (bad != null) {
                        activity.runOnUiThread {
                            save.isEnabled = true
                            AuthPrompt.say(activity, msg, AuthMessages.describe(activity, bad))
                        }
                        return@saveProfile
                    }
                    // المحافظة والجامعة بيتكتبوا على المستند زي التسجيل بالبريد، والكلية ثابتة.
                    // The governorate and the university go on the document as in email registration,
                    // and the faculty is fixed.
                    backend.saveStudyPlace(governorate, university, facultyFixed) { place ->
                        activity.runOnUiThread {
                            save.isEnabled = true
                            val fail = place.exceptionOrNull()
                            if (fail != null) {
                                AuthPrompt.say(activity, msg, AuthMessages.describe(activity, fail))
                            } else {
                                // ونفس القيم على الجهاز، عشان الدليل وملف الطالب يقرأوها.
                                // The same values on the device, so the directory and the student file
                                // read them.
                                SettingsStore.saveLocal(
                                    activity,
                                    SettingsStore.load(activity).copy(
                                        governorate = governorate,
                                        university = university,
                                        faculty = facultyFixed
                                    )
                                )
                                AuthPrompt.finish(activity, dlg, onSignedIn)
                            }
                        }
                    }
                }
            }
        }
    }
}
