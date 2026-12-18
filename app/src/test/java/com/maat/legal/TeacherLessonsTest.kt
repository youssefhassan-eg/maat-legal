package com.maat.legal

import com.maat.legal.lessons.TeacherLessons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** دروس المعلم اللي بتتكتب في مستنده: مرتبة، من غير تكرار، ومن غير فراغات. */
/** The teacher's lessons written to their document: sorted, no duplicates, no blanks. */
class TeacherLessonsTest {

    @Test fun theListIsSortedAndDeduplicated() {
        assertEquals(
            listOf("ll-01", "ll-02", "ll-03"),
            TeacherLessons.normalize(listOf("ll-03", "ll-01", "ll-02", "ll-01"))
        )
    }

    @Test fun blanksAreDropped() {
        assertEquals(listOf("ll-01"), TeacherLessons.normalize(listOf("", "  ", "ll-01", "\t")))
    }

    @Test fun spacesAroundALessonAreTrimmed() {
        assertEquals(listOf("ll-01"), TeacherLessons.normalize(listOf(" ll-01 ")))
    }

    @Test fun savingTheSameListAgainChangesNothing() {
        val once = TeacherLessons.normalize(listOf("ll-02", "ll-01"))
        assertEquals(once, TeacherLessons.normalize(once))
    }

    @Test fun aTeacherWithNoLessonsIsTeacherOfNothing() {
        assertTrue(TeacherLessons.isTeacherOfNothing(emptyList()))
        assertTrue(TeacherLessons.isTeacherOfNothing(null))
        assertFalse(TeacherLessons.isTeacherOfNothing(listOf("ll-01")))
    }
}
