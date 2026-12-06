package com.maat.legal.lessons

import android.content.Context

/** One lesson the student handed in, with the exam result worked out from the answers he actually sent. */
data class StudentLessonLine(
    val lessonId: String,
    /** The lesson title as it is bundled in the app, or the id when the lesson is not bundled. */
    val title: String,
    val right: Int,
    val total: Int,
    /** When the student first sent this lesson, or when the teacher graded it. Null when the cloud has neither. */
    val whenMillis: Long?,
    val essaySubmitted: Boolean,
    val essayScore: Int?
) {
    val percent: Int get() = if (total <= 0) 0 else Math.round(right * 100f / total)
}

/**
 * A student's activity, built only from what the cloud really holds:
 * the answers in his submission documents (scored here against the bundled question bank),
 * his essay and the teacher's essay grade, the assignments he marked done, and his last sign-in.
 * Nothing here is estimated: a number with no data behind it stays null and the screen says so.
 */
data class StudentReport(
    /** Submission documents carrying exam answers. One document per student per lesson. */
    val examsTaken: Int,
    val rightTotal: Int,
    val questionTotal: Int,
    /** Mean of the per-lesson percentages, rounded. Null when no exam was taken. */
    val averagePercent: Int?,
    val essaysSubmitted: Int,
    val essaysGraded: Int,
    val assignmentsDone: Int,
    val lastActivityMillis: Long?,
    val lessons: List<StudentLessonLine>
)

object StudentReportBuilder {

    fun build(
        context: Context,
        uid: String,
        subs: List<SubmissionRow>,
        doneMarks: Set<String>,
        lastSeenMillis: Long?
    ): StudentReport {
        val mine = subs.filter { it.userId == uid }
        val lines = mine.mapNotNull { row ->
            val score = ExamScorer.score(context, row)
            val essay = !row.essay.isNullOrBlank()
            if (score == null && !essay) return@mapNotNull null
            val title = try { LessonRepository.lesson(context, row.lessonId)?.title } catch (e: Throwable) { null }
            StudentLessonLine(
                lessonId = row.lessonId,
                title = title ?: row.lessonId,
                right = score?.first ?: 0,
                total = score?.second ?: 0,
                whenMillis = row.createdAtMillis ?: row.gradedAtMillis,
                essaySubmitted = essay,
                essayScore = row.essayScore
            )
        }.sortedByDescending { it.whenMillis ?: 0L }

        val scored = lines.filter { it.total > 0 }
        val average = if (scored.isEmpty()) null else Math.round(scored.map { it.percent }.average()).toInt()
        val lastActivity = maxOf(
            lastSeenMillis ?: 0L,
            lines.mapNotNull { it.whenMillis }.maxOrNull() ?: 0L
        ).takeIf { it > 0L }

        return StudentReport(
            examsTaken = scored.size,
            rightTotal = scored.sumOf { it.right },
            questionTotal = scored.sumOf { it.total },
            averagePercent = average,
            essaysSubmitted = lines.count { it.essaySubmitted },
            essaysGraded = lines.count { it.essaySubmitted && it.essayScore != null },
            assignmentsDone = doneMarks.count { it.endsWith("|" + uid) },
            lastActivityMillis = lastActivity,
            lessons = lines
        )
    }
}
