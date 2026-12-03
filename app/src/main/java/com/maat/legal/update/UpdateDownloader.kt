package com.maat.legal.update

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Downloads a release APK into the app's cache. Never throws; progress is reported from a background thread. */
object UpdateDownloader {
    fun download(url: String, dest: File, onProgress: (Int) -> Unit, done: (Result<File>) -> Unit) {
        Thread {
            try {
                dest.parentFile?.mkdirs()
                if (dest.exists()) dest.delete()
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.setRequestProperty("User-Agent", "maat-android")
                try {
                    val code = c.responseCode
                    if (code != 200) {
                        done(Result.failure(IllegalStateException("HTTP $code")))
                        return@Thread
                    }
                    val total = c.contentLengthLong
                    c.inputStream.use { input ->
                        dest.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var written = 0L
                            var last = -1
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
                    if (dest.length() <= 0L) done(Result.failure(IllegalStateException("empty file")))
                    else { onProgress(100); done(Result.success(dest)) }
                } finally {
                    c.disconnect()
                }
            } catch (e: Throwable) {
                done(Result.failure(e))
            }
        }.start()
    }
}
