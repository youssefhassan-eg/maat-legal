package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.LegalDatabaseHelper
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ملخص الدرس القابل للتعديل: بيتحفظ للدرس، بيرجع زي ما اتكتب، ومسحه بيرجّعه فاضي.
 * The editable lesson summary: it is saved for the lesson, comes back as it was written, and clearing
 * it brings back an empty one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LessonSummaryTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun theSummaryIsSavedPerLessonAndCanBeCleared() {
        val db = LegalDatabaseHelper.getInstance(ctx)
        db.setLessonSummary("ll-01", "ملخصي الأول")
        assertEquals("ملخصي الأول", db.getLessonSummary("ll-01"))
        // درس تاني مالوش علاقة بملخص ده.
        // Another lesson is untouched by this one.
        assertEquals("", db.getLessonSummary("ll-02"))
        db.setLessonSummary("ll-01", "   ")
        assertEquals("", db.getLessonSummary("ll-01"))
    }
}
