package com.maat.legal

import com.maat.legal.ai.AssistantClient
import com.maat.legal.ai.AssistantSource
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * عميل المساعد: العنوان بييجي من البناء (`BuildConfig.MAAT_ASSISTANT_ENDPOINT`) ومش مكتوب في أي ملف
 * مصدري، والطلب والرد على العقد اللي الخدمة بتقوله — `{"user","system"}` رايح، و`{"text","model"}`
 * راجع، والفشل `{"error":{"code","message_ar"}}` بيتعرض زي ما هو.
 *
 * The assistant client: the address comes from the build (`BuildConfig.MAAT_ASSISTANT_ENDPOINT`) and
 * is written in no source file, and the request and reply follow the contract the service states —
 * `{"user","system"}` out, `{"text","model"}` back, and a failure `{"error":{"code","message_ar"}}`
 * shown exactly as it came.
 *
 * الاختبار بيشتغل على Robolectric لأن `org.json` في جرة الاختبارات العادية مجرد هيكل بيرمي
 * `RuntimeException: not mocked`، وأي نتيجة منه هناك مالهاش معنى — فالتست كان بيقيس الهيكل مش الكود.
 * Robolectric بيجيب `org.json` الحقيقي بتاع أندرويد، ودي مكتبة اختبار موجودة أصلًا: مفيش أي حاجة
 * جديدة على التطبيق نفسه.
 *
 * This runs on Robolectric because `org.json` on the plain test classpath is a stub that throws
 * `RuntimeException: not mocked`, so any result from it means nothing — the test was measuring the
 * stub, not the code. Robolectric brings Android's real `org.json`, and it is a test dependency the
 * project already has: nothing new is added to the app itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AssistantClientTest {

    @Test fun theAddressComesFromTheBuild() {
        // العنوان اللي الكود بيستخدمه هو نفسه اللي في BuildConfig، من غير أي زيادة.
        // The address the code uses is the one in BuildConfig, with nothing added.
        assertEquals(
            BuildConfig.MAAT_ASSISTANT_ENDPOINT.trim().trimEnd('/'),
            AssistantClient.endpoint()
        )
    }

    @Test fun noAddressIsWrittenInTheCode() {
        // مفيش عنوان خدمة في أي ملف مصدري: لا اسم الدومين ولا أي https://maat- ثابت.
        // No service address in any source file: not the domain name, and no fixed https://maat-.
        val root = File("src/main/java/com/maat/legal")
        assertTrue("the source tree is where the test expects it", root.isDirectory)
        val offenders = ArrayList<String>()
        root.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.forEach { f ->
            val text = f.readText()
            if (text.contains("workers.dev") || text.contains("https://maat-")) offenders.add(f.name)
        }
        assertEquals("files that carry a fixed address", emptyList<String>(), offenders)
    }

    @Test fun onlyAnHttpsAddressCounts() {
        assertTrue(AssistantClient.isConfiguredFor("https://maat-assistant.example.workers.dev"))
        assertFalse(AssistantClient.isConfiguredFor(""))
        assertFalse(AssistantClient.isConfiguredFor("   "))
        assertFalse(AssistantClient.isConfiguredFor("https://"))
        // بلا تشفير مفيش إرسال: التوكن بيمشي في العنوان، والـhttp معناه إنه مكشوف.
        // Nothing is sent unencrypted: the token rides in the header, and http would expose it.
        assertFalse(AssistantClient.isConfiguredFor("http://maat-assistant.example.workers.dev"))
    }

    @Test fun theBodyCarriesTheQuestionAndTheInstruction() {
        val o = JSONObject(AssistantClient.body("إيه شروط عقد البيع؟"))
        assertEquals("إيه شروط عقد البيع؟", o.getString("user"))
        assertEquals(AssistantClient.SYSTEM, o.getString("system"))
        assertTrue("the instruction is short enough for the service", AssistantClient.SYSTEM.length <= 4000)
    }

    @Test fun noTextsMeansNoSourcesFieldAtAll() {
        // من غير نصوص، الطلب هو هو اللي كان: مفيش `sources` فاضي ولا أي حقل زيادة.
        // With no texts the request is the one it always was: no empty `sources`, no extra field.
        val o = JSONObject(AssistantClient.body("إيه شروط عقد البيع؟"))
        assertFalse("no sources field at all", o.has("sources"))
        assertEquals(setOf("user", "system"), o.keys().asSequence().toSet())
    }

    @Test fun theTextsRideWithTheQuestion() {
        val o = JSONObject(
            AssistantClient.body(
                "إيه الفرق بين القتل العمد والقتل الخطأ؟",
                sources = listOf(
                    AssistantSource("قانون العقوبات", "234", "من قتل نفسا عمدا…"),
                    AssistantSource("قانون العقوبات", "238", "من تسبب خطأ في موت شخص…")
                )
            )
        )
        val array = o.getJSONArray("sources")
        assertEquals(2, array.length())
        assertEquals("قانون العقوبات", array.getJSONObject(0).getString("law"))
        assertEquals("234", array.getJSONObject(0).getString("article"))
        assertEquals("من قتل نفسا عمدا…", array.getJSONObject(0).getString("text"))
        assertEquals("238", array.getJSONObject(1).getString("article"))
    }

    @Test fun theTextsAreCappedLikeTheService() {
        // نفس سقوف الخدمة، عشان ما ناخدش 413 على طلب كنا إحنا سبب فيه.
        // The service's own caps, so a request we caused never comes back 413.
        assertEquals("the count cap is the service's six", 6, AssistantClient.MAX_SOURCES)
        assertEquals("the char cap is the service's ten thousand", 10_000, AssistantClient.MAX_SOURCE_CHARS)
        val many = (1..10).map { AssistantSource("قانون", it.toString(), "ا".repeat(3000)) }
        val kept = AssistantClient.cappedSources(many)
        assertTrue("the count cap holds", kept.size <= AssistantClient.MAX_SOURCES)
        assertTrue("the char cap holds", kept.sumOf { it.text.length } <= AssistantClient.MAX_SOURCE_CHARS)
    }

    @Test fun anEmptyTextIsDropped() {
        val kept = AssistantClient.cappedSources(
            listOf(AssistantSource("قانون", "1", "   "), AssistantSource("قانون", "2", "نص المادة"))
        )
        assertEquals(1, kept.size)
        assertEquals("2", kept[0].article)
    }

    @Test fun aReplyIsItsText() {
        val r = AssistantClient.parseSuccess("""{"text":"الرضا والأهلية والمحل.","model":"gemini-3.5-flash-lite"}""")
        assertTrue("the reply parsed", r.isSuccess)
        assertEquals("الرضا والأهلية والمحل.", r.getOrNull()?.text)
        assertEquals("gemini-3.5-flash-lite", r.getOrNull()?.model)
    }

    @Test fun anEmptyReplyIsAFailureNotAnEmptyCard() {
        val r = AssistantClient.parseSuccess("""{"model":"gemini-3.5-flash-lite"}""")
        assertTrue("an empty reply fails", r.isFailure)
        assertEquals("bad_reply", (r.exceptionOrNull() as com.maat.legal.ai.AssistantFailure).code)
    }

    @Test fun aBodyThatIsNotJsonIsAFailure() {
        val r = AssistantClient.parseSuccess("<html>502</html>")
        assertTrue(r.isFailure)
        assertEquals("bad_reply", (r.exceptionOrNull() as com.maat.legal.ai.AssistantFailure).code)
    }

    @Test fun theRealRefusalIsShownAsItCame() {
        // الرد اللي الخدمة بترجعه فعلًا لما مفيش توكن سليم، بالحرف.
        // The answer the service really returns when there is no valid token, word for word.
        val body = """{"error":{"code":"unauthorized","message_ar":"لازم تسجّل دخول عشان تستخدم المساعد. سجّل دخول وجرّب تاني."}}"""
        val f = AssistantClient.parseError(401, body)
        assertEquals("unauthorized", f.code)
        assertEquals("لازم تسجّل دخول عشان تستخدم المساعد. سجّل دخول وجرّب تاني.", f.messageAr)
    }

    @Test fun aFailureWithNoBodyStillGetsACode() {
        val f = AssistantClient.parseError(502, "not json at all")
        assertEquals("http_502", f.code)
        assertEquals("", f.messageAr)
    }
}
