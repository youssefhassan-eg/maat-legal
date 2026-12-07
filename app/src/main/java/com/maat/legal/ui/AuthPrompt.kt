package com.maat.legal.ui

import android.content.Intent
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.maat.legal.R
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.Autofill
import com.maat.legal.util.GenderText

/**
 * شاشة الدخول وحدها: خانة واحدة بتقبل البريد أو كود الطالب، وباسوردها، وزرار «دخول» وزرار «نسيت كلمة
 * المرور». تحتها «أو»، وبعدها زرار الدخول بجوجل وزرار إنشاء حساب اللي بيفتح شاشته. الشاشة إجبارية
 * ومش بتتقفل، ومفيش فيها أي خانة من خانات التسجيل: الاسم والنوع وتاريخ الميلاد وكفيف أو مبصر مكانهم
 * شاشة إنشاء الحساب، ومرة واحدة.
 *
 * The sign-in screen on its own: one field that takes the address or the student code, its password,
 * a "sign in" button and a "forgot the password" button. Under it "or", then the Google button and the
 * button that opens the account-creation screen. The screen is mandatory and never closes, and it
 * carries none of the registration fields: the name, the gender, the birthdate and blind or sighted
 * belong to the account-creation screen, once.
 */
object AuthPrompt {

    /**
     * النافذة المفتوحة ومنعها، عشان `require` متنادش عليها مرتين وتفتح نافذتين فوق بعض. ومربوطة
     * بالنشاط: لو النشاط اتعاد بناؤه، الشاشة الجديدة بتفتح نافذتها بدل ما تتقفل عليها.
     *
     * The window that is open and the activity it belongs to, so `require` cannot open a second one
     * on top of it. It is tied to the activity: when the activity is rebuilt, the new one opens its
     * own window instead of being shut out.
     */
    @Volatile private var openIn: java.lang.ref.WeakReference<AppCompatActivity>? = null

    /**
     * النافذة المفتوحة نفسها. القفل بيتقفل لما النافذة دي بالذات تتقفل، مش لما أي نافذة تتقفل:
     * رسالة إغلاق نافذة قديمة بتوصل بعد ما النافذة الجديدة تتسجل، فلو القفل اتقفل بيها كانت
     * النافذة الجديدة فضلت من غير حارس، وأي `onResume` كان بيفتح نافذة دخول تانية فوقها.
     *
     * The open window itself. The guard is cleared when this window closes, not when any window
     * closes: an older window's dismiss message arrives after the new one has registered, and
     * clearing the guard on it left the new window unguarded, so any `onResume` opened a second
     * sign-in window on top of it.
     */
    @Volatile private var openDlg: java.lang.ref.WeakReference<AlertDialog>? = null

    fun require(activity: AppCompatActivity, onSignedIn: () -> Unit) {
        val backend = SubmissionService.backend
        if (backend.currentUser() != null) { onSignedIn(); return }
        if (openIn?.get() === activity) return
        showSignIn(activity, onSignedIn)
    }

    /** نتيجة شاشة جوجل بترجع للنشاط، والنشاط بيسلمها هنا. / Google's answer comes back to the activity, which hands it here. */
    fun onActivityResult(activity: AppCompatActivity, requestCode: Int, resultCode: Int, data: Intent?): Boolean =
        AuthGoogle.onActivityResult(activity, requestCode, resultCode, data)

    /** يعرض النافذة ويسجل إنها مفتوحة، والقفل بيرجع لما تتقفل. / Shows the window, marks it open, and clears that when it closes. */
    internal fun shown(activity: AppCompatActivity, dlg: AlertDialog) {
        dlg.setCancelable(false)
        // الإغلاق بيتقفل على النافذة دي بالذات: نافذة قديمة اتقفلت قبل كده ورسالتها لسه في الطابور
        // مش بتلغي حارس النافذة اللي اتفتحت بعدها.
        // The dismissal is tied to this window: an older window dismissed just before, whose message
        // is still queued, does not clear the guard of the window opened after it.
        dlg.setOnDismissListener {
            if (openDlg?.get() === dlg) {
                openIn = null
                openDlg = null
            }
        }
        openIn = java.lang.ref.WeakReference(activity)
        openDlg = java.lang.ref.WeakReference(dlg)
        dlg.show()
    }

