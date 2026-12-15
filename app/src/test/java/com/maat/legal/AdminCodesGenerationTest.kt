package com.maat.legal

import android.os.Looper
import com.maat.legal.lessons.AccessCode
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.ui.AdminCodesViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * التحميل الجديد بيمسح اللي قبله: الحالة بترجع فاضي والاستماع القديم بيتقفل، فمفيش حد سامع نتيجته.
 * حارس الجيل نفسه على الحالة ليه تست لوحده في [AdminCodesStateTest]، لأن الاستماع المقفول مش بيثبته.
 *
 * A new load wipes the one before it: the state comes back empty and the old watch is closed, so nobody
 * is listening for its answer. The generation guard on the state itself has its own test in
 * [AdminCodesStateTest], because a closed watch does not prove it.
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

    /**
     * باك-إند بيرد على طول أول ما حد يسمع، زي أول لقطة من فايرستور. الرد ممكن يوصل جوه start نفسها،
     * والحارس لازم يقبله: ده التحميل العادي مش سباق.
     *
     * A backend that answers the moment someone listens, the way Firestore's first snapshot does. The
     * answer can arrive inside start itself, and the guard has to accept it: that is the normal load,
     * not a race.
     */
    private class EagerFake : FakeBackend(SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")) {
        val code = AccessCode("MAAT-NOW1-0001", AccessCode.TYPE_STUDENT)
        override fun watchAdminCodes(): Flow<Result<List<AccessCode>>> = flowOf(Result.success(listOf(code)))
        override fun watchAdminTeacherEmails(): Flow<Result<Set<String>>> = flowOf(Result.success(setOf("t@example.com")))
    }

    /** بينفّذ اللي اتحط على الخيط الرئيسي، فالاستماعات بتستقبل وبتكتب. */
    /** Runs what was posted on the main thread, so the watches receive and write. */
    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    @Test fun aNormalLoadLandsWithNoRace() {
        val fake = EagerFake()
        val vm = AdminCodesViewModel(fake)

        vm.start()
        settle()

        assertEquals("تحميل عادي واحد بيسجل أكواده", listOf(fake.code), vm.state.value.codes?.getOrNull())
        assertEquals("وإيميلات معلمينه", setOf("t@example.com"), vm.state.value.teacherEmails?.getOrNull())
        assertEquals("والحالة على جيل التحميل الشغال", vm.currentGeneration, vm.state.value.generation)
    }

    @Test fun aNewLoadStartsEmptyAndClosesTheOldWatch() {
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

        // الاستماع القديم اتقفل، فاللي بيتبعت على قناته مفيش حد سامعه.
        // The old watch is closed, so nothing is listening to what is sent on its channel.
        fake.codeFeeds[0].tryEmit(Result.success(listOf(AccessCode("MAAT-OLD2-0002", AccessCode.TYPE_STUDENT))))
        fake.mailFeeds[0].tryEmit(Result.success(setOf("old@example.com")))
        settle()
        assertNull("التحميل الجديد فضل فاضي بعد ما التحميل القديم بعت", vm.state.value.codes)
        assertNull("ولا إيميلات المعلمين", vm.state.value.teacherEmails)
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
}
