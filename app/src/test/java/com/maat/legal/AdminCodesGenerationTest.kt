package com.maat.legal

import android.os.Looper
import com.maat.legal.lessons.AccessCode
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.ui.AdminCodesState
import com.maat.legal.ui.AdminCodesViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * جيل تحميل الأكواد: نتيجة استماع قديم مالهاش دعوة تتحط على تحميل جديد. الإلغاء مش فوري، فممكن استماع
 * قديم يكون جوه كتابة لما التحميل الجديد يبدأ — والجيل هو اللي بيمنع نتيجته إنها توصل.
 *
 * The codes load's generation: an old watch's answer has no business landing on a new load. Cancellation
 * is not immediate, so an old watch can be in the middle of a write when the new load starts, and the
 * generation is what keeps its answer off the new state.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdminCodesGenerationTest {

    /**
     * باك-إند بيبعت على قنوات بيمسكها التست، فيقدر يبعت نتيجة "استماع قديم" بعد ما تحميل جديد يبدأ —
     * وده اللي مش ممكن نعمله لو الاستماع كان بيرد على طول.
     *
     * A backend that sends on channels the test holds, so it can push an "old watch" answer after a new
     * load has started — which is impossible to arrange when the watch answers at once.
     */
    private class WatchFake : FakeBackend(SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")) {
        val codeFeeds = mutableListOf<MutableSharedFlow<Result<List<AccessCode>>>>()
        val mailFeeds = mutableListOf<MutableSharedFlow<Result<Set<String>>>>()

        override fun watchAdminCodes(): Flow<Result<List<AccessCode>>> =
            MutableSharedFlow<Result<List<AccessCode>>>(extraBufferCapacity = 8).also { codeFeeds += it }

        override fun watchAdminTeacherEmails(): Flow<Result<Set<String>>> =
            MutableSharedFlow<Result<Set<String>>>(extraBufferCapacity = 8).also { mailFeeds += it }
    }

    /** بينفّذ اللي اتحط على الخيط الرئيسي، فالاستماعات بتستقبل وبتكتب. */
    /** Runs what was posted on the main thread, so the watches receive and write. */
    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    @Test fun anOldWatchsAnswerNeverLandsOnANewLoad() {
        val fake = WatchFake()
        val vm = AdminCodesViewModel(fake)

        vm.start()
        settle()
        val old = AccessCode("MAAT-OLD1-0001", AccessCode.TYPE_STUDENT)
        fake.codeFeeds[0].tryEmit(Result.success(listOf(old)))
        settle()
        assertEquals("التحميل الأول بيرسم نتيجته", listOf(old), vm.state.value.codes?.getOrNull())

        val second = vm.start()
        settle()
        assertEquals("الحالة انتقلت للتحميل الجديد", second, vm.state.value.generation)
        assertNull("التحميل الجديد بيبدأ فاضي", vm.state.value.codes)

        // نتيجة الاستماع القديم توصل بعد ما التحميل الجديد بدأ.
        // The old watch's answer arrives after the new load has started.
        fake.codeFeeds[0].tryEmit(Result.success(listOf(AccessCode("MAAT-OLD2-0002", AccessCode.TYPE_STUDENT))))
        fake.mailFeeds[0].tryEmit(Result.success(setOf("old@example.com")))
        settle()
        assertNull("نتيجة استماع قديم ما بتوصلش للأكواد", vm.state.value.codes)
        assertNull("ولا لإيميلات المعلمين", vm.state.value.teacherEmails)
        assertEquals(second, vm.state.value.generation)

        // والاستماع الجديد بيوصل عادي.
        // The new watch's answer arrives as usual.
        val fresh = AccessCode("MAAT-NEW1-0003", AccessCode.TYPE_STUDENT)
        fake.codeFeeds[1].tryEmit(Result.success(listOf(fresh)))
        fake.mailFeeds[1].tryEmit(Result.success(setOf("new@example.com")))
        settle()
        assertEquals(listOf(fresh), vm.state.value.codes?.getOrNull())
        assertEquals(setOf("new@example.com"), vm.state.value.teacherEmails?.getOrNull())
    }

    @Test fun aStateOnlyBelongsToItsOwnLoad() {
        assertTrue(AdminCodesState(generation = 2).belongsTo(2))
        assertFalse("حالة جيل قديم ما بتترسمش على تحميل جديد", AdminCodesState(generation = 1).belongsTo(2))
    }
}
