package com.maat.legal.lessons

/**
 * One published lecture. The audio itself is not here: it is split into chunk
 * documents under the lecture, because the project has no file storage.
 *
 * A 15-minute lecture at 64 kbps is about 7 MB, so about 11 chunks.
 */
data class Lecture(
    val id: String,
    val title: String,
    val number: Int,
    val createdAtMillis: Long,
    val durationSeconds: Int,
    val sizeBytes: Long,
    val chunkCount: Int
) {
    companion object {
        const val COLLECTION = "lectures"
        const val CHUNKS = "chunks"

        /**
         * Raw audio bytes per chunk. Base64 is not used: the bytes go into a
         * Blob field, and a document must stay under 1 MiB, so 700 KB leaves
         * room for the field name and the index.
         */
        const val CHUNK_BYTES = 700 * 1024
    }
}
