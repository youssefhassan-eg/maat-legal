package com.maat.legal.ui

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.appcompat.app.AlertDialog
import com.maat.legal.MainActivity
import com.maat.legal.R
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.lessons.StudentProfile
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.VerifyResend
import com.maat.legal.lessons.failureCode
import com.maat.legal.ui.compose.ProfileActions
import com.maat.legal.ui.compose.ProfileButton
import com.maat.legal.ui.compose.ProfileScreen
import com.maat.legal.ui.compose.ProfileUiState
import com.maat.legal.util.toArabicDigits
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * الملف الشخصي بقى Compose: الاسم والبريد ونوع الحساب وحالة البريد، وتعديل الاسم، وطلب المعلم
 * للطالب أو أدوات المعلم للمعلم، وتسجيل الخروج. النشاط بيجيب النصوص من الموارد ويحدّث الحالة،
 * والشاشة بترسمها.
 */
@AndroidEntryPoint
class ProfileActivity : BaseActivity() {

    /** صاحب قراءة مستند الحساب: الاسم والبريد والتفاصيل. */
    /** The owner of the account document read: the name, the address and the details. */
    private val viewModel: ProfileDetailsViewModel by viewModels()


    /** الحالة اللي الشاشة بترسمها، وبتتقرا من الاختبارات كمان. / The state the screen draws, also read by tests. */
    lateinit var uiState: ProfileUiState
        private set

