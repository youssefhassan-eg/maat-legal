package com.maat.legal.ai

import com.maat.legal.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** رد المساعد: النص زي ما رجع، والموديل اللي رد. / The assistant's reply: the text as it came, and the model. */
data class AssistantReply(val text: String, val model: String)

/**
 * نص مادة من التطبيق بيروح مع السؤال، عشان المساعد يجاوب من نصوص المواد اللي في التطبيق مش من
 * معرفته العامة. [law] اسم القانون زي ما التطبيق بيعرضه، و[article] رقم المادة، و[text] نصها.
 *
 * One app article that rides with the question, so the assistant answers from the app's own texts
 * instead of its general knowledge. [law] is the law name as the app shows it, [article] its
 * number, and [text] the article's text.
 */
data class AssistantSource(val law: String, val article: String, val text: String)

/**
 * فشل من المساعد: الكود اللي رجّعته الخدمة، والرسالة العربية اللي بتتعرض زي ما هي.
 * A failure from the assistant: the code the service returned, and the Arabic message shown as it is.
 */
class AssistantFailure(val code: String, val messageAr: String) : Exception(messageAr.ifBlank { code })

/**
 * عميل المساعد: POST على `/v1/answer` بتوكن Firebase، بـ[HttpURLConnection] زي فحص التحديثات — مفيش
 * مكتبة شبكة جديدة، فمفيش حجم زيادة في الـAPK ولا دعم لـ٣٢ بت بيتأثر.
 *
 * العقد: الجسم `{"user": السؤال, "system": التعليمة}`، والتوكن في `Authorization: Bearer`، والنجاح
 * `{"text", "model"}`، والفشل `{"error": {"code", "message_ar"}}`.
 *
 * The assistant client: a POST to `/v1/answer` with a Firebase token, over [HttpURLConnection] like
 * the update check — no new network library, so nothing is added to the APK and 32-bit is unaffected.
 *
 * The contract: the body is `{"user": question, "system": instruction}`, the token rides in
 * `Authorization: Bearer`, success is `{"text", "model"}`, failure is `{"error": {"code", "message_ar"}}`.
 */
object AssistantClient {

    /** سقف طول السؤال اللي الخدمة بتقبله. / The question ceiling the service accepts. */
    const val MAX_QUESTION = 8000

    /** أقصى عدد نصوص مواد بيتبعت، زي سقف الخدمة. / The most article texts sent, the service's own cap. */
    const val MAX_SOURCES = 6

    /** أقصى مجموع أحرف للنصوص، زي سقف الخدمة. / The most characters across the texts, the service's cap. */
    const val MAX_SOURCE_CHARS = 10_000

    /**
     * تعليمة النظام: مساعد دراسي قانوني بالعربي، وبلا ماركداون من الأصل — والتنضيف بيفضل يعمل شغله
     * لو الموديل كتب رموز برضه.
     *
     * تلات حاجات من الجولة التالتة لسميرة (١٣ ديسمبر):
     * ٥) يجاوب مباشرة، من غير تعريف بنفسه ومن غير طلب توضيح على سؤال مفهوم.
     * ٩) الرد متوسط الطول: مش سطر واحد ومش إجابة مطولة.
     *
     * The system instruction: a legal study assistant in Arabic, and no markdown to begin with — the
     * cleaner still runs when the model writes symbols anyway.
     *
     * Three things from Samira's third round (13 December):
     * 5) It answers directly, without introducing itself and without asking for a clarification on a
     *    question that is already clear.
     * 9) A medium-length reply: neither one line nor a long answer.
     */
    const val SYSTEM = "أنت مساعد دراسي في تطبيق ماعت لكلية الحقوق. جاوب على السؤال نفسه على طول: " +
        "متبدأش بتعريف نفسك ومتقولش إنك مساعد قانوني، ومتطلبش من المستخدم يوضح سؤاله أو يعيد صياغته " +
        "طول ما السؤال مفهوم. الإجابة تكون متوسطة الطول: فقرة قصيرة أو فقرتين، من تلات لست جمل، " +
        "مش سطر واحد ومش إجابة مطولة، بالعربي المصري المبسط، " +
        "ومن غير أي رموز ماركداون (مفيش ### ولا ** ولا شرط ---)، ونقطة في سطر لوحدها. " +
        "لو السؤال مش في القانون، قول في سطر واحد إن ده خارج تخصص التطبيق."
    // جملة «الإجابة للاسترشاد الدراسي ومش بديل عن النص الرسمي» اتشالت من التعليمة (سميرة، ١١ ديسمبر):
    // شاشة المساعد بتقول فوق «ممكن يغلط — راجعه في الكتاب»، فالجملة كانت بتتكرر في آخر كل رد.
    // The "for study guidance, not a substitute for the official text" sentence left the instruction
    // (Samira, 11 December): the screen already says "it can be wrong, check it in the book", so the
    // sentence repeated itself at the end of every reply.

    /** مهلة الاتصال. / The connect timeout. */
    internal const val CONNECT_TIMEOUT_MS = 10_000

    /** مهلة القراءة: الرد بياخد ثواني، والسقف ده بيسيب مساحة كفاية. / The read timeout. */
    internal const val READ_TIMEOUT_MS = 45_000

    /** الاختبار بيحط بديل هنا بدل الشبكة. / Tests put a stand-in here instead of the network. */
    @Volatile var senderOverride: ((String) -> Result<AssistantReply>)? = null

