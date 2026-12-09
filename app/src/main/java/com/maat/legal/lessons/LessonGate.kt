package com.maat.legal.lessons

import android.content.Context
import com.maat.legal.util.ErrorLog

/**
 * The order gate: a lesson opens only when the lesson before it, in curriculum order, was passed.
 * A lesson that has no content of its own is skipped, so a gap in the curriculum never locks the app.
 */
object LessonGate {

    /** Passing mark for the previous lesson's exam, as a percentage. */
    const val PASS_PERCENT = 50

    data class Blocker(val previous: CurriculumLesson, val needed: Int, val achieved: Int)

    /**
     * The whole curriculum in order. Any lesson count works: the list is read, never assumed.
     *
     * بترجع قائمة فاضية لو ملف المنهج باظ، والقائمة الفاضية معناها «مفيش درس قبله» يعني كل الدروس
     * مفتوحة. عشان كده الخطأ بيتسجل في سجل الأخطاء قبل الرجوع: المستخدم بياخد التطبيق شغال،
     * والمطوّر بيلاقي السبب مكتوب بدل ما القفل يسيح في صمت.
     *
     * An empty list when the curriculum file is broken, and an empty list means "no lesson before
     * this one", so every lesson opens. The failure is therefore written to the error log before
     * returning: the user keeps a working app, and the developer finds the cause recorded instead of
     * a lock that quietly melted away.
     */
    fun curriculumLessons(context: Context): List<CurriculumLesson> = try {
        LessonRepository.curriculum(context).flatMap { it.lessons }
    } catch (e: Exception) {
        ErrorLog.record(context.applicationContext, "curriculum", e)
        emptyList()
    }

    /** The lesson that comes before [lessonId] and actually has content, or null when there is none. */
    fun previousWithContent(context: Context, lessonId: String): CurriculumLesson? =
        previousWithContent(curriculumLessons(context), lessonId)

    /** The same order rule over a given lesson list, so it can be tested without a context.*/
    fun previousWithContent(all: List<CurriculumLesson>, lessonId: String): CurriculumLesson?{
        val index = all.indexOfFirst { it.lessonId == lessonId }
        if (index <= 0) return null
        for (i in index - 1 downTo 0) {
            if (all[i].available) return all[i]
        }
        return null
    }

    /**
     * Null when the lesson may be opened, otherwise what is missing. A teacher is never blocked: the
     * lessons are open for reading, and the order gate is for students working through the exams.
     *
     * بترجّع null لو الدرس بيتفتح، وغير كده اللي ناقص. والمدرّس مابيتقفلش عليه درس: الدروس مفتوحة
     * للقراءة، والقفل للطلاب اللي بيمتحنوا بالترتيب.
     *
     * [isTeacher] معامل اختياري بقيمته الحقيقية من الحساب، ووجوده بيخلي القفل يتختبر من غير حساب
     * ولا سحابة.
     *
     * [isTeacher] is an optional parameter whose real value comes from the account; having it lets
     * the gate be tested with no account and no cloud.
     */
    fun blocker(
        context: Context,
        uid: String,
        lessonId: String,
        all: List<CurriculumLesson> = curriculumLessons(context),
        isTeacher: Boolean = Accounts.isTeacher(context, SubmissionService.backend.currentUser()?.email)
    ): Blocker? {
        if (isTeacher) return null
        val prev = previousWithContent(all, lessonId) ?: return null
        val prevId = prev.lessonId ?: return null
        val store = ExamStore(context, uid, prevId)
        if (!store.finished) return Blocker(prev, PASS_PERCENT, -1)
        val total = store.total
        val score = store.score
        if (total <= 0) return Blocker(prev, PASS_PERCENT, -1)
        val pct = score * 100 / total
        return if (pct >= PASS_PERCENT) null else Blocker(prev, PASS_PERCENT, pct)
    }
}