    // الاختبارات بتنده نفس الأفعال اللي الزراير بتنده. / Tests call the same actions the buttons call.
    internal lateinit var actions: ProfileActions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.profile_title)
        val backend = SubmissionService.backend
        val user = backend.currentUser()
        if (user == null) {
            uiState = ProfileUiState(
                signedOut = true,
                signedOutLine = getString(R.string.profile_signed_out_msg),
                nameLine = "", emailValue = "", details = emptyList(), editLabel = "", roleLine = "", verifiedLine = "",
                codeLine = "",
                progressHeading = "", progressLine = null,
                nameHeading = "", nameHint = "", nameSaveLabel = "",
                teacherHeading = "", teacherRequestLabel = "", teacherToolsHeading = "",
                signOutLabel = "",
                name = "", teacherState = "", showTeacherRequest = false,
                showResend = false, resendLabel = "", tools = emptyList()
            )
            actions = noActions()
            show()
            return
        }
        val teacher = com.maat.legal.lessons.Accounts.isTeacher(this, user.email)
        val verified = backend.isEmailVerified()
        val progress = if (teacher) null else progressLine(user.uid)
        uiState = ProfileUiState(
            signedOut = false,
            signedOutLine = "",
            nameLine = if (user.name.isNotBlank()) getString(R.string.profile_name, user.name)
            else getString(R.string.profile_name_missing),
            // البريد في نفس سطر عنوانه زي باقي السطور، ومعزول عشان يترتب من الشمال جوه سطر عربي.
            // The address sits on its label's line like every other line, isolated so it keeps its
            // own left-to-right order inside an Arabic line.
            emailValue = getString(R.string.profile_email_value, com.maat.legal.util.BidiText.ltr(user.email)),
            details = detailRows(null),
            editLabel = getString(R.string.profile_edit),
            roleLine = getString(R.string.profile_role, StudentProfile.roleName(this, user.email, user.uid)),
            verifiedLine = getString(if (verified) R.string.profile_verified_yes else R.string.profile_verified_no),
            codeLine = if (teacher) "" else AccountCodeLine.profileLine(this, user),
            progressHeading = getString(R.string.profile_progress_heading),
            progressLine = progress,
            nameHeading = getString(R.string.profile_name_heading),
            nameHint = getString(R.string.profile_name_edit_hint),
            nameSaveLabel = getString(R.string.profile_name_save),
            teacherHeading = if (teacher) getString(R.string.profile_teacher_tools_heading) else getString(R.string.profile_teacher_heading),
            teacherRequestLabel = getString(R.string.profile_teacher_request),
            teacherToolsHeading = getString(R.string.profile_teacher_tools_heading),
            signOutLabel = getString(R.string.profile_signout),
            name = user.name,
            teacherState = if (teacher) "" else teacherStateFor(this, user.uid),
            showTeacherRequest = !teacher &&com.maat.legal.lessons.Accounts.requestStatus(this, user.uid) != "pending",
            showResend = !verified,
            resendLabel = getString(R.string.resend_verify_button),
            tools = if (teacher) teacherTools(user.uid) else emptyList()
        )
        actions = ProfileActionsImpl(user, backend)
        show()
        render(viewModel.state.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }
        loadDetails(user)
        // «الملف الشخصي» مكتوبة في الشريط فوق، فوسم العنوان على الشريط مش عنوان تاني في الصفحة.
        // The bar above already says "account", so the heading tag sits on the bar, not on a second title.
        // الوسم بقى على عنوان الشريط جوه المضيف الواحد، مش على TextView.
        // The tag is on the bar's title inside the one host now, not on a TextView.
        // رابط التفعيل متاح بعد أي تسجيل دخول، لأي حساب طالب أو معلم، مش وقت التسجيل بس.
        // The activation link is available after any sign-in, for any account, student or teacher,
        // not only at sign-up.
    }

    override fun onResume() {
        super.onResume()
        // الرجوع من شاشة التعديل بيعيد القراءة من المستند، فالتعديل بيبان على طول.
        // Coming back from the edit screen reads the document again, so an edit shows at once.
        val user = SubmissionService.backend.currentUser() ?: return
        loadDetails(user)
    }

    private fun show() {
        // الشاشة على مضيف كومبوز واحد، والوسم على عنوان الشريط جوه المضيف.
        // The screen is on one Compose host, and the tag sits on the bar's title inside it.
        setScreenContent(titleTag = "profile_heading") { ProfileScreen(uiState, actions) }
    }

    /**
     * الخمس قيم بعناوينها: النوع وتاريخ الميلاد وكفيف أو مبصر. المستند اللي لسه ما وصلش بيتعرض
     * «مش محدد»، مش سطر مخفي — القيمة الغايبة لازم تتقال.
     */
    private fun detailRows(doc: com.maat.legal.lessons.AccountState?): List<com.maat.legal.ui.compose.ProfileDetail> {
        val missing = getString(R.string.profile_detail_missing)
        val gender = when (doc?.gender) {
            "male" -> getString(R.string.auth_male)
            "female" -> getString(R.string.auth_female)
            else -> missing
        }
        val rawBirth = doc?.birthdate.orEmpty()
        val birth = if (rawBirth.isBlank()) missing else rawBirth.toArabicDigits()
        val sight = when (doc?.blind) {
            "blind" -> getString(R.string.auth_blind)
            "sighted" -> getString(R.string.auth_sighted)
            else -> missing
        }
        return listOf(
            com.maat.legal.ui.compose.ProfileDetail(
                "profile_gender",
                getString(R.string.profile_detail_line, getString(R.string.auth_gender), gender)
            ),
            com.maat.legal.ui.compose.ProfileDetail(
                "profile_birthdate",
                getString(R.string.profile_detail_line, getString(R.string.auth_birthdate), birth)
            ),
            com.maat.legal.ui.compose.ProfileDetail(
                "profile_sight",
                getString(R.string.profile_detail_line, getString(R.string.auth_sight), sight)
            )
        )
    }

    /**
     * الخمس قيم من مستند المستخدم في فايرستور، مش من كاش محلي ناقص. القراءة بترجع بعد أول رسم،
     * والحالة بتتحدّث لما توصل.
     */
    /** قراءة التفاصيل من صاحبها، واللي بيرجع بيترسم. / The details read happens in its owner, and what comes back is drawn. */
    private fun loadDetails(user: com.maat.legal.lessons.SignedInUser) {
        viewModel.load(user)
    }

    /**
     * تحويل مستند الحساب للسطور اللي الشاشة بترسمها: الاسم والبريد والتفاصيل، والنصوص كلها هنا.
     * Turning the account document into the lines the screen draws: the name, the address and the
     * details, with every string here.
     */
    private fun render(state: ProfileDetailsState) {
        val doc = state.account ?: return
        uiState.nameLine = if (doc.name.isNotBlank()) getString(R.string.profile_name, doc.name)
        else getString(R.string.profile_name_missing)
        val email = if (doc.email.isNotBlank()) doc.email else state.fallbackEmail
        uiState.emailValue = getString(R.string.profile_email_value, com.maat.legal.util.BidiText.ltr(email))
        uiState.details = detailRows(doc)
        if (doc.name.isNotBlank()) uiState.name = doc.name
    }

    /** سطر التقدم للطالب بس: دروس مكتملة، والمتوسط، والمستوى. / The student's progress line only. */
    private fun progressLine(uid: String): String {
        val all = try { LessonRepository.curriculum(this).flatMap { it.lessons } } catch (e:Exception) { emptyList() }
        val r = StudentProfile.compute(this, uid)
        val avg = if (r.attempted == 0) getString(R.string.profile_no_average)
        else getString(R.string.profile_percent, r.average.toArabicDigits())
        return getString(
            R.string.profile_progress,
            r.passed.toArabicDigits(), all.size.toArabicDigits(), avg, StudentProfile.levelName(this, r.level)
        )
    }

    /** حالة طلب المعلم كما هي محفوظة على الجهاز. / The teacher request's stored state. */
    private fun teacherStateFor(ctx: android.content.Context, uid: String): String =
        when (com.maat.legal.lessons.Accounts.requestStatus(ctx, uid)) {
            "pending" -> getString(R.string.profile_teacher_pending)
            "rejected" -> getString(R.string.profile_teacher_rejected)
            else -> ""
        }

    /** أدوات المعلم بالترتيب اللي بيستخدمها بيه. / The teacher's tools in the order they use them. */
    private fun teacherTools(uid: String): List<ProfileButton> {
        val out = ArrayList<ProfileButton>()
        out.add(ProfileButton(getString(R.string.drawer_record), "profile_tool_record"))
        out.add(ProfileButton(getString(R.string.drawer_records), "profile_tool_lectures"))
        out.add(ProfileButton(getString(R.string.drawer_teacher_panel), "profile_tool_panel"))
        if (com.maat.legal.lessons.Accounts.isAdmin(this, uid)) {
            out.add(ProfileButton(getString(R.string.drawer_admin_panel), "profile_tool_admin"))
        }
        return out
    }

    private inner class ProfileActionsImpl(
        private val user: com.maat.legal.lessons.SignedInUser,
        private val backend: SubmissionBackend
    ) : ProfileActions {

        override fun onNameChange(name: String) { /* الاسم بيتخزن لما الحفظ يتضغط / stored when save is pressed */ }

        override fun onSaveName() {
            val n = uiState.name.trim()
            backend.setDisplayName(n) { r ->
                runOnUiThread {
                    r.fold({
                        uiState.nameStatus = getString(R.string.profile_name_saved, n)
                        backend.currentUser()?.let { cu -> backend.registerUser(cu.copy(name =n)) { } }
                    }, { uiState.nameStatus = com.maat.legal.ui.AuthMessages.describe(this@ProfileActivity, it) })
                }
            }
        }

        override fun onRequestTeacher() {
            if (!SubmissionService.isOnline(this@ProfileActivity)) {
                uiState.teacherState = getString(R.string.profile_teacher_offline)
                return
            }
            lifecycleScope.launch {
                val r = backend.requestTeacher(user)
                if (isFinishing || isDestroyed) return@launch
                r.fold({
                    uiState.teacherState = getString(R.string.profile_teacher_sent)
                    uiState.teacherRequestVisible = false
                    com.maat.legal.lessons.Accounts.sync(applicationContext)
                }, {
                    uiState.teacherState = getString(R.string.profile_teacher_failed, failureCode(it))
                })
            }
        }

        override fun onResendVerification() {
            val wait = VerifyResend.secondsToWait(this@ProfileActivity)
            if (wait > 0) {
                uiState.resendStatus = getString(R.string.resend_verify_wait, wait.toArabicDigits())
                return
            }
            uiState.resendStatus = getString(R.string.resend_verify_sending)
            uiState.resendEnabled = false
            backend.sendVerification { r ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    uiState.resendEnabled = true
                    r.fold(
                        {
                            VerifyResend.noteSent(this@ProfileActivity)
                            uiState.resendStatus = getString(R.string.resend_verify_sent)
                        },
                        { uiState.resendStatus = getString(R.string.resend_verify_failed) + " (" + failureCode(it) + ")" }
                    )
                }
            }
        }

        override fun onSignOut() {
            AlertDialog.Builder(this@ProfileActivity)
                .setMessage(getString(R.string.profile_signout_ask, user.email))
                .setPositiveButton(R.string.profile_signout_yes) { _, _ ->
                    // الجهاز مايفضلش مسجّل على الحساب اللي خرج، وإلا يتقرع بعد كده من غير صاحبه.
                    // The phone does not stay registered to the account that left, or it rings later
                    // for somebody who is no longer signed in.
                    com.maat.legal.calls.DeviceTokens.forget(this@ProfileActivity)
                    SubmissionService.backend.signOut()
                    // ونفس الحكاية لدليل الأسماء والإيميلات: بيتفرّغ مع الخروج.
                    // And the same for the directory of names and addresses: dropped on the way out.
                    com.maat.legal.lessons.PeopleDirectory.clear()
                    startActivity(
                        Intent(this@ProfileActivity, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    )
                    finish()
                }
                .setNegativeButton(R.string.profile_signout_no, null)
                .show()
        }

        override fun onEditProfile() {
            startActivity(android.content.Intent(this@ProfileActivity, EditProfileActivity::class.java))
        }

        override fun onOpenTool(tag: String) {
            val target = when (tag) {
                "profile_tool_record" -> RecorderActivity::class.java
                "profile_tool_lectures" -> LecturesActivity::class.java
                "profile_tool_panel" -> TeacherActivity::class.java
                "profile_tool_admin" -> AdminActivity::class.java
                else -> return
            }
            startActivity(Intent(this@ProfileActivity, target))
        }
    }

    /** أفعال فاضية لما يكون مفيش حساب مسجل. / Empty actions when nobody is signed in. */
    private fun noActions() = object : ProfileActions {
        override fun onNameChange(name: String) {}
        override fun onSaveName() {}
        override fun onRequestTeacher() {}
        override fun onResendVerification() {}
        override fun onSignOut() {}
        override fun onOpenTool(tag: String) {}
        override fun onEditProfile() {}
    }
}