    /**
     * العنوان من البناء (`MAAT_ASSISTANT_ENDPOINT`)، مش من الكود: مفيش عنوان ثابت في أي ملف مصدري.
     * The endpoint from the build (`MAAT_ASSISTANT_ENDPOINT`), never from the code: no address is
     * written in any source file.
     */
    fun endpoint(): String = (endpointOverride ?: BuildConfig.MAAT_ASSISTANT_ENDPOINT).trim().trimEnd('/')

    /**
     * عنوان بديل للاختبار، عشان البناء اللي ملوش عنوان يتجرّب على أي بناء.
     * A stand-in address for tests, so a build with no address can be tried on any build.
     */
    @Volatile var endpointOverride: String? = null

    /** هل البناء ده عنده عنوان صالح؟ / Does this build carry a usable endpoint? */
    fun isConfigured(): Boolean = isConfiguredFor(endpoint())

    /** العنوان لازم يبقى https، وإلا الطلب مشفّرش ومعاه توكن. / The address must be https, or the token travels in the clear. */
    internal fun isConfiguredFor(url: String): Boolean =
        url.startsWith("https://") && url.length > "https://".length

    /**
     * جسم الطلب زي ما الخدمة بتستناه. من غير نصوص مواد الحقل `sources` مش موجود خالص، فالطلب بيفضل
     * زي ما كان بالحرف.
     *
     * The request body the service expects. With no article texts the `sources` field is not there
     * at all, so the request stays exactly what it was.
     */
    internal fun body(
        question: String,
        system: String = SYSTEM,
        sources: List<AssistantSource> = emptyList()
    ): String {
        val body = JSONObject().put("user", question).put("system", system)
        val kept = cappedSources(sources)
        if (kept.isNotEmpty()) {
            val array = JSONArray()
            for (source in kept) {
                array.put(
                    JSONObject()
                        .put("law", source.law)
                        .put("article", source.article)
                        .put("text", source.text)
                )
            }
            body.put("sources", array)
        }
        return body.toString()
    }

    /**
     * النصوص بعد ما تتظبط على سقوف الخدمة: العدد، ومجموع الأحرف، والفاضي بيتشال، والطويل بيتقصّ —
     * عشان الطلب مايرجعش 413 من غير داعي.
     *
     * The texts trimmed to the service's caps: the count, the total characters, empties dropped and
     * the long one clipped, so a request never earns a 413 for nothing.
     */
    internal fun cappedSources(sources: List<AssistantSource>): List<AssistantSource> {
        val kept = ArrayList<AssistantSource>()
        var total = 0
        for (source in sources) {
            if (kept.size >= MAX_SOURCES || total >= MAX_SOURCE_CHARS) break
            val text = source.text.trim()
            if (text.isNotEmpty()) {
                val clipped = text.take(MAX_SOURCE_CHARS - total)
                total += clipped.length
                kept.add(AssistantSource(source.law.trim(), source.article.trim(), clipped))
            }
        }
        return kept
    }

    /**
     * سؤال واحد للمساعد. بينادي الشبكة، فبيتنده من خيط الشغل مش من الخيط الرئيسي.
     * One question to the assistant. It touches the network, so it is called from a worker thread.
     */
    fun ask(
        token: String,
        question: String,
        sources: List<AssistantSource> = emptyList()
    ): Result<AssistantReply> {
        senderOverride?.let { return it(question) }
        if (!isConfigured()) return Result.failure(AssistantFailure("no_endpoint", ""))
        if (token.isBlank()) return Result.failure(AssistantFailure("no_token", ""))
        return try {
            send(endpoint() + "/v1/answer", token, body(question, sources = sources))
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** الطلب نفسه: كتابة الجسم، وقراءة الرد أو الخطأ. / The request itself: write the body, read the reply or the error. */
    internal fun send(url: String, token: String, body: String): Result<AssistantReply> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            useCaches = false
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer " + token)
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return if (code in 200..299) parseSuccess(text) else Result.failure(parseError(code, text))
        } finally {
            conn.disconnect()
        }
    }

    /** رد ناجح: `text` هو اللي بيتعرض، و`model` للعِلم بس. / A successful reply: `text` is shown, `model` is only for the record. */
    internal fun parseSuccess(body: String): Result<AssistantReply> {
        val o = try {
            JSONObject(body)
        } catch (e: Exception) {
            return Result.failure(AssistantFailure("bad_reply", ""))
        }
        val text = o.optString("text").trim()
        if (text.isEmpty()) return Result.failure(AssistantFailure("bad_reply", ""))
        return Result.success(AssistantReply(text, o.optString("model").trim()))
    }

    /**
     * فشل: الكود والرسالة العربية زي ما الخدمة بعتتهم، ومن غير رسالة بيرجع كود `http_<الرقم>` عشان
     * الشاشة تقول حاجة مفهومة بدل ما تسكت.
     *
     * A failure: the code and the Arabic message exactly as the service sent them; with no message the
     * code becomes `http_<status>`, so the screen says something understandable instead of nothing.
     */
    internal fun parseError(code: Int, body: String): AssistantFailure {
        val error = try {
            JSONObject(body).optJSONObject("error")
        } catch (e: Exception) {
            null
        }
        val c = error?.optString("code").orEmpty().trim().ifBlank { "http_" + code }
        return AssistantFailure(c, error?.optString("message_ar").orEmpty().trim())
    }
}
