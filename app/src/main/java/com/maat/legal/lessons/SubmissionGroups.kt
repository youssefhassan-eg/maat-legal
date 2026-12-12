package com.maat.legal.lessons

/**
 * صف واحد لكل (طالب، درس) في لوحة المعلم: المحاولات بتتجمع في صف واحد، والدرجة اللي بتتعرض هي بتاعة
 * آخر محاولة صححها المعلم، واللي بيتفتح للتصحيح هو أحدث محاولة لسه ماتصححتش. من غير التجميع ده المعلم
 * بيشوف نفس الطالب كذا مرة ومش عارف مين فيهم اللي بيصححه.
 *
 * One row per (student, lesson) on the teacher's panel: the attempts are gathered into one row, the
 * grade shown is the newest attempt the teacher graded, and the row opens the newest attempt that is
 * not graded yet. Without this the teacher sees the same student several times and cannot tell which
 * of them is the one being graded.
 */
data class SubmissionGroup(
    val userId: String,
    val lessonId: String,
    /** عدد المحاولات في المجموعة. / How many attempts the group holds. */
    val attempts: Int,
    /** أحدث محاولة. / The newest attempt. */
    val latest: SubmissionRow,
    /** آخر محاولة متصححة، أو null لو مفيش. / The newest graded attempt, or null. */
    val graded: SubmissionRow?,
    /** المحاولة اللي بتتفتح للتصحيح. / The attempt the row opens for grading. */
    val target: SubmissionRow
)

/** التسليم متصحح؟ علامة التصحيح أي واحدة من التلاتة. / Graded? Any of the three grading marks. */
internal fun SubmissionRow.isGraded(): Boolean =
    gradedAtMillis != null || essayScore != null || !note.isNullOrBlank()

/**
 * المحاولات بتتجمع تحت (الطالب، الدرس)، وكل مجموعة بترجع مرة واحدة، والجديد الأول. الترتيب جوه
 * المجموعة برقم المحاولة من معرّف المستند، مش من الوقت، عشان مايتأثرش بساعة الجهاز.
 *
 * The attempts are gathered under (student, lesson), each group comes back once, newest first. The
 * order inside a group is the attempt number from the document id, not the clock, so a device clock
 * cannot reorder them.
 */
fun groupSubmissions(rows: List<SubmissionRow>): List<SubmissionGroup> =
    rows.groupBy { it.userId + "\u0000" + it.lessonId }
        .map { (_, list) ->
            val sorted = list.sortedBy {
                SubmissionPayload.attemptOf(it.userId, it.lessonId, it.docId).coerceAtLeast(1)
            }
            val latest = sorted.last()
            val graded = sorted.lastOrNull { it.isGraded() }
            // المحاولة اللي لسه ماتصححتش هي اللي بيتفتحلها التصحيح، ولو كلهن متصححين بنفتح الأحدث.
            // The attempt still waiting for a grade is the one the row opens; when they are all
            // graded, the newest one is opened.
            val target = sorted.lastOrNull { !it.isGraded() } ?: latest
            SubmissionGroup(latest.userId, latest.lessonId, sorted.size, latest, graded, target)
        }
        .sortedByDescending { it.latest.lessonId }
