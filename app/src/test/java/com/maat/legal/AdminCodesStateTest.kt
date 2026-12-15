package com.maat.legal

import com.maat.legal.lessons.AccessCode
import com.maat.legal.ui.AdminCodesState
import com.maat.legal.ui.codesFrom
import com.maat.legal.ui.teacherEmailsFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * حارس الجيل على الحالة نفسها: نتيجة استماع جيل قديم بترجع الحالة زي ما هي، فمفيش سكة توصل بيها لتحميل
 * جديد. التست بينادي الدالة اللي الاستماع بيناديها (مش الاستماع)، فلو الحارس اتشال من الدالة التست
 * بيحمر — وده اللي الاستماع لوحده مايقدرش يثبته.
 *
 * The generation guard on the state itself: an old generation's answer gives the state back unchanged,
 * so there is no way for it to reach a new load. The test calls the function the watch calls, not the
 * watch, so removing the guard from that function turns the test red — which the watch alone cannot show.
 */
class AdminCodesStateTest {

    @Test fun anOldGenerationsCodesNeverLandOnANewState() {
        val fresh = AdminCodesState(generation = 2)
        val old = Result.success(listOf(AccessCode("MAAT-OLD1-0001", AccessCode.TYPE_STUDENT)))

        assertEquals("حالة جيل ٢ ما اتغيّرتش لما جت نتيجة جيل ١", fresh, fresh.codesFrom(1, old))
        assertNull("ولا الأكواد اتحطت على التحميل الجديد", fresh.codesFrom(1, old).codes)
        assertEquals("والجيل فضل زي ما هو", 2, fresh.codesFrom(1, old).generation)
    }

    @Test fun anOldGenerationsTeacherEmailsNeverLandOnANewState() {
        val fresh = AdminCodesState(generation = 2)
        val old = Result.success(setOf("old@example.com"))

        assertEquals("حالة جيل ٢ ما اتغيّرتش لما جت إيميلات جيل ١", fresh, fresh.teacherEmailsFrom(1, old))
        assertNull("ولا الإيميلات اتحطت على التحميل الجديد", fresh.teacherEmailsFrom(1, old).teacherEmails)
    }

    @Test fun anOldGenerationsFailureLeavesTheStateAlone() {
        val codes = listOf(AccessCode("MAAT-NEW1-0003", AccessCode.TYPE_STUDENT))
        val live = AdminCodesState(generation = 3, codes = Result.success(codes), teacherEmails = Result.success(setOf("new@example.com")))
        val oldFailure = Result.failure<Set<String>>(IllegalStateException("OLD_LOAD"))

        assertEquals("فشل استماع قديم ما بيمسحش اللي التحميل الشغال جابه", live, live.codesFrom(2, Result.failure(IllegalStateException("OLD_LOAD"))))
        assertEquals("ولا إيميلات المعلمين", live, live.teacherEmailsFrom(2, oldFailure))
    }

    @Test fun theRunningGenerationsAnswerLands() {
        val fresh = AdminCodesState(generation = 2)
        val codes = listOf(AccessCode("MAAT-NEW1-0003", AccessCode.TYPE_STUDENT))

        assertEquals(codes, fresh.codesFrom(2, Result.success(codes)).codes?.getOrNull())
        assertEquals(setOf("new@example.com"), fresh.teacherEmailsFrom(2, Result.success(setOf("new@example.com"))).teacherEmails?.getOrNull())
        assertEquals("والجيل ما بيتغيّرش بالكتابة", 2, fresh.codesFrom(2, Result.success(codes)).generation)
    }

    @Test fun aStateOnlyBelongsToItsOwnLoad() {
        assertTrue(AdminCodesState(generation = 2).belongsTo(2))
        assertFalse("حالة جيل قديم ما بترسمش على تحميل جديد", AdminCodesState(generation = 1).belongsTo(2))
    }
}
