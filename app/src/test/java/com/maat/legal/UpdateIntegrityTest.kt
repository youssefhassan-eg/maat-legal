package com.maat.legal

import com.maat.legal.update.UpdateChecker
import com.maat.legal.update.UpdateDownloader
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * بند ٩: البصمة والاستكمال.
 *
 * - البصمة اللي الإصدار بينشرها بتتقرا، والملف اللي مش مطابق بيرجع فشل بكود SHA256 ومش بيتسلّم.
 * - لو النت قطع في النص، الجزء اللي نزل بيفضل، والمرة الجاية بتنزّل من عنده بـRange بدل ما تبدأ من
 *   الصفر — والاختبار ده بيشغّل سيرفر محلي بيقطع الاتصال فعلًا.
 *
 * السيرفر هنا مبني على [ServerSocket] وبس: مفيش سيرفر HTTP جاهز من الـJDK، عشان اختبارات الوحدة
 * بتترجم على `android.jar` المزيّف اللي مفيهوش الحزم الداخلية بتاعة الـJDK. البورت بيختاره النظام (0) فمفيش
 * تعارض، والسوكيت بيتقفل في `finally` فمفيش thread بيفضل شغال.
 *
 * Item 9: the fingerprint and resuming.
 *
 * - The fingerprint the release publishes is read, and a file that does not match comes back as a
 *   SHA256 failure and is never handed over.
 * - A dropped connection keeps the bytes received, and the next attempt asks for the rest with a
 *   Range request instead of starting over — this test runs a local server that really does cut the
 *   connection.
 *
 * The server here is built on [ServerSocket] alone: no ready-made JDK HTTP server, because unit tests
 * compile against the mockable `android.jar`, which carries none of the JDK's internal packages. The port is picked by
 * the system (0) so nothing collides, and the socket is closed in `finally` so no thread stays alive.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateIntegrityTest {

    private lateinit var dir: File
    private var server: LocalServer? = null

    @Before fun setUp() {
        dir = File(System.getProperty("java.io.tmpdir"), "maat-update-test-" + System.nanoTime())
        dir.mkdirs()
    }

    @After fun tearDown() {
        server?.close()
        dir.deleteRecursively()
    }

    @Test fun theDigestOnTheReleaseIsReadInLowerCaseAndABadOneIsIgnored() {
        val hex = "a".repeat(64)
        assertEquals(hex, UpdateChecker.digestOf("sha256:$hex"))
        assertEquals(hex, UpdateChecker.digestOf("SHA256:" + hex.uppercase()))
        // أي صيغة تانية أو بصمة مش ٦٤ حرف بترجع فاضي: مفيش حاجة نقارنها.
        // Any other form, or one that is not 64 characters, gives empty: nothing to compare.
        assertEquals("", UpdateChecker.digestOf(""))
        assertEquals("", UpdateChecker.digestOf("md5:$hex"))
        assertEquals("", UpdateChecker.digestOf("sha256:abc"))
    }

    @Test fun aReleaseWithADigestCarriesItToTheDownloader() {
        val hex = "b".repeat(64)
        val json = """{"tag_name":"v31","body":"","assets":[{"name":"maat.apk","browser_download_url":"https://example.invalid/maat.apk","size":10,"digest":"sha256:$hex"}]}"""
        val info = UpdateChecker.parse(json)
        assertNotNull(info)
        assertEquals(31, info!!.versionCode)
        assertEquals(hex, info.sha256)
        // وإصدار من غير بصمة بيفضل فاضي، مش بيفشل.
        // A release with no digest stays empty instead of failing.
        val noDigest = UpdateChecker.parse("""{"tag_name":"v31","assets":[{"name":"maat.apk","browser_download_url":"https://example.invalid/maat.apk","size":10}]}""")
        assertEquals("", noDigest!!.sha256)
    }

    @Test fun aFileThatDoesNotMatchTheFingerprintIsRefused() {
        val f = File(dir, "apk.bin")
        f.writeBytes(byteArrayOf(1, 2, 3, 4))
        val good = UpdateDownloader.sha256Of(f)
        assertEquals(64, good.length)
        assertTrue(UpdateDownloader.verify(f, good).isSuccess)
        // بصمة غلط بترجع فشل بكود SHA256.
        // A wrong fingerprint comes back as a SHA256 failure.
        val bad = UpdateDownloader.verify(f, "0".repeat(64))
        assertTrue(bad.isFailure)
        assertEquals("SHA256", bad.exceptionOrNull()?.message)
        // ومفيش بصمة منشورة، أو بصمة ناقصة، أو واحدة مش ٦٤ حرف hex: فشل صريح بكود NO_DIGEST.
        // No published fingerprint, a short one, or one that is not 64 hex characters: an explicit
        // NO_DIGEST failure.
        val none = UpdateDownloader.verify(f, "")
        assertTrue(none.isFailure)
        assertEquals("NO_DIGEST", none.exceptionOrNull()?.message)
        assertEquals("NO_DIGEST", UpdateDownloader.verify(f, "abc").exceptionOrNull()?.message)
        assertEquals("NO_DIGEST", UpdateDownloader.verify(f, "z".repeat(64)).exceptionOrNull()?.message)
    }

    @Test fun aDroppedConnectionLeavesThePartAndTheNextAttemptResumesIt() {
        val payload = ByteArray(200_000) { (it % 251).toByte() }
        val full = File(dir, "full.bin").apply { writeBytes(payload) }
        val expected = UpdateDownloader.sha256Of(full)
        val ranges = ArrayList<String?>()
        val srv = LocalServer { range, out ->
            synchronized(ranges) { ranges.add(range) }
            val first = synchronized(ranges) { ranges.size == 1 }
            if (first) {
                // أول محاولة: بيعلن الطول الكامل وبيبعت جزء بس، وبعدها السوكيت بيتقفل.
                // First attempt: announces the full length, sends part of it only, then the socket closes.
                respond(out, "200 OK", payload.size.toLong())
                out.write(payload, 0, 80_000)
                out.flush()
            } else {
                val from = range?.removePrefix("bytes=")?.removeSuffix("-")?.toIntOrNull() ?: 0
                respond(out, "206 Partial Content", (payload.size - from).toLong())
                out.write(payload, from, payload.size - from)
                out.flush()
            }
        }
        srv.start()
        server = srv
        val url = "http://127.0.0.1:" + srv.port + "/apk"
        val dest = File(dir, "maat.apk")

        val first = download(url, dest, expected)
        assertTrue("the first attempt fails because the connection was cut", first.isFailure)
        val part = UpdateDownloader.partFileFor(dest)
        assertEquals("the bytes received stay in the part file", 80_000L, part.length())
        assertTrue("no finished file yet", !dest.exists())

        val second = download(url, dest, expected)
        assertTrue("the second attempt finishes: " + second.exceptionOrNull()?.message, second.isSuccess)
        assertEquals(expected, UpdateDownloader.sha256Of(dest))
        assertEquals("the whole file arrived", payload.size.toLong(), dest.length())
        assertTrue("the part file is gone once the file is complete", !part.exists())
        val secondRange = synchronized(ranges) { ranges.getOrNull(1) }
        assertEquals("the second attempt asks for the rest", "bytes=80000-", secondRange)
    }

    @Test fun aDownloadWithoutADigestIsRefusedAndTheFileIsNotHandedOver() {
        val payload = ByteArray(1000) { (it % 97).toByte() }
        val srv = LocalServer { _, out ->
            respond(out, "200 OK", payload.size.toLong())
            out.write(payload)
            out.flush()
        }
        srv.start()
        server = srv
        val dest = File(dir, "maat.apk")
        val result = download("http://127.0.0.1:" + srv.port + "/apk", dest, "")
        // إصدار من غير بصمة: التنزيل بينجح في السكة وبيترفض في الآخر، والملف مايتسلّمش.
        // A release with no fingerprint: the download runs, then it is refused, and no file is handed over.
        assertTrue("a release with no fingerprint is refused", result.isFailure)
        assertEquals("NO_DIGEST", result.exceptionOrNull()?.message)
        assertTrue("no finished file is handed over", !dest.exists())
        assertTrue("the part file is thrown away", !UpdateDownloader.partFileFor(dest).exists())
    }

    /** بينادي التنزيل وبينتظر النتيجة. */
    /** Runs the download and waits for the result. */
    private fun download(url: String, dest: File, sha256: String): Result<File> {
        val latch = CountDownLatch(1)
        var answer: Result<File>? = null
        UpdateDownloader.download(url, dest, sha256, { }) { r -> answer = r; latch.countDown() }
        assertTrue("the download has to answer", latch.await(30, TimeUnit.SECONDS))
        return answer!!
    }

    /** سطر حالة الرد مع الطول اللي إحنا هنبعته بالظبط. */
    /** The response's status line with exactly the length we are about to send. */
    private fun respond(out: OutputStream, status: String, length: Long) {
        out.write(
            ("HTTP/1.1 " + status + "\r\n" +
                "Content-Length: " + length + "\r\n" +
                "Content-Type: application/octet-stream\r\n" +
                "Connection: close\r\n\r\n").toByteArray()
        )
        out.flush()
    }

    /** بيقرا سطر الطلب والهيدرز لحد سطر فاضي، وبيرجع قيمة Range لو موجودة. */
    /** Reads the request line and the headers up to the empty line, and returns the Range value if any. */
    private fun readRequest(input: InputStream): String? {
        val head = StringBuilder()
        var state = 0
        while (head.length < 8192) {
            val b = input.read()
            if (b < 0) break
            head.append(b.toChar())
            state = when {
                b == '\r'.code && (state == 0 || state == 2) -> state + 1
                b == '\n'.code && (state == 1 || state == 3) -> state + 1
                else -> 0
            }
            if (state == 4) break
        }
        for (line in head.lineSequence()) {
            if (line.startsWith("Range:", ignoreCase = true)) {
                return line.substringAfter(':').trim()
            }
        }
        return null
    }

    /**
     * سيرفر محلي على 127.0.0.1 ببورت بيختاره النظام، بيخدم طلب ورا طلب على thread واحد شغال في
     * الخلفية. `ServerSocket` و`java.io` وبس — مفيش أي مكتبة زيادة على classpath الاختبارات.
     *
     * A local server on 127.0.0.1 with a port the system picks, serving one request after another on
     * a single background thread. `ServerSocket` and `java.io` only — nothing extra on the test
     * classpath.
     */
    private inner class LocalServer(private val handler: (String?, OutputStream) -> Unit) {
        private val socket = ServerSocket(0, 8, InetAddress.getLoopbackAddress())

        val port: Int get() = socket.localPort

        private val thread = Thread {
            try {
                while (!socket.isClosed) {
                    val client = socket.accept()
                    try {
                        client.soTimeout = 20_000
                        val input = BufferedInputStream(client.getInputStream())
                        val range = readRequest(input)
                        val out = client.getOutputStream()
                        handler(range, out)
                        out.flush()
                    } catch (e: Throwable) {
                        // القطع في نص الرد هو اللي الاختبار عايزه، مش خطأ.
                        // A cut in the middle of a response is the point, not a failure.
                    } finally {
                        try { client.close() } catch (e: Throwable) { }
                    }
                }
            } catch (e: Throwable) {
                // السوكيت اتقفل في نهاية الاختبار، فـaccept رمى — ده الطبيعي.
                // The socket was closed at the end of the test, so accept threw — that is expected.
            }
        }

        fun start() {
            thread.isDaemon = true
            thread.start()
        }

        fun close() {
            try { socket.close() } catch (e: Throwable) { }
            try { thread.join(5_000) } catch (e: Throwable) { }
        }
    }
}
