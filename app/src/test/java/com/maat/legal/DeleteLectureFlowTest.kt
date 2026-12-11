package com.maat.legal

import com.maat.legal.lessons.FirebaseSubmissionBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ترتيب حذف المحاضرة: القراءة اللي فشلت أو مسح الـchunks اللي فشل بيوقفوا الطريق قبل مسح مستند
 * المحاضرة. الباج الأصلي كان بيكمّل على قراءة فاشلة، بيمسح المستند، بيرجع success، والـchunks بتفضل
 * معلقة في فايرستور.
 *
 * The order of a lecture delete: a failed chunk read or a failed chunk delete stops the way before
 * the lecture document goes. The original bug carried on after a failed read, deleted the document,
 * returned success, and left the chunks behind in Firestore.
 */
class DeleteLectureFlowTest {

    private class Recorder {
        var docDeleted = false
        var chunksDeleted: List<String>? = null
        var result: Result<Unit>? = null
    }

    private fun run(
        read: Result<List<String>>,
        chunksDelete: Result<Unit> = Result.success(Unit)
    ): Recorder {
        val r = Recorder()
        FirebaseSubmissionBackend().deleteLectureFlow(
            readChunks = { back -> back(read) },
            deleteChunks = { ids, back -> r.chunksDeleted = ids; back(chunksDelete) },
            deleteDoc = { back -> r.docDeleted = true; back(Result.success(Unit)) },
            done = { r.result = it }
        )
        return r
    }

    @Test fun aFailedChunkReadNeverDeletesTheLecture() {
        val r = run(Result.failure(IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions")))
        assertTrue("الحذف لازم يفشل", r.result!!.isFailure)
        assertFalse("المحاضرة اتمسحت والـchunks لسه هناك", r.docDeleted)
        assertNull("مفيش مسح للـchunks بعد قراءة فاشلة", r.chunksDeleted)
    }

    @Test fun aFailedChunkDeleteNeverDeletesTheLecture() {
        val r = run(Result.success(listOf("a", "b")), Result.failure(IllegalStateException("boom")))
        assertTrue(r.result!!.isFailure)
        assertEquals(listOf("a", "b"), r.chunksDeleted)
        assertFalse(r.docDeleted)
    }

    @Test fun aLectureWithChunksLosesTheChunksBeforeTheDocument() {
        val r = run(Result.success(listOf("a", "b")))
        assertEquals(listOf("a", "b"), r.chunksDeleted)
        assertTrue(r.docDeleted)
        assertTrue(r.result!!.isSuccess)
    }

    @Test fun aLectureWithoutChunksLosesTheDocumentAlone() {
        val r = run(Result.success(emptyList()))
        assertEquals(emptyList<String>(), r.chunksDeleted)
        assertTrue(r.docDeleted)
        assertTrue(r.result!!.isSuccess)
    }
}
