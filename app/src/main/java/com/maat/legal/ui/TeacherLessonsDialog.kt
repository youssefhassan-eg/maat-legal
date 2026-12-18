package com.maat.legal.ui

import android.app.Activity
import android.app.AlertDialog
import com.maat.legal.R
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.lessons.TeacherLessons

/**
 * اختيار دروس المعلم: قايمة الدروس اللي في المنهج، واللي متسجل منها معلّم. اللي الأدمن بيختاره هنا
 * هو اللي بيتكتب في مستند المعلم، وهو اللي القواعد بتقراه لتحديد تسليمات إيه اللي المعلم بيشوفها.
 *
 * Picking a teacher's lessons: the lessons in the curriculum, with the ones already set marked. What
 * the admin picks here is what is written to the teacher's document, and what the rules read to
 * decide which submissions that teacher sees.
 */
object TeacherLessonsDialog {

    /**
     * الاختبار بيحط بديل هنا بدل النافذة، فالاعتماد بيمشي في نفس الطريق من غير واجهة.
     * Tests put a stand-in here instead of the dialog, so approval takes the same path without UI.
     */
    @Volatile internal var override: ((Activity, String, List<String>, (List<String>) -> Unit) -> Unit)? = null

    /**
     * بتفتح نافذة الاختيار. لو مفيش دروس في المنهج بتقول كده وبتنادي [onEmpty].
     * Opens the picker. With no lessons in the curriculum it says so and calls [onEmpty].
     */
    fun pick(
        activity: Activity,
        title: String,
        current: List<String>,
        onPicked: (List<String>) -> Unit,
        onEmpty: () -> Unit
    ) {
        val standIn = override
        if (standIn != null) { standIn(activity, title, current, onPicked); return }
        val ids = try {
            LessonRepository.curriculum(activity).flatMap { it.lessons }.filter { it.available }.mapNotNull { it.lessonId }
        } catch (e: Throwable) { emptyList() }
        if (ids.isEmpty()) { onEmpty(); return }
        val labels = ids.map { id ->
            try {
                LessonRepository.lesson(activity, id)?.title?.takeIf { it.isNotBlank() } ?: id
            } catch (e: Throwable) { id }
        }.toTypedArray()
        val checked = BooleanArray(ids.size) { ids[it] in current }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton(R.string.admin_lessons_save) { _, _ ->
                onPicked(TeacherLessons.normalize(ids.filterIndexed { i, _ -> checked[i] }))
            }
            .setNegativeButton(R.string.admin_pick_cancel, null)
            .show()
    }
}
