package com.maat.legal.calls

import com.maat.legal.ai.AssistantClient
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * فشل من مسار المكالمات: الكود اللي رجّعته الخدمة، والرسالة العربية اللي بتتعرض زي ما هي.
 * A failure from a call route: the code the service returned and the Arabic line shown as it is.
 */
class CallFailure(val code: String, val messageAr: String) : Exception(messageAr.ifBlank { code })

/**
 * نداء `/call/answer` على نفس الـWorker بتاع المساعد، بنفس أسلوب `AssistantClient`:
 * HttpURLConnection، مفيش مكتبة شبكة جديدة، والتوكن في `Authorization: Bearer`.
 *
 * The `/call/answer` call on the same Worker as the assistant, in the same style as
 * `AssistantClient`: HttpURLConnection, no new network library, and the token in the header.
 */
object CallApi {

    /** مهلة الاتصال. / The connect timeout. */
    internal const val CONNECT_TIMEOUT_MS = 10_000

    /** مهلة القراءة: الرد بيجيب توكن TURN، فمش محتاج أكتر من كده. / The read timeout. */
    internal const val READ_TIMEOUT_MS = 20_000

    /** الاختبار بيحط بديل هنا بدل الشبكة. / Tests put a stand-in here instead of the network. */
    @Volatile
    var senderOverride: ((String) -> Result<Unit>)? = null

    /** هل البناء ده عنده عنوان؟ / Does this build carry an endpoint? */
    fun isConfigured(): Boolean = AssistantClient.isConfigured()

    /**
     * الفحوصات اللي قبل أي إرسال: عنوان، وتوكن، ورقم مكالمة. بترجع الفشل، أو null لو كله تمام.
     * The checks before anything is sent: an address, a token, a call id. Returns the failure, or null.
     */
    internal fun guard(token: String, callId: String, configured: Boolean): CallFailure? = when {
        !configured -> CallFailure("no_endpoint", "")
        token.isBlank() -> CallFailure("no_token", "")
        callId.isBlank() -> CallFailure("bad_request", "")
        else -> null
    }

    /** رد على مكالمة: بينادي الشبكة، فبيتنده من خيط الشغل. / Answer a call; it touches the network, so call it off the main thread. */
    fun answer(token: String, callId: String): Result<Unit> {
        senderOverride?.let { return it(callId) }
        guard(token, callId, isConfigured())?.let { return Result.failure(it) }
        return try {
            send(AssistantClient.endpoint() + "/call/answer", token, callId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** جسم الطلب زي ما المسار بيستناه. / The body the route expects. */
    internal fun body(callId: String): String = JSONObject().put("callId", callId).toString()

    /** الطلب نفسه: كتابة الجسم، وقراءة الرد أو الخطأ. / The request itself. */
    internal fun send(url: String, token: String, callId: String): Result<Unit> {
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
            conn.outputStream.use { it.write(body(callId).toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return if (code in 200..299) {
                Result.success(Unit)
            } else {
                Result.failure(parseError(code, text))
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * فشل: الكود والرسالة العربية زي ما الخدمة بعتتهم، ومن غير رسالة بيرجع كود `http_<الرقم>`.
     * A failure: the code and the Arabic line exactly as sent; with no line the code is `http_<status>`.
     */
    internal fun parseError(code: Int, text: String): CallFailure {
        val error = try {
            JSONObject(text).optJSONObject("error")
        } catch (e: Exception) {
            null
        }
        val failureCode = error?.optString("code").orEmpty().trim().ifBlank { "http_" + code }
        return CallFailure(failureCode, error?.optString("message_ar").orEmpty().trim())
    }
}
