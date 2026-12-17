package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.ForeignConstitutionIndex
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * فهرس القانون الأجنبي: الدستور الفيدرالي ودساتير الخمسين ولاية، وتاريخ آخر تعديل كل ولاية كما
 * كتبه المصدر الرسمي، والنصوص اللي بتتنزّل مطابقة للفهرس بالحجم والبصمة.
 *
 * The foreign-law index: the federal Constitution and the fifty state constitutions, each state's
 * last-amendment date as the official source writes it, and the texts that get downloaded matching
 * the index by size and checksum.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ForeignConstitutionIndexTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val index: ForeignConstitutionIndex get() = ForeignConstitutionIndex.load(ctx) ?: error("مفيش فهرس في الأصول")

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Test fun theIndexCarriesTheFederalTextAndFiftyStates() {
        val i = index
        assertEquals("الولايات المتحدة", i.states.size, 50)
        assertEquals("US", i.federal.code)
        assertEquals(51, i.all.size)
        assertTrue(i.base.startsWith("https://"))
        i.states.forEach { doc ->
            assertTrue("رابط المصدر لازم https: " + doc.code, doc.source.startsWith("https://"))
            assertTrue("اسم الملف: " + doc.code, doc.file.endsWith(".txt"))
            assertTrue("بصمة: " + doc.code, doc.sha256.length == 64)
            assertTrue("حجم: " + doc.code, doc.bytes > 1000)
        }
    }

    @Test fun theAmendmentDateIsCarriedAsTheSourceWritesItAndNeverInvented() {
        val alabama = index.states.first { it.code == "AL" }
        // المصدر الرسمي لولاية ألاباما مايذكرش تاريخ تعديل، فالحقل فاضي ومفيش تاريخ بيتخمّن.
        assertEquals("", alabama.amended)
        val california = index.states.first { it.code == "CA" }
        assertTrue(california.amended.startsWith("2022-11-08"))
        assertEquals(20, index.states.count { it.amended.isBlank() })
        assertEquals(30, index.states.count { it.amended.isNotBlank() })
    }

    @Test fun everyDownloadedTextMatchesItsRecordInTheIndex() {
        val dir = listOf(File("constitutions/us"), File("../constitutions/us")).firstOrNull { it.isDirectory }
            ?: error("مجلد النصوص مش موجود")
        index.states.forEach { doc ->
            val file = File(dir, doc.file)
            assertTrue("الملف مش موجود: " + doc.file, file.isFile)
            assertEquals("حجم " + doc.code, doc.bytes, file.length())
            assertEquals("بصمة " + doc.code, doc.sha256, sha256(file))
        }
    }

    @Test fun theFederalTextIsInTheAppWithTheRecordedSize() {
        val text = ctx.assets.open(ForeignConstitutionIndex.FEDERAL_ASSET).bufferedReader().use { it.readText() }
        assertEquals(index.federal.bytes, text.toByteArray().size.toLong())
        assertTrue(text.contains("We the People"))
    }

    @Test fun aBrokenIndexParsesToNothing() {
        assertEquals(null, ForeignConstitutionIndex.parse("{}"))
        assertEquals(null, ForeignConstitutionIndex.parse("not json"))
    }
}