    /** رسالة على الشاشة، ومقروءة بالصوت: الفشل لازم يقول سببه، مش يتسجل في اللوج بس. */
    /** A line on the screen, read aloud: a failure has to say its reason, not only sit in the log. */
    internal fun say(activity: AppCompatActivity, msg: TextView, text: String) {
        msg.text = text
        AccessibilityHelper.announce(activity, text)
    }

    /** يقفل الشاشة ويدخل التطبيق، وبعدها بيزامن الحساب من السحابة. */
    /** Closes the screen and opens the app, then syncs the account from the cloud. */
    internal fun finish(activity: AppCompatActivity, dlg: AlertDialog, onSignedIn: () -> Unit) {
        dlg.dismiss()
        onSignedIn()
        Accounts.sync(activity.applicationContext)
    }

    /**
     * صيغة الخطاب في رسائل الدخول: المؤنث لو آخر نوع معروف على الجهاز مؤنث، والمذكر هو الاحتياطي.
     * الدخول بيحصل قبل ما الحساب يتحمّل، فمفيش مستند نقرا منه النوع هنا.
     *
     * The form of address in the sign-in messages: the feminine when the last gender known on this
     * device is feminine, with the masculine as the fallback. Signing in happens before the account
     * loads, so there is no document to read the gender from here.
     */
    internal fun needFields(activity: AppCompatActivity): String =
        activity.getString(
            if (Accounts.genderLast(activity) == GenderText.FEMALE) R.string.auth_need_fields_female
            else R.string.auth_need_fields
        )

