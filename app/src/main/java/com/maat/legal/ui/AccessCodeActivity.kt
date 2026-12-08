package com.maat.legal.ui

import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import com.maat.legal.R
import com.maat.legal.lessons.AccessCode
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.failureCode
import com.maat.legal.ui.compose.AccessCodeActions
import com.maat.legal.ui.compose.AccessCodeScreen
import com.maat.legal.ui.compose.AccessCodeUiState

/**
 * شاشة كود الحساب: سطر بيقول حالة حسابي، وحقل للكود، وزرار تحقق. الكود بيتحقق في السحابة، ونوعه
 * هو اللي بيحدد نوع الحساب: طالب أو خريج. التحقق نفسه محتاج قواعد Firestore، والشاشة بتقول كود
 * الرفض بالعربي لو القواعد منعته.
 *
 * The account-code screen: a line that says my account's state, a field for the code, and a check
 * button. The code is checked in the cloud, and its type is what sets the account's type: student or
 * graduate. The check itself needs the Firestore rules, and the screen says the refusal in Arabic
 * with its code when the rules turn it down.
 */
class AccessCodeActivity : BaseActivity() {

    /** الشاشة بترسم من حالة واحدة، وأي تغيير في الكود أو سطر الحالة بيوصل لها لوحدها. */
    /** The screen draws from one state, and any change to the code or the status line reaches it on its own. */
    private var state = mutableStateOf(
        AccessCodeUiState(heading = "", note = "", fieldLabel = "", hint = "", submitLabel = "")
    )

    /** سطور الشاشة بالاسم، عشان الاختبارات تقرا اللي قارئ الشاشة بيقراه. */
    /** The screen's lines by name, so tests read what a screen reader reads. */
    val rendered = LinkedHashMap<String, String>()

    private var me: SignedInUser? = null

    private val actions = object : AccessCodeActions {
        override fun onTyped(text: String) {
            state.value.typed = text
        }

        override fun onSubmit() {
            submit()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { AccessCodeScreen(state.value, actions) }
        title = getString(R.string.code_title)
        state.value = AccessCodeUiState(
            heading = getString(R.string.code_heading),
            note = getString(R.string.code_note),
            fieldLabel = getString(R.string.code_field),
            hint = getString(R.string.code_hint),
            submitLabel = getString(R.string.code_submit)
        )
        val user = SubmissionService.backend.currentUser()
        me = user
        if (user == null) {
            say(getString(R.string.msg_signed_out))
            return
        }
        say(stateLine(user))
    }

    /**
     * سطر حالتي: الكود ونوعه لو الحساب موثّق بكود (ومعاه المدرّس اللي عنده كود)، أو حساب معلم من
     * غير كود، أو حساب قديم مالوش كود، أو لسه محتاج كود. النوع بيتكتب بالإنجليزي زي باقي الشاشات.
     *
     * My state line: the code and its type when the account is verified by one (a teacher who has a
     * code included), a teacher account with no code, an old account with no code, or an account that
     * still needs one. The type is written in English, as on the other screens.
     */
    private fun stateLine(user: SignedInUser): String {
        if (!Accounts.verified(this, user.uid)) {
            // اللي لسه مش موثّق: المدرّس مالوش كود مطلوب، وغيره محتاج كود.
            // Not verified yet: a teacher needs no code, and anyone else does.
            return getString(
                if (Accounts.isTeacher(this, user.email)) R.string.code_state_teacher
                else R.string.code_state_missing
            )
        }
        val label = com.maat.legal.util.codeTypeLabelRes(Accounts.codeType(this, user.uid))
        if (label != 0) {
            return getString(
                R.string.code_state_verified,
                Accounts.code(this, user.uid),
                getString(label)
            )
        }
        // موثّق من غير كود: مدرّس ليه سطره، وغيره حساب قديم.
        // Verified with no code: a teacher has their own line, and anyone else is an old account.
        return getString(
            if (Accounts.isTeacher(this, user.email)) R.string.code_state_teacher
            else R.string.code_state_legacy
        )
    }

    private fun submit() {
        val user = me ?: return say(getString(R.string.msg_signed_out))
        val typed = state.value.typed.trim()
        if (typed.isEmpty()) return say(getString(R.string.code_empty))
        say(getString(R.string.code_checking))
        SubmissionService.backend.redeemCode(typed) { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.fold({ code ->
                    // الكاش بيتحدّث من السحابة بعد التحقق، عشان باقي الشاشات تقرا نفس الحالة.
                    // The cache is refreshed from the cloud after the check, so the other screens read
                    // the same state.
                    Accounts.sync(this)
                    state.value.typed = ""
                    // النوع اللي رجع من السحابة هو اللي بيتقال، مش افتراض إنه طالب.
                    // The type the cloud returned is the one that is said, not an assumption that it
                    // is a student.
                    say(
                        when (code.type) {
                            AccessCode.TYPE_TEACHER -> getString(R.string.code_ok_teacher)
                            AccessCode.TYPE_GRADUATE -> getString(R.string.code_ok_graduate)
                            else -> getString(R.string.code_ok_student)
                        }
                    )
                }, { e ->
                    // الرفض بيتقال بالعربي ومعاه كوده، مش رسالة عامة.
                    // A refusal is said in Arabic with its code, never as a generic message.
                    val raw = failureCode(e)
                    val reason = when (raw) {
                        AccessCode.USED -> getString(R.string.code_used)
                        AccessCode.NOT_FOUND -> getString(R.string.code_not_found)
                        AccessCode.RESERVED -> getString(R.string.code_reserved)
                        AccessCode.BAD_CODE -> getString(R.string.code_shape)
                        else -> getString(R.string.code_refused)
                    }
                    say(getString(R.string.code_failed, reason, raw))
                })
            }
        }
    }

    /** سطر الحالة بيتعلن لوحده لما يتغير. / The status line is announced on its own when it changes. */
    private fun say(s: String) {
        state.value.status = s
        rendered["code_status"] = s
    }
}
