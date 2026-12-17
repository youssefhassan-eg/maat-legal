package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.ForeignConstitutionIndex
import com.maat.legal.data.UsConstitutionStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * دساتير الولايات: الفيدرالي مضمّن وبيتقرا من غير نت، والولاية محتاجة تحميل أول مرة وبعد كده
 * بتشتغل من الجهاز، والفشل بيتقال.
 *
 * State constitutions: the federal text is bundled and reads with no network, a state needs a
 * download the first time and works from the device after that, and a failure is said out loud.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UsConstitutionStoreTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val index: ForeignConstitutionIndex get() = ForeignConstitutionIndex.load(ctx) ?: error("مفيش فهرس")

    @After fun clear() = UsConstitutionStore.resetForTest()

    @Test fun theFederalTextIsBundledAndReadsWithNoNetwork() {
        val doc = index.federal
        assertTrue(UsConstitutionStore.isReady(ctx, doc))
        val text = UsConstitutionStore.text(ctx, doc) ?: error("النص الفيدرالي ماتقراش")
        assertTrue(text.contains("We the People"))
        assertTrue(text.length > 40_000)
    }

    @Test fun aStateNeedsADownloadFirstAndWorksFromTheDeviceAfterIt() {
        val doc = index.states.first { it.code == "DE" }
        assertFalse("قبل التحميل مفيش نص", UsConstitutionStore.isReady(ctx, doc))
        assertNull(UsConstitutionStore.text(ctx, doc))
        var done: Boolean? = null
        // البديل بيكتب ملف بنفس الحجم اللي في الفهرس، فالشاشة بتلاقيه جاهز زي التنزيل الحقيقي.
        UsConstitutionStore.downloadOverride = { app, d, progress, finish ->
            progress(60)
            val bytes = ByteArray(d.bytes.toInt())
            java.util.Arrays.fill(bytes, 'x'.code.toByte())
            "Section 1. The Constitution of the State.".toByteArray().copyInto(bytes)
            UsConstitutionStore.file(app, d).parentFile?.mkdirs()
            UsConstitutionStore.file(app, d).writeBytes(bytes)
            finish(true)
        }
        UsConstitutionStore.ensure(ctx, index, doc) { done = it }
        assertEquals(true, done)
        assertTrue("بعد التحميل بيبقى جاهز", UsConstitutionStore.isReady(ctx, doc))
        // القراءة من الجهاز: مفيش نداء شبكة تاني في الطريق ده.
        assertTrue(UsConstitutionStore.text(ctx, doc)!!.startsWith("Section 1."))
    }

    @Test fun aFailedDownloadLeavesTheRowSayingItFailed() {
        val doc = index.states.first { it.code == "AK" }
        var done: Boolean? = null
        UsConstitutionStore.downloadOverride = { _, _, _, finish -> finish(false) }
        UsConstitutionStore.ensure(ctx, index, doc) { done = it }
        assertEquals(false, done)
        assertFalse(UsConstitutionStore.isReady(ctx, doc))
        assertTrue(UsConstitutionStore.stateOf(doc.code).failed)
    }

    @Test fun theDownloadAddressIsTheRepositorysOwnFixedAddress() {
        val doc = index.states.first { it.code == "AL" }
        assertEquals(index.base + doc.file, index.downloadUrl(doc))
        assertTrue(index.downloadUrl(doc).startsWith("https://raw.githubusercontent.com/youssefhassan-eg/maat-legal/"))
    }
}
