package com.maat.legal.lessons

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * The audio of published lectures on this device, and the resumable download
 * that brings it here.
 *
 * A download writes into a .part file and records how many chunks are already
 * in it, so a dropped connection costs one retry, not the whole lecture.
 */
class LectureStore(private val context: Context) {

    private fun dir(): File = File(context.filesDir, "lectures").also { it.mkdirs() }

    fun file(l: Lecture): File = File(dir(), "lecture_${l.id}.m4a")
    fun partFile(l: Lecture): File = File(dir(), "lecture_${l.id}.part")
    private fun manifestFile(l: Lecture): File = File(dir(), "lecture_${l.id}.part.json")

    fun isDownloaded(l: Lecture): Boolean = file(l).let { it.exists() && it.length() > 0 }

    /** How many chunks are already written into the .part file. */
    fun doneChunks(l: Lecture): Int {
        val m = manifestFile(l)
        if (!m.exists() || !partFile(l).exists()) return 0
        return try {
            JSONObject(m.readText()).optInt("done", 0)
        } catch (e: Throwable) {
            0
        }
    }

    fun hasPartial(l: Lecture): Boolean = doneChunks(l) > 0 && !isDownloaded(l)

    fun delete(l: Lecture) {
        file(l).delete(); partFile(l).delete(); manifestFile(l).delete()
    }

    /**
     * Downloads (or continues downloading) the audio. [onProgress] gets
     * (chunks written, chunks total). Never throws; a failure leaves the
     * .part file and its count in place so the next attempt resumes.
     */
    fun download(
        backend: SubmissionBackend,
        l: Lecture,
        onProgress: (Int, Int) -> Unit,
        done: (Result<File>) -> Unit
    ) {
        com.maat.legal.util.AppExecutors.networkIO.execute {
            try {
                if (isDownloaded(l)) { done(Result.success(file(l))); return@execute }
                val total = l.chunkCount
                if (total <= 0) { done(Result.failure(IllegalStateException("EMPTY"))); return@execute }
                var start = doneChunks(l).coerceIn(0, total)
                val part = partFile(l)
                if (start > 0) {
                    // Cut back to a whole number of chunks so a half-written chunk
                    // from an interrupted attempt is never kept.
                    val keep = start.toLong() * Lecture.CHUNK_BYTES
                    if (part.length() > keep) {
                        java.io.RandomAccessFile(part, "rw").use { it.setLength(keep) }
                    }
                } else {
                    part.delete()
                    part.createNewFile()
                }
                onProgress(start, total)
                var index = start
                while (index < total) {
                    var result: Result<ByteArray>? = null
                    val latch = java.util.concurrent.CountDownLatch(1)
                    backend.fetchLectureChunk(l.id, index) { r -> result = r; latch.countDown() }
                    latch.await(60, java.util.concurrent.TimeUnit.SECONDS)
                    val bytes = result?.getOrNull()
                    if (bytes == null) {
                        done(Result.failure(result?.exceptionOrNull() ?:IllegalStateException("TIMEOUT")))
                        return@execute
                    }
                    FileOutputStream(part, true).use { it.write(bytes) }
                    index++
                    writeManifest(l, index)
                    onProgress(index, total)
                }
                val target = file(l)
                if (target.exists()) target.delete()
                if (part.renameTo(target)) {
                    manifestFile(l).delete()
                    done(Result.success(target))
                } else {
                    done(Result.failure(IllegalStateException("RENAME")))
                }
            } catch (e: Throwable) {
                Log.w("LectureStore", "Download failed, the part file is kept", e)
                com.maat.legal.util.ErrorLog.record(context, "lecture_download", e)
                done(Result.failure(e))
            }
        }
    }

    private fun writeManifest(l: Lecture, done: Int) {
        try {
            manifestFile(l).writeText(JSONObject().put("done", done).toString())
        } catch (e: Throwable) {
            Log.w("LectureStore", "Could not record download progress", e)
        }
    }
}
