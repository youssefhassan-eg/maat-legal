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
import com.maat.legal.util.GenderText

/**
 * شاشة الدخول وحدها: البريد وكلمة المرور وزرار «دخول». تحتها «أو»، وبعدها زرار الدخول بجوجل وزرار
 * إنشاء حساب اللي بيفتح شاشته. الشاشة إجبارية ومش بتتقفل، ومفيش فيها أي خانة من خانات التسجيل:
 * الاسم والنوع وتاريخ الميلاد وكفيف أو مبصر مكانهم شاشة إنشاء الحساب، ومرة واحدة.
 *
 * The sign-in screen on its own: the address and the password and a "sign in" button. Under it "or",
 * then the Google button and the button that opens the account-creation screen. The screen is
 * mandatory and never closes, and it carries none of the registration fields: the name, the gender,
 * the birthdate and blind or sighted belong to the account-creation screen, once.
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
        dlg.setOnDismissListener { if (openIn?.get() === activity) openIn = null }
        openIn = java.lang.ref.WeakReference(activity)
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
        val google = Button(activity).apply {
            tag = "auth_google"; text = activity.getString(R.string.auth_google)
            contentDescription = text; minHeight = dp(56)
        }
        val register = Button(activity).apply {
            tag = "auth_register_open"; text = activity.getString(R.string.auth_register)
            contentDescription = text; minHeight = dp(56)
        }
        col.addView(intro); col.addView(email); col.addView(pass); col.addView(msg)
        col.addView(login); col.addView(orLine); col.addView(google); col.addView(register)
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
            val e = email.text.toString().trim()
            val p = pass.text.toString()
            if (e.isEmpty() || p.isEmpty()) { say(activity, msg, needFields(activity)); return@setOnClickListener }
            if (!SubmissionService.isOnline(activity)) {
                say(activity, msg, activity.getString(R.string.auth_need_network)); return@setOnClickListener
            }
            msg.text = ""
            login.isEnabled = false
            SubmissionService.backend.signIn(e, p) { r ->
                activity.runOnUiThread {
                    login.isEnabled = true
                    r.fold({ finish(activity, dlg, onSignedIn) }, { t -> say(activity, msg, AuthMessages.describe(activity, t)) })
                }
            }
        }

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
                    AuthRegisterPrompt.showProfile(activity, user, onSignedIn)
                }
            }
        }
    }
}
