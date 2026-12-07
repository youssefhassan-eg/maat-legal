package com.maat.legal.ui

import android.content.Context
import com.maat.legal.R
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.failureCode

/**
 * سبب رفض فايربيس بالنص، مش رمز لوحده.
 *
 * قواعد فايربيس بتشترط إن إيميل الحساب موثّق قبل أي عملية أدمن أو معلم، وبترجع `PERMISSION_DENIED`
 * في الحالتين: الإيميل مش موثّق، أو الحساب مش عليه الصلاحية. الرمز لوحده مكانش بيفرّق بينهم،
 * والحاجة الوحيدة اللي بتفرّق هي حالة الحساب نفسه.
 *
 * The reason behind a Firebase refusal, in words rather than a code alone.
 *
 * The rules require a verified email before any admin or teacher operation, and they answer
 * `PERMISSION_DENIED` in both cases: the email is not verified, or the account does not hold the
 * permission. The code alone told the two apart from nothing; only the account's own state does.
 */
object AdminErrors {

    /** الرمز اللي القواعد بترجعه لما ترفض. / The code the rules return when they refuse. */
    private const val DENIED = "PERMISSION_DENIED"

    /** الرفض جاي من القواعد ولا لأ. / Whether the failure came from the rules. */
    fun refused(code: String): Boolean = code.uppercase().contains(DENIED)

    /**
     * الرمز الحقيقي زي ما هو، ومعه السبب بالنص لو العملية اترفضت بقواعد فايربيس. الرمز بيفضل على
     * السطر في كل الحالات، حتى اللي إحنا مش عارفينها.
     *
     * The real code as it is, with the reason in words beside it when the rules refused. The code
     * stays on the line in every case, including the ones we do not know.
     */
    fun code(c: Context, t: Throwable): String {
        val raw = failureCode(t)
        if (!refused(raw)) return raw
        val verified = try { SubmissionService.backend.isEmailVerified() } catch (e: Throwable) { false }
        val why = if (verified) R.string.rules_role_missing else R.string.rules_email_unverified
        return raw + " — " + c.getString(why)
    }

    /**
     * سطر فتح لوحة المدير لما الكاش يقول إن الحساب مش أدمن: الإيميل اللي مش موثّق سبب مختلف عن
     * «الحساب مش أدمن»، والسطر بيقول أيهم.
     *
     * The line the admin board opens with when the cache says the account is not the admin: an
     * unverified email is a different cause from "not the admin", and the line names which one.
     */
    fun deniedLine(c: Context, verified: Boolean): String =
        c.getString(if (verified) R.string.admin_denied else R.string.admin_needs_verified_email)
}
