package com.maat.legal.update

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * بينزّل ملف الـAPK في الكاش.
 *
 * - لو النت قطع في النص، الجزء اللي نزل بيفضل في ملف `.part` والمرة الجاية بتنزّل من عنده بـRange
 *   بدل ما تبدأ من الصفر.
 * - قبل ما يسلّم الملف بيتأكد من البصمة (SHA-256) اللي جاية مع الإصدار على GitHub، ولو مش مطابقة
 *   بيرمي الملف وبيرجع فشل بكود SHA256.
 *
 * Downloads the release APK into the cache.
 *
 * - A dropped connection leaves the bytes already received in a `.part` file, and the next attempt
 *   asks the server for the rest with a Range request instead of starting over.
 * - Before handing the file over it checks the SHA-256 the release publishes on GitHub, and a file
 *   that does not match is thrown away and reported as a SHA256 failure.
 *
 * Never throws; progress and the result are reported from a background thread.
 */
object UpdateDownloader {

    /** الملف اللي بيتجمّع فيه التنزيل قبل ما يكتمل. / Where the download gathers before it is complete. */
    fun partFileFor(dest: File): File = File(dest.path + ".part")

    fun download(
        url: String,
        dest: File,
        sha256: String = "",
        onProgress: (Int) -> Unit,
        done: (Result<File>) -> Unit
    ) {
        Thread {
            val part = partFileFor(dest)
            try {
                dest.parentFile?.mkdirs()
                if (dest.exists()) dest.delete()
                // الجزء اللي نزل قبل كده (لو النت قطع) هو نقطة البداية.
                // The bytes already received (after a dropped connection) are the starting point.
                var start = if (part.exists()) part.length() else 0L
                var conn = open(url, start)
                var code = conn.responseCode
                if (start > 0 && code == 416) {
                    // السيرفر مش عارف يكمل من النص: نبدأ من الأول.
                    // The server cannot resume from there: start over.
                    conn.disconnect(); part.delete(); start = 0L
                    conn = open(url, 0L); code = conn.responseCode
                }
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                    conn.disconnect()
                    done(Result.failure(IllegalStateException("HTTP $code")))
                    return@Thread
                }
                val resuming = code == HttpURLConnection.HTTP_PARTIAL && start > 0
                if (!resuming) { start = 0L; part.delete() }
                val length = conn.contentLengthLong
                val total = if (resuming && length > 0) start + length else length
                if (start > 0 && total > 0) onProgress((start * 100 / total).toInt().coerceIn(0, 100))
                var written = start
                var last = -1
                try {
                    conn.inputStream.use { input ->
                        FileOutputStream(part, resuming).use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                                written += n
                                if (total > 0) {
                                    val pct = (written * 100 / total).toInt().coerceIn(0, 100)
                                    if (pct != last && pct % 5 == 0) { last = pct; onProgress(pct) }
                                }
                            }
                            out.flush()
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                // الاتصال قفل قبل آخر بايت: الملف ناقص، والجزء بيفضل عشان المرة الجاية تكمّل.
                // The connection closed before the last byte: the file is short, and the part stays
                // so the next attempt continues from it.
                if (total > 0 && written < total) {
                    done(Result.failure(IllegalStateException("INCOMPLETE")))
                    return@Thread
                }
                if (part.length() <= 0L) {
                    done(Result.failure(IllegalStateException("empty file")))
                    return@Thread
                }
                val check = verify(part, sha256)
                if (check.isFailure) {
                    part.delete()
                    done(Result.failure(check.exceptionOrNull() ?: IllegalStateException("SHA256")))
                    return@Thread
                }
                if (!part.renameTo(dest)) {
                    part.copyTo(dest, overwrite = true)
                    part.delete()
                }
                onProgress(100)
                done(Result.success(dest))
            } catch (e: Throwable) {
                // النت قطع أو أي خطأ تاني: الجزء بيفضل مكانه، والمرة الجاية بتنزّل من عنده.
                // The connection dropped or something else failed: the part stays where it is, and
                // the next attempt downloads from there.
                done(Result.failure(e))
            }
        }.start()
    }

    private fun open(url: String, from: Long): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "maat-android")
        if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
        return c
    }

    /**
     * بيتأكد إن الملف اللي نزل هو اللي اتعلن عنه. البصمة الفاضية أو الناقصة أو اللي مش ٦٤ حرف
     * hex معناها إن مفيش بصمة ننشرها، فالتحديث بيترفض بكود NO_DIGEST بدل ما يعدي من غير تحقق.
     *
     * Checks the downloaded file is the one that was announced. An empty fingerprint, a short one or
     * one that is not 64 hex characters means there is no fingerprint to publish, so the update is
     * refused with the NO_DIGEST code instead of going through unverified.
     */
    fun verify(file: File, sha256: String): Result<Unit> {
        val expected = sha256.trim().lowercase()
        // مفيش بصمة نقارنها: فشل صريح، مش نجاح صامت.
        // Nothing to compare: an explicit failure, not a silent success.
        if (expected.length != 64 || !expected.all { it in "0123456789abcdef" }) {
            return Result.failure(IllegalStateException("NO_DIGEST"))
        }
        val actual = sha256Of(file)
        return if (actual.equals(expected, ignoreCase = true)) Result.success(Unit)
        else Result.failure(IllegalStateException("SHA256"))
    }

    /** SHA-256 للملف، بحروف صغيرة. / The file's SHA-256, in lower case. */
    fun sha256Of(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        val sb = StringBuilder()
        for (b in md.digest()) sb.append("%02x".format(b.toInt() and 0xFF))
        return sb.toString()
    }
}
