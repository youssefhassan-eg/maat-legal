package com.maat.legal

import com.maat.legal.update.UpdateChecker
import com.maat.legal.update.UpdateDownloader
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * بند ٩: البصمة والاستكمال.
 *
 * - البصمة اللي الإصدار بينشرها بتتقرا، والملف اللي مش مطابق بيرجع فشل بكود SHA256 ومش بيتسلّم.
 * - لو النت قطع في النص، الجزء اللي نزل بيفضل، والمرة الجاية بتنزّل من عنده بـRange بدل ما تبدأ من
 *   الصفر — والاختبار ده بيشغّل سيرفر محلي بيقطع الاتصال فعلًا.
 *
 * Item 9: the fingerprint and resuming.
 *
 * - The fingerprint the release publishes is read, and a file that does not match comes back as a
 *   SHA256 failure and is never handed over.
 * - A dropped connection keeps the bytes received, and the next attempt asks for the rest with a
 *   Range request instead of starting over — this test runs a local server that really does cut the
 *   connection.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateIntegrityTest {

    private lateinit var dir: File
    private var server: HttpServer? = null

    @Before fun setUp() {
        dir = File(System.getProperty("java.io.tmpdir"), "maat-update-test-" + System.nanoTime())
        dir.mkdirs()
    }

    @After fun tearDown() {
        server?.stop(0)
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
        // ومفيش بصمة منشورة معناها مفيش حاجة نقارنها.
        // No published fingerprint means there is nothing to compare.
        assertTrue(UpdateDownloader.verify(f, "").isSuccess)
    }

    @Test fun aDroppedConnectionLeavesThePartAndTheNextAttemptResumesIt() {
        val payload = ByteArray(200_000) { (it % 251).toByte() }
        val full = File(dir, "full.bin").apply { writeBytes(payload) }
        val expected = UpdateDownloader.sha256Of(full)
        val ranges = ArrayList<String?>()
        val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        srv.createContext("/apk") { ex ->
            val range = ex.requestHeaders.getFirst("Range")
            synchronized(ranges) { ranges.add(range) }
            val first = synchronized(ranges) { ranges.size == 1 }
            try {
                if (first) {
                    // أول محاولة: بيعلن الطول الكامل وبيبعت جزء وبعدها يقفل الاتصال.
                    // First attempt: announces the full length, sends part of it, then closes.
                    ex.sendResponseHeaders(200, payload.size.toLong())
                    ex.responseBody.write(payload, 0, 80_000)
                    ex.responseBody.flush()
                } else {
                    val from = range?.removePrefix("bytes=")?.removeSuffix("-")?.toIntOrNull() ?: 0
                    ex.sendResponseHeaders(206, (payload.size - from).toLong())
                    ex.responseBody.write(payload, from, payload.size - from)
                    ex.responseBody.flush()
                }
            } catch (e: Throwable) {
                // قفل الاتصال في النص هو اللي الاختبار عايزه. / Cutting it short is the point.
            } finally {
                try { ex.close() } catch (e: Throwable) { }
            }
        }
        srv.start()
        server = srv
        val url = "http://127.0.0.1:" + srv.address.port + "/apk"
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

    /** بينادي التنزيل وبينتظر النتيجة. */
    /** Runs the download and waits for the result. */
    private fun download(url: String, dest: File, sha256: String): Result<File> {
        val latch = CountDownLatch(1)
        var answer: Result<File>? = null
        UpdateDownloader.download(url, dest, sha256, { }) { r -> answer = r; latch.countDown() }
        assertTrue("the download has to answer", latch.await(30, TimeUnit.SECONDS))
        return answer!!
    }
}
