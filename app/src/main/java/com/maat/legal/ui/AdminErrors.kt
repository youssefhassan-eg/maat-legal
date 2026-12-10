package com.maat.legal.ui

import android.content.Context
import com.maat.legal.R
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.failureCode
import java.util.Locale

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

    /**
     * الرفض جاي من القواعد ولا لأ. المقارنة بـ[Locale.ROOT] عشان الحروف الكبيرة تتحسب بقواعد
     * الحياد: في التركية `i` الكبيرة بتبقى `İ`، والكود اللي جاي بحروف صغيرة كان بيتحوّل لحاجة مش
     * `PERMISSION_DENIED` والرفض بيعدّي كأنه خطأ تاني.
     *
     * Whether the failure came from the rules. The comparison uses [Locale.ROOT] so upper-casing
     * follows the neutral rules: in Turkish a small `i` upper-cases to `İ`, and a code that arrives
     * in small letters turned into something that is not `PERMISSION_DENIED`, so the refusal read as
     * an unrelated failure.
     */
    fun refused(code: String): Boolean = code.uppercase(Locale.ROOT).contains(DENIED)

    /**
     * الرمز الحقيقي زي ما هو، ومعه السبب بالنص لو العملية اترفضت بقواعد فايربيس. الرمز بيفضل على
     * السطر في كل الحالات، حتى اللي إحنا مش عارفينها.
     */
    fun code(c: Context, t: Throwable): String {
        val raw = failureCode(t)
        if (!refused(raw)) return raw
        // تحديث الحساب قبل القراءة دي مش هنا: الدالة دي بترجّع نص للسطر، والتحديث غير متزامن.
        // التحديث بيتعمل عند بوابات القرار نفسها (AdminActivity، TeacherActivity، LessonActivity)
        // قبل ما isEmailVerified يبقى الجواب النهائي، والقيمة هنا مجرد تلميح للسبب.
        // Refreshing the account before this read does not belong here: this function returns a line
        // for the screen, and a refresh is asynchronous. The refresh happens at the decision gates
        // themselves (AdminActivity, TeacherActivity, LessonActivity) before isEmailVerified becomes
        // the final answer; the value here is only a hint at the cause.
        val verified = try { SubmissionService.backend.isEmailVerified() } catch (e: Exception) { false }
        val why = if (verified) R.string.rules_role_missing else R.string.rules_email_unverified
        return raw + " — " + c.getString(why)
    }

    /**
     * سطر فتح لوحة المدير لما الكاش يقول إن الحساب مش أدمن: الإيميل اللي مش موثّق سبب مختلف عن
     * «الحساب مش أدمن»، والسطر بيقول أيهم.
     */
    fun deniedLine(c: Context, verified: Boolean): String =
        c.getString(if (verified) R.string.admin_denied else R.string.admin_needs_verified_email)
}