    fun showSignIn(activity: AppCompatActivity, onSignedIn: () -> Unit) {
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
        // الخانة بتقبل الاتنين: البريد أو كود الطالب. الكود معرّف مش باسورد، والتحويل بيحصل تحت.
        // The field takes both: the address or the student code. The code is an identifier, not a
        // password, and the turning happens below.
        val email = EditText(activity).apply {
            tag = "auth_email"; hint = activity.getString(R.string.auth_login_id); contentDescription = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            minHeight = dp(56); layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.START
        }
        val pass = EditText(activity).apply {
            tag = "auth_password"; hint = activity.getString(R.string.auth_password); contentDescription = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            minHeight = dp(56); layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.START
        }
        // الخانتين بيتقبلوا الملء من مدير كلمات المرور: من غير الوصف ده النظام مش بيعرض اقتراح.
        // The two fields accept autofill from the password manager: without this the system offers nothing.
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
        val msg = TextView(activity).apply {
            tag = "auth_message"; setTextAppearance(R.style.Maat_Body)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE; isFocusable = true
        }
        val login = Button(activity).apply {
            tag = "auth_login_button"; text = activity.getString(R.string.auth_login)
            contentDescription = text; minHeight = dp(56)
        }
        // «أو» فاصل مسموع بين الدخول بالبريد والدخول بجوجل، ومش زرار.
        // "Or" is a spoken divider between the address sign-in and Google, and it is not a button.
        val orLine = TextView(activity).apply {
            tag = "auth_or"; text = activity.getString(R.string.auth_or)
            setTextAppearance(R.style.Maat_Body); isFocusable = true
            gravity = Gravity.CENTER; contentDescription = text
        }
        val forgot = Button(activity).apply {
            tag = "auth_forgot"; text = activity.getString(R.string.auth_forgot)
            contentDescription = text; minHeight = dp(56)
        }
        val google = Button(activity).apply {
            tag = "auth_google"; text = activity.getString(R.string.auth_google)
            contentDescription = text; minHeight = dp(56)
        }
        val register = Button(activity).apply {
            tag = "auth_register_open"; text = activity.getString(R.string.auth_register)
            contentDescription = text; minHeight = dp(56)
        }
        col.addView(intro); col.addView(email); col.addView(passRow); col.addView(msg)
        col.addView(login); col.addView(forgot); col.addView(orLine); col.addView(google); col.addView(register)
        val dlg = AlertDialog.Builder(activity)
            .setTitle(R.string.auth_title)
            .setView(ScrollView(activity).apply { addView(col) })
            .create()
        shown(activity, dlg)
        // التركيز على أول خانة: قارئ الشاشة بيبدأ من البريد مش من أول الصفحة.
        // Focus on the first field: the screen reader starts at the address, not at the top of the page.
        email.requestFocus()
        // الإنترنت مقطوع: رسالة واضحة مقروءة بالصوت، والشاشة مش بتتخطى.
        // Offline: a clear line, read aloud, and the screen is never skipped.
        if (!SubmissionService.isOnline(activity)) {
            say(activity, msg, activity.getString(R.string.auth_offline_first))
        }

        login.setOnClickListener {
            val typed = email.text.toString().trim()
            val p = pass.text.toString()
            if (typed.isEmpty() || p.isEmpty()) { say(activity, msg, needFields(activity)); return@setOnClickListener }
            if (!SubmissionService.isOnline(activity)) {
                say(activity, msg, activity.getString(R.string.auth_need_network)); return@setOnClickListener
            }
            msg.text = ""
            login.isEnabled = false
            val backend = SubmissionService.backend
            // الدخول نفسه بالإيميل والباسورد دايمًا. لو اللي مكتوب كود طالب، بيتحوّل لإيميل صاحبه
            // الأول من الفهرس، وبعدها نفس الدخول.
            // The sign-in itself is always by address and password. When a student code is typed, it is
            // turned into its owner's address first from the index, then the same sign-in runs.
            fun enter(address: String) {
                backend.signIn(address, p) { r ->
                    activity.runOnUiThread {
                        login.isEnabled = true
                        r.fold({ finish(activity, dlg, onSignedIn) }, { t -> say(activity, msg, AuthMessages.describe(activity, t)) })
                    }
                }
            }
            if (typed.contains("@")) { enter(typed); return@setOnClickListener }
            backend.resolveStudentCode(typed) { r ->
                activity.runOnUiThread {
                    val address = r.getOrNull()
                    if (address.isNullOrBlank()) {
                        login.isEnabled = true
                        val bad = r.exceptionOrNull() ?: IllegalStateException(com.maat.legal.lessons.AccessCode.NOT_FOUND)
                        say(activity, msg, AuthMessages.describeCodeLookup(activity, bad))
                    } else enter(address)
                }
            }
        }

        forgot.setOnClickListener { askReset(activity, email.text.toString().trim()) }

        register.setOnClickListener {
            dlg.dismiss()
            AuthRegisterPrompt.showRegister(activity, onSignedIn)
        }

        google.setOnClickListener {
            if (!SubmissionService.isOnline(activity)) {
                say(activity, msg, activity.getString(R.string.auth_need_network)); return@setOnClickListener
            }
            say(activity, msg, activity.getString(R.string.auth_google_working))
            google.isEnabled = false
            AuthGoogle.signIn(activity) { r ->
                activity.runOnUiThread {
                    google.isEnabled = true
                    r.fold({ token ->
                        SubmissionService.backend.signInWithGoogle(token) { s ->
                            activity.runOnUiThread {
                                s.fold(
                                    { user -> afterGoogle(activity, dlg, onSignedIn, user) },
                                    { t -> say(activity, msg, AuthMessages.describe(activity, t)) }
                                )
                            }
                        }
                    }, { t -> say(activity, msg, AuthMessages.describeGoogle(activity, t)) })
                }
            }
        }
    }

