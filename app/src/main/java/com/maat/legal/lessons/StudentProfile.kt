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

    /** The account's role word: the teacher email is the teacher, every other account is a student. */
    fun roleName(context: Context, email: String?): String = context.getString(
        if (Accounts.isTeacher(context, email))
            com.maat.legal.R.string.role_teacher else com.maat.legal.R.string.role_student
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
