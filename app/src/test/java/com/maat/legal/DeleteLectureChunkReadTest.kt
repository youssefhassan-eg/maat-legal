package com.maat.legal

import com.google.android.gms.tasks.Tasks
import com.maat.legal.lessons.FirebaseSubmissionBackend
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * حذف المحاضرة بيقرا الـchunks الأول. القراءة اللي فشلت مش معناها إن مفيش chunks: قبل الإصلاح كان
 * الكود بيكمّل على t.result الفاضية، بيمسح مستند المحاضرة، ويقول للمستخدم إن المسح نجح والـchunks
 * بتفضل في فايرستور. التست ده بيثبت إن الفشل بيرجع فشل.
 *
 * Deleting a lecture reads its chunks first. A failed read does not mean there are no chunks: before
 * the fix the code carried on with the empty t.result, deleted the lecture document, told the user
 * the delete succeeded, and left the chunks in Firestore. This test pins the failure down.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeleteLectureChunkReadTest {

    @Test fun aFailedChunkReadComesBackAsThatFailure() {
        val denied = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions")
        val failed = Tasks.forException<Unit>(denied)
        assertSame(denied, FirebaseSubmissionBackend().chunkReadFailure(failed))
    }

    @Test fun aSuccessfulChunkReadIsNotAFailure() {
        assertNull(FirebaseSubmissionBackend().chunkReadFailure(Tasks.forResult(Any())))
    }
}