    /**
     * «نسيت كلمة المرور»: نافذة بخانة بريد واحدة، وفايربيس هي اللي بتبعت الرابط. الرسالة على الشاشة
     * بتقول اتبعت على أنهي بريد، والفشل بيظهر بكوده زي أي فشل تاني.
     *
     * "Forgot the password": a window with one address field, and Firebase sends the link. The line on
     * the screen says which address it went to, and a failure shows its own code like any other.
     */
    private fun askReset(activity: AppCompatActivity, prefilled: String) {
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val box = EditText(activity).apply {
            tag = "auth_reset_email"; hint = activity.getString(R.string.auth_email); contentDescription = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            minHeight = dp(56); layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.START
            setText(prefilled)
        }
        Autofill.email(box)
        val msg = TextView(activity).apply {
            tag = "auth_reset_message"; setTextAppearance(R.style.Maat_Body)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE; isFocusable = true
        }
        val intro = TextView(activity).apply {
            text = activity.getString(R.string.auth_reset_intro)
            setTextAppearance(R.style.Maat_Body); isFocusable = true; contentDescription = text
        }
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        col.addView(intro); col.addView(box); col.addView(msg)
        val dlg = AlertDialog.Builder(activity)
            .setTitle(R.string.auth_reset_title)
            .setView(ScrollView(activity).apply { addView(col) })
            .setPositiveButton(R.string.auth_reset_send, null)
            .setNegativeButton(R.string.auth_cancel, null)
            .create()
        // الزرار بياخد معالجه بعد ما النافذة تتعرض على طول، مش من onShow: النافذة بتتنفذ رسايلها في
        // الطابور، فممكن الزرار يتضغط قبل ما المعالج يتحط فيقفل النافذة من غير ما يبعت حاجة. وهنا
        // النافذة بتفضل مفتوحة لو البريد ناقص، وبتقفل لما يتبعت.
        // The button takes its handler right after the window shows, not from onShow: the window's
        // messages run through the queue, so the button can be pressed before the handler is in place
        // and then close the window without sending anything. Here the window stays open when the
        // address is missing, and closes once the link is sent.
        dlg.show()
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val to = box.text.toString().trim()
            if (to.isEmpty() || !to.contains("@")) {
                say(activity, msg, activity.getString(R.string.auth_reset_need_email))
                return@setOnClickListener
            }
            SubmissionService.backend.sendPasswordReset(to) { r ->
                activity.runOnUiThread {
                    r.fold(
                        { say(activity, msg, activity.getString(R.string.auth_reset_sent, to)); dlg.dismiss() },
                        { t -> say(activity, msg, AuthMessages.describe(activity, t)) }
                    )
                }
            }
        }
        box.requestFocus()
    }

    /**
     * بعد دخول جوجل: لو المستند فيه الأربعة بندخل، ولو ناقص بنعرض شاشة تكميل البيانات قبل أي حاجة.
     * حساب جوجل بيتخطى شاشة التسجيل، فمن غير الخطوة دي النوع وتاريخ الميلاد وكفيف أو مبصر هيفضلوا
     * فاضيين، والنوع مستخدم في كل نص موجّه للمستخدم.
     *
     * After a Google sign-in: with the four on the document the app opens, and when one is missing
     * the profile step shows before anything else. A Google account skips registration, so without
     * this step the gender, the birthdate and blind or sighted stay empty, and the gender drives
     * every string addressed to the user.
     */
    private fun afterGoogle(activity: AppCompatActivity, dlg: AlertDialog, onSignedIn: () -> Unit, user: SignedInUser) {
        SubmissionService.backend.fetchAccount(user) { r ->
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                val state = r.getOrNull()
                if (state?.hasProfile == true) {
                    finish(activity, dlg, onSignedIn)
                } else {
                    dlg.dismiss()
                    AuthRegisterPrompt.showProfile(activity, user, state, onSignedIn)
                }
            }
        }
    }
}
