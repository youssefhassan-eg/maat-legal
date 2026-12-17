package com.maat.legal.lessons

import com.google.firebase.firestore.FieldValue
import com.google.android.gms.tasks.Task

/**
 * المحاضرات: النشر بالقطعة، والقائمة، وتنزيل القطعة، والحذف بالترتيب.
 *
 * Lectures: publishing in chunks, the list, downloading a chunk, and the ordered
 * delete.
 */
class FirebaseLessonsBackend : LessonsBackend {

    /**
     * سبب فشل قراءة الـchunks، أو null لو القراءة نجحت. القراءة اللي فشلت مش معناها إن مفيش chunks،
     * فحذف المحاضرة بعدها بيسيب الـchunks معلقة ويقول للمستخدم إن المسح نجح.
     *
     * Why a chunk read failed, or null when it succeeded. A failed read does not mean there are no
     * chunks, so deleting the lecture after it leaves the chunks behind and still reports success.
     */
    internal fun chunkReadFailure(t: Task<*>): Throwable? =
        if (t.isSuccessful) null else (t.exception ?: IllegalStateException("failed"))

    // -------------------------------------------------------------- lectures
    override fun publishLecture(
        title: String,
        audio: ByteArray,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        done: (Result<Lecture>) -> Unit
    ) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val user = signedInUser() ?: return done(Result.failure(IllegalStateException("no user")))
            if (audio.isEmpty()) return done(Result.failure(IllegalStateException("EMPTY_AUDIO")))
            val total = (audio.size + Lecture.CHUNK_BYTES - 1) / Lecture.CHUNK_BYTES
            val ref = d.collection(Lecture.COLLECTION).document()
            // The number is only a default title helper: "٧ محاضرة". Ordering is by creation time.
            d.collection(Lecture.COLLECTION).get().addOnCompleteListener { listed ->
                val highest = listed.result?.documents?.mapNotNull { it.getLong("number")?.toInt() }?.maxOrNull() ?: 0
                val number = highest + 1
                val writtenChunks = ArrayList<Int>()

                fun cleanup() {
                    for (i in writtenChunks) ref.collection(Lecture.CHUNKS).document(i.toString()).delete()
                }

                fun writeMeta() {
                    val data = HashMap<String, Any>()
                    data["title"] = title
                    data["number"] = number
                    data["durationSeconds"] = durationSeconds
                    data["sizeBytes"] = audio.size.toLong()
                    data["chunkCount"] = total
                    data["createdAt"] = FieldValue.serverTimestamp()
                    data["createdBy"] = user.uid
                    data["email"] = user.email
                    ref.set(data).addOnCompleteListener { t ->
                        if (!t.isSuccessful) {
                            cleanup()
                            done(Result.failure(t.exception ?: IllegalStateException("meta failed")))
                            return@addOnCompleteListener
                        }
                        done(Result.success(Lecture(ref.id, title, number, System.currentTimeMillis(), durationSeconds, audio.size.toLong(), total)))
                    }
                }

                fun writeChunk(index: Int) {
                    if (index >= total) { writeMeta(); return }
                    val from = index * Lecture.CHUNK_BYTES
                    val to = minOf(audio.size, from + Lecture.CHUNK_BYTES)
                    val part = audio.copyOfRange(from, to)
                    ref.collection(Lecture.CHUNKS).document(index.toString())
                        .set(mapOf("data" to com.google.firebase.firestore.Blob.fromBytes(part), "i" to index))
                        .addOnCompleteListener { t ->
                            if (!t.isSuccessful) {
                                cleanup()
                                done(Result.failure(t.exception ?:IllegalStateException("chunk failed")))
                                return@addOnCompleteListener
                            }
                            writtenChunks.add(index)
                            onProgress?.invoke(writtenChunks.size, total)
                            writeChunk(index + 1)
                        }
                }

                writeChunk(0)
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /**
     * نفس نشر المحاضرة، بس بيقرا الملف قطعة قطعة من الستريم بدل ما يقراه كله في الذاكرة.
     * The same publish, but reading the file chunk by chunk from the stream instead of all at once.
     */
    override fun publishLectureFile(
        title: String,
        sizeBytes: Long,
        open: () -> java.io.InputStream,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        done: (Result<Lecture>) -> Unit
    ) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val user = signedInUser() ?: return done(Result.failure(IllegalStateException("no user")))
            if (sizeBytes <= 0L) return done(Result.failure(IllegalStateException("EMPTY_AUDIO")))
            val chunk = Lecture.CHUNK_BYTES
            val total = ((sizeBytes + chunk - 1) / chunk).toInt()
            val ref = d.collection(Lecture.COLLECTION).document()
            val stream = try { open() } catch (e: Throwable) { return done(Result.failure(e)) }
            d.collection(Lecture.COLLECTION).get().addOnCompleteListener { listed ->
                val highest = listed.result?.documents?.mapNotNull { it.getLong("number")?.toInt() }?.maxOrNull() ?: 0
                val number = highest + 1
                val writtenChunks = ArrayList<Int>()

                fun closeQuietly() { try { stream.close() } catch (e: java.io.IOException) {
                    // قفل الstream بعد القراية: لو مقفول خلاص مفيش حاجة تتقفل.
                    // Closing the stream after reading: already closed means nothing left to close.
                } }

                fun cleanup() {
                    closeQuietly()
                    for (i in writtenChunks) ref.collection(Lecture.CHUNKS).document(i.toString()).delete()
                }

                fun writeMeta() {
                    closeQuietly()
                    val data = HashMap<String, Any>()
                    data["title"] = title
                    data["number"] = number
                    data["durationSeconds"] = durationSeconds
                    data["sizeBytes"] = sizeBytes
                    data["chunkCount"] = total
                    data["createdAt"] = FieldValue.serverTimestamp()
                    data["createdBy"] = user.uid
                    data["email"] = user.email
                    ref.set(data).addOnCompleteListener { t ->
                        if (!t.isSuccessful) {
                            done(Result.failure(t.exception ?: IllegalStateException("meta failed")))
                            return@addOnCompleteListener
                        }
                        done(Result.success(Lecture(ref.id, title, number, System.currentTimeMillis(), durationSeconds, sizeBytes, total)))
                    }
                }

                fun writeChunk(index: Int) {
                    if (index >= total) { writeMeta(); return }
                    val part = try { readChunk(stream, chunk) } catch (e: Throwable) {
                        cleanup(); done(Result.failure(e)); return
                    }
                    if (part.isEmpty()) {
                        // الملف أقصر من حجمه المسجل، فبنوقف بدل ما نبعت محاضرة ناقصة.
                        // The file is shorter than its recorded size, so stop rather than ship a short lecture.
                        cleanup(); done(Result.failure(IllegalStateException("SHORT_AUDIO"))); return
                    }
                    ref.collection(Lecture.CHUNKS).document(index.toString())
                        .set(mapOf("data" to com.google.firebase.firestore.Blob.fromBytes(part), "i" to index))
                        .addOnCompleteListener { t ->
                            if (!t.isSuccessful) {
                                cleanup()
                                done(Result.failure(t.exception ?:IllegalStateException("chunk failed")))
                                return@addOnCompleteListener
                            }
                            writtenChunks.add(index)
                            onProgress?.invoke(writtenChunks.size, total)
                            writeChunk(index + 1)
                        }
                }

                writeChunk(0)
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** بيقرا لحد حجم القطعة من الستريم، وبيرجع اللي لقاه. */
    private fun readChunk(input: java.io.InputStream, size: Int): ByteArray {
        val buf = ByteArray(size)
        var filled = 0
        while (filled < size) {
            val got = input.read(buf, filled, size - filled)
            if (got <= 0) break
            filled += got
        }
        return if (filled == size) buf else buf.copyOf(filled)
    }

    override fun listLectures(done: (Result<List<Lecture>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(Lecture.COLLECTION).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                val list = t.result?.documents?.map { doc ->
                    Lecture(
                        id = doc.id,
                        title = doc.getString("title").orEmpty(),
                        number = doc.getLong("number")?.toInt() ?: 0,
                        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                        durationSeconds = doc.getLong("durationSeconds")?.toInt() ?: 0,
                        sizeBytes = doc.getLong("sizeBytes") ?: 0L,
                        chunkCount = doc.getLong("chunkCount")?.toInt() ?: 0
                    )
                }.orEmpty()
                done(Result.success(list.sortedByDescending { it.createdAtMillis }))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun fetchLectureChunk(lectureId: String, index: Int, done: (Result<ByteArray>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(Lecture.COLLECTION).document(lectureId).collection(Lecture.CHUNKS)
                .document(index.toString()).get().addOnCompleteListener { t ->
                    if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    val blob = t.result?.getBlob("data")
                    if (blob == null) done(Result.failure(IllegalStateException("NO_CHUNK")))
                    else done(Result.success(blob.toBytes()))
                }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun deleteLecture(id: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val ref = d.collection(Lecture.COLLECTION).document(id)
            val chunks = ref.collection(Lecture.CHUNKS)
            deleteLectureFlow(
                readChunks = { back ->
                    chunks.get().addOnCompleteListener { t ->
                        // قراءة الـchunks اللي فشلت مش معناها إن مفيش chunks: لو كملنا هنا بنمسح
                        // المحاضرة ونسيب الـchunks معلقة، وبنقول للمستخدم إن المسح نجح.
                        // A failed read of the chunks does not mean there are none: carrying on here
                        // would delete the lecture, leave its chunks behind, and still report success.
                        chunkReadFailure(t)?.let { return@addOnCompleteListener back(Result.failure(it)) }
                        back(Result.success(t.result?.documents.orEmpty().map { it.id }))
                    }
                },
                deleteChunks = { ids, back ->
                    if (ids.isEmpty()) {
                        back(Result.success(Unit))
                    } else {
                        val batch = d.batch()
                        ids.forEach { batch.delete(chunks.document(it)) }
                        batch.commit().addOnCompleteListener { c -> back(if (c.isSuccessful) Result.success(Unit) else fail(c)) }
                    }
                },
                deleteDoc = { back ->
                    ref.delete().addOnCompleteListener { del -> back(if (del.isSuccessful) Result.success(Unit) else fail(del)) }
                },
                done = done
            )
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /**
     * ترتيب الحذف: اقرا الـchunks، وبعدين امسحهم، وبعدين امسح مستند المحاضرة. القراءة اللي فشلت أو
     * مسح الـchunks اللي فشل بيوقفوا الطريق قبل مسح المستند، عشان مايفضلش حاجة معلقة في فايرستور
     * والمستخدم بيسمع إن المسح نجح.
     *
     * The order of a delete: read the chunks, delete them, then delete the lecture document. A failed
     * read or a failed chunk delete stops the way before the document goes, so nothing is left behind
     * in Firestore while the user is told the delete worked.
     *
     * It sits outside the Firestore calls so the order itself can be tested without an emulator.
     */
    internal fun deleteLectureFlow(
        readChunks: ((Result<List<String>>) -> Unit) -> Unit,
        deleteChunks: (List<String>, (Result<Unit>) -> Unit) -> Unit,
        deleteDoc: ((Result<Unit>) -> Unit) -> Unit,
        done: (Result<Unit>) -> Unit
    ) {
        readChunks { read ->
            if (read.isFailure) {
                return@readChunks done(Result.failure(read.exceptionOrNull() ?: IllegalStateException("failed")))
            }
            deleteChunks(read.getOrNull().orEmpty()) { chunks ->
                if (chunks.isFailure) {
                    return@deleteChunks done(Result.failure(chunks.exceptionOrNull() ?: IllegalStateException("failed")))
                }
                deleteDoc { done(it) }
            }
        }
    }
}
