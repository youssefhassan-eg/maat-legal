package com.maat.legal.lessons

/**
 * دروس المعلم: القايمة اللي بتحدد تسليمات إيه اللي بيشوفها ويصححها. القواعد بتقرا القايمة دي من
 * مستند المعلم، والأدمن هو الوحيد اللي بيكتبها.
 *
 * A teacher's lessons: the list that decides which submissions they see and grade. The rules read
 * this list from the teacher's document, and the admin is the only one who writes it.
 */
object TeacherLessons {

    /**
     * القايمة زي ما بتتكتب في المستند: من غير فراغات، من غير تكرار، ومرتبة، عشان اللي بيتكتب مرة
     * يفضل زي ما هو لو اتحفظ تاني من غير تغيير.
     *
     * The list as it is written to the document: no blanks, no duplicates, sorted, so a list saved
     * again without a change stays exactly what it was.
     */
    fun normalize(raw: List<String>): List<String> =
        raw.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()

    /** معلم من غير دروس: معلم معتمد، بس مالوش تسليمات. / A teacher with no lessons: approved, but no submissions. */
    fun isTeacherOfNothing(lessons: List<String>?): Boolean = lessons.isNullOrEmpty()
}
