package com.maat.legal.lessons

import android.content.Context

/**
 * The student's standing, worked out from the exams finished on this device.
 * Every number the level rule uses lives here, so a change is one edit and nothing else moves.
 */
object StudentProfile {

    /** A lesson counts as passed at or above this percentage. The lesson gate uses the same mark. */
    const val PASS_PERCENT = 50

    /** Fewer passed lessons than this is the first level. */
    const val BEGINNER_BELOW_LESSONS = 3

    /** An average from here up is the third level. */
    const val ADVANCED_AVG = 70

    /** An average from here up, with [DISTINGUISHED_LESSONS] passed, is the top level. */
    const val DISTINGUISHED_AVG = 95
    const val DISTINGUISHED_LESSONS = 8

    const val LEVEL_BEGINNER = "beginner"
    const val LEVEL_MID = "mid"
    const val LEVEL_ADVANCED = "advanced"
    const val LEVEL_DISTINGUISHED = "distinguished"

    /** [average] is the mean percentage over the passed lessons, or 0 when nothing is passed yet. */
    data class Result(val passed: Int, val attempted: Int, val average: Int, val level:String)

    /**
     * الحساب خريج ولا لأ: إما اتوثّق بكود خريج، أو الجامعة اللي على مستند حسابه في السحابة بتقول
     * «خريج». الخريج ملفه بيبان فيه خريج بس، ومش طالب ومش معلم.
     *
     * Whether the account is a graduate: either it was verified with a graduate code, or the university
     * on its account document in the cloud says "graduate". A graduate's file reads as a graduate only,
     * neither a student nor a teacher.
     */
    fun isGraduate(context: Context, uid: String?, email: String?): Boolean {
        // المعلم بيتقدّم على الخريج: حساب المدرّس مش خريج حتى لو جامعته على المستند «خريج»، لأنه
        // بيدخل يقرا الدروس مش يتعامل كطالب ولا كخريج.
        // A teacher comes before a graduate: a teacher's account is not a graduate even when the
        // document says "graduate", because it comes in to read the lessons, not as a student or a
        // graduate.
        if (Accounts.isTeacher(context, email)) return false
        if (uid != null && Accounts.codeType(context, uid) == AccessCode.TYPE_GRADUATE) return true
        val me = SubmissionService.backend.currentUser()
        if (me == null) return false
        if (email != null && !me.email.equals(email, ignoreCase = true)) return false
        // الجامعة بتتقرا من كاش مستند الحساب، ولكل حساب مفتاحه، مش من مخزن الجهاز اللي ممكن يكون
        // فيه مكان حساب تاني.
        // The university is read from the account document's cache, keyed per account, not from the
        // device store, which may hold another account's place.
        return com.maat.legal.data.Universities.isGraduate(
            com.maat.legal.lessons.Accounts.university(context, uid)
        )
    }

    /**
     * كلمة الدور في الملف: المعلم، أو الخريج، أو الطالب. الخريج بيتقدّم على الطالب، والمعلم بيتقدّم
     * على الاتنين.
     *
     * The role word in the file: the teacher, the graduate, or the student. The graduate comes before
     * the student, and the teacher before both.
     */
    fun roleName(context: Context, email: String?, uid: String? = null): String = context.getString(
        when {
            Accounts.isTeacher(context, email) -> com.maat.legal.R.string.role_teacher
            isGraduate(context, uid, email) -> com.maat.legal.R.string.role_graduate
            else -> com.maat.legal.R.string.role_student
        }
    )

    fun levelName(context: Context, level: String): String = context.getString(
        when (level) {
            LEVEL_ADVANCED -> com.maat.legal.R.string.profile_level_advanced
            LEVEL_DISTINGUISHED -> com.maat.legal.R.string.profile_level_distinguished
            LEVEL_MID -> com.maat.legal.R.string.profile_level_mid
            else -> com.maat.legal.R.string.profile_level_beginner
        }
    )

    fun compute(context: Context, uid: String): Result {
        if (uid.isBlank()) return Result(0, 0, 0, LEVEL_BEGINNER)
        var passed = 0
        var attempted = 0
        var sum = 0
        val lessons = try {
            LessonRepository.curriculum(context).flatMap { it.lessons }
        } catch (e: Exception) {
            emptyList()
        }
        for (l in lessons) {
            val id = l.lessonId ?: continue
            val store = ExamStore(context, uid, id)
            if (!store.finished || store.total <= 0) continue
            attempted++
            val pct = store.score * 100 / store.total
            if (pct >= PASS_PERCENT) { passed++; sum += pct }
        }
        val average = if (passed == 0) 0 else sum / passed
        val level = when {
            passed < BEGINNER_BELOW_LESSONS -> LEVEL_BEGINNER
            average >= DISTINGUISHED_AVG && passed >= DISTINGUISHED_LESSONS -> LEVEL_DISTINGUISHED
            average >= ADVANCED_AVG -> LEVEL_ADVANCED
            else -> LEVEL_MID
        }
        return Result(passed, attempted, average, level)
    }
}
