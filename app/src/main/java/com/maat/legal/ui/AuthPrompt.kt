package com.maat.legal.ui

import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.maat.legal.R
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.SignedInUser

/** The sign-in the app asks for at entry. It cannot be dismissed without an account. */object AuthPrompt {

    fun require(activity: AppCompatActivity, onSignedIn: () -> Unit) {
        val backend = SubmissionService.backend
        if (backend.currentUser() != null) { onSignedIn(); return }
        // الحساب إجباري: مفيش أي مسار بيدخل التطبيق من غير حساب، ولا حتى والإنترنت مقطوع.
        // الشاشة بتفضل مفتوحة وبتقول إن أول تسجيل دخول محتاج إنترنت.
        // The account is mandatory: no path enters the app without one, not even when the phone is
        // offline. The screen stays open and says the first sign-in needs the internet.
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val intro = TextView(activity).apply {
            text = activity.getString(R.string.signin_required)
            setTextAppearance(R.style.Maat_Body)
            isFocusable = true
            contentDescription = text
        }
        val email = EditText(activity).apply {
            tag = "auth_email"; hint = activity.getString(R.string.auth_email); contentDescription = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            minHeight = dp(56); layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity =Gravity.START
        }
        val nameField = EditText(activity).apply {
            tag = "auth_name"; hint = activity.getString(R.string.auth_name); contentDescription = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            minHeight = dp(56)
        }
        val pass = EditText(activity).apply {
            tag = "auth_password"; hint = activity.getString(R.string.auth_password); contentDescription = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            minHeight = dp(56); layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity =Gravity.START
        }
        val msg = TextView(activity).apply {
            tag = "auth_message"; setTextAppearance(R.style.Maat_Body)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE; isFocusable =true
        }
        // الأربع خانات المطلوبة للتسجيل: الاسم، النوع، تاريخ الميلاد، كفيف/مبصر.
        // The four fields a new account must fill: name, gender, birthdate, blind or sighted.
        val genderGroup = RadioGroup(activity).apply {
            tag = "auth_gender"; orientation = RadioGroup.HORIZONTAL
            contentDescription = activity.getString(R.string.auth_gender)
        }
        val maleRadio = RadioButton(activity).apply {
            id = View.generateViewId(); tag = "auth_male"; text =activity.getString(R.string.auth_male)
            contentDescription = activity.getString(R.string.auth_male)
        }
        val femaleRadio = RadioButton(activity).apply {
            id = View.generateViewId(); tag = "auth_female"; text =activity.getString(R.string.auth_female)
            contentDescription = activity.getString(R.string.auth_female)
        }
        genderGroup.addView(maleRadio); genderGroup.addView(femaleRadio)
        val genderLabel = TextView(activity).apply {
            text = activity.getString(R.string.auth_gender); setTextAppearance(R.style.Maat_Body); isFocusable = true
        }

        var birth = ""
        val birthButton = Button(activity).apply {
            tag = "auth_birthdate"; text = activity.getString(R.string.auth_pick_date)
            contentDescription = text; minHeight = dp(56)
        }
        birthButton.setOnClickListener {
            val today = java.util.Calendar.getInstance()
            val dlgDate = android.app.DatePickerDialog(activity, { _, y, m, d ->
                birth = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                birthButton.text = activity.getString(R.string.auth_birthdate_set, birth)
                birthButton.contentDescription = birthButton.text
            }, 2000, 0, 1)
            dlgDate.datePicker.maxDate = today.timeInMillis
            dlgDate.show()
        }

        val sightGroup = RadioGroup(activity).apply {
            tag = "auth_sight"; orientation = RadioGroup.HORIZONTAL
            contentDescription = activity.getString(R.string.auth_sight)
        }
        val blindRadio = RadioButton(activity).apply {
            id = View.generateViewId(); tag = "auth_blind"; text =activity.getString(R.string.auth_blind)
            contentDescription = activity.getString(R.string.auth_blind)
        }
        val sightedRadio = RadioButton(activity).apply {
            id = View.generateViewId(); tag = "auth_sighted"; text =activity.getString(R.string.auth_sighted)
            contentDescription = activity.getString(R.string.auth_sighted)
        }
        sightGroup.addView(blindRadio); sightGroup.addView(sightedRadio)
        val sightLabel = TextView(activity).apply {
            text = activity.getString(R.string.auth_sight); setTextAppearance(R.style.Maat_Body); isFocusable = true
        }

        col.addView(intro); col.addView(nameField); col.addView(email); col.addView(pass)
        col.addView(genderLabel); col.addView(genderGroup)
        col.addView(birthButton)
        col.addView(sightLabel); col.addView(sightGroup)
        col.addView(msg)
        val scroller = ScrollView(activity).apply { addView(col) }
        val dlg = AlertDialog.Builder(activity)
            .setTitle(R.string.auth_title)
            .setView(scroller)
            .setPositiveButton(R.string.auth_login, null)
            .setNeutralButton(R.string.auth_register, null)
            .create()
        dlg.setCancelable(false)
        dlg.show()
        // الإنترنت مقطوع: رسالة واضحة مقروءة بالصوت، والشاشة مش بتتخطى.
        // Offline: a clear line, read aloud, and the screen is never skipped.
        if (!SubmissionService.isOnline(activity)) {
            msg.text = activity.getString(R.string.auth_offline_first)
            com.maat.legal.util.AccessibilityHelper.announce(activity, msg.text.toString())
        }
        fun go(register: Boolean) {
            val e = email.text.toString().trim(); val p = pass.text.toString()
            if (e.isEmpty() || p.isEmpty()) { msg.text =activity.getString(R.string.auth_need_fields); return }
            val n = nameField.text.toString().trim()
            val gender = when (genderGroup.checkedRadioButtonId) {
                maleRadio.id -> "male"
                femaleRadio.id -> "female"
                else -> ""
            }
            val sight = when (sightGroup.checkedRadioButtonId) {
                blindRadio.id -> "blind"
                sightedRadio.id -> "sighted"
                else -> ""
            }
            // التسجيل مش بيكمل غير بالأربعة، والدخول لحساب قديم مش بيتطلبهم.
            // Registration does not continue without all four; signing in to an old account does not ask for them.
            if (register && (n.isEmpty() || gender.isEmpty() || birth.isEmpty() || sight.isEmpty())) {
                msg.text = activity.getString(R.string.auth_need_all)
                return
            }
            if (!SubmissionService.isOnline(activity)) { msg.text =activity.getString(R.string.auth_need_network); return }
            val cb: (Result<SignedInUser>) -> Unit = { r ->
                activity.runOnUiThread {
                    r.fold({
                        val n = nameField.text.toString().trim()
                        val finish = {
                            activity.runOnUiThread {
                                dlg.dismiss(); onSignedIn()

com.maat.legal.lessons.Accounts.sync(activity.applicationContext)
                            }
                        }
                        if (register && n.isNotEmpty()) {
                            backend.setDisplayName(n) {
                                backend.saveProfile(gender, birth, sight) { finish() }
                            }
                        } else finish()
                    }, { msg.text = message(activity, it) })
                }
            }
            if (register) backend.signUp(e, p, cb) else backend.signIn(e, p, cb)
        }
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { go(false) }
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { go(true) }
    }

    private fun message(activity: AppCompatActivity, t: Throwable): String =
        com.maat.legal.ui.AuthMessages.describe(activity, t)
}
