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
 * مكالمة اتبدأت على السيرفر: معرّفها، واسم اللي بيرن عليه زي ما السيرفر رجّعه.
 * A call the server started: its id, and the name of the person being rung as the server returned it.
 */
data class CallStart(val callId: String, val calleeName: String, val turn: TurnConfig? = null)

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

    /** بديل بدء المكالمة في الاختبار، بالمعرّف اللي بيرن عليه. / A start stand-in for tests, by callee id. */
    @Volatile
    var startOverride: ((String) -> Result<CallStart>)? = null

    /** هل البناء ده عنده عنوان؟ / Does this build carry an endpoint? */
    fun isConfigured(): Boolean = AssistantClient.isConfigured()

    /**
     * الفحوصات اللي قبل أي إرسال: عنوان، وتوكن، ورقم مكالمة. بترجع الفشل، أو null لو كله تمام.
     * The checks before anything is sent: an address, a token, a call id. Returns the failure, or null.
     */
    internal fun guard(token: String, id: String, configured: Boolean): CallFailure? = when {
        !configured -> CallFailure("no_endpoint", "")
        token.isBlank() -> CallFailure("no_token", "")
        id.isBlank() -> CallFailure("bad_request", "")
        else -> null
    }

    /**
     * بيبدأ مكالمة: بينادي `/call/start` بالمعرّف اللي بيرن عليه، وبيرجع معرّف المكالمة واسم اللي
     * بيرن عليه. الأخطاء بترجع بكودها ورسالتها العربية زي ما الـWorker بيبعتها.
     *
     * Starts a call: calls `/call/start` with the callee's id, and returns the call id and the
     * callee's name. Errors come back with their code and Arabic line as the Worker sends them.
     */
    fun start(token: String, calleeUid: String): Result<CallStart> {
        startOverride?.let { return it(calleeUid) }
        guard(token, calleeUid, isConfigured())?.let { return Result.failure(it) }
        return try {
            sendStart(AssistantClient.endpoint() + "/call/start", token, calleeUid)
        } catch (e: Exception) {
            Result.failure(classify(e))
        }
    }

    /**
     * أي استثناء من الشبكة بيتحوّل لكود قصير مميّز، فالمستخدم مايسمعش «مفيش إنترنت» على عطل مش
     * إنترنت. الـCallFailure بيعدّي زي ما هو.
     *
     * Any network exception becomes a short distinct code, so the user never hears "no internet"
     * for a fault that is not the internet. A CallFailure passes through as it is.
     */
    fun classify(error: Throwable): CallFailure = when (error) {
        is CallFailure -> error
        is android.os.NetworkOnMainThreadException -> CallFailure("net_main", "")
        is java.net.UnknownHostException -> CallFailure("net_dns", "")
        is java.net.SocketTimeoutException -> CallFailure("net_timeout", "")
        is java.net.ConnectException -> CallFailure("net_connect", "")
        is javax.net.ssl.SSLException -> CallFailure("net_ssl", "")
        is java.io.IOException -> CallFailure("net_io", "")
        else -> CallFailure("err_" + (error.javaClass.simpleName.ifBlank { "unknown" }).take(24), "")
    }

    /**
     * بيبدأ مكالمة بالحساب الحالي: بيجيب توكن الحساب وبعدين بينادي [start] على خيط الشبكة. النتيجة
     * بترجع على خيط الشبكة، فاللي بيستلمها يرجّعها للخيط الرئيسي لو هيلمس الشاشة.
     *
     * Starts a call with the current account: takes the account's token and then calls [start] on
     * the network thread. The result comes back on that thread, so a receiver that touches the
     * screen moves it to the main thread.
     */
    fun startWithAccount(calleeUid: String, done: (Result<CallStart>) -> Unit) {
        startOverride?.let { done(it(calleeUid)); return }
        try {
            val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            if (user == null) {
                done(Result.failure(CallFailure("no_token", "")))
                return
            }
            user.getIdToken(false).addOnCompleteListener { task ->
                val token = try {
                    task.result?.token
                } catch (e: Throwable) {
                    null
                }
                if (token.isNullOrBlank()) {
                    done(Result.failure(CallFailure("no_token", "")))
                } else {
                    // الشبكة مابتتعملش على الخيط الرئيسي: الـlistener ده بيتنده عليه.
                    // The network is never touched on the main thread, which is where this listener runs.
                    com.maat.legal.util.AppExecutors.networkIO.execute { done(start(token, calleeUid)) }
                }
            }
        } catch (e: Throwable) {
            done(Result.failure(CallFailure("no_token", "")))
        }
    }

    /** جسم طلب بدء المكالمة. / The body of a call-start request. */
    internal fun startBody(calleeUid: String): String = JSONObject().put("calleeUid", calleeUid).toString()

    /** رد بدء المكالمة، أو null لو الرد مش فيه معرّف مكالمة. / The start reply, or null without a call id. */
    internal fun parseStart(text: String): CallStart? = try {
        val json = JSONObject(text)
        val id = json.optString("callId").trim()
        if (id.isEmpty()) {
            null
        } else {
            CallStart(
                callId = id,
                calleeName = json.optString("calleeName").trim(),
                turn = TurnConfig.from(json.optJSONObject("turn"))
            )
        }
    } catch (e: Exception) {
        null
    }

    /** رد على مكالمة: بينادي الشبكة، فبيتنده من خيط الشغل. / Answer a call; it touches the network, so call it off the main thread. */
    fun answer(token: String, callId: String): Result<Unit> =
        answerWithTurn(token, callId).map { }

    /**
     * رد على مكالمة وبيرجع معاه خادم الترحيل اللي الـWorker بعته (أو null لو الرد مفيهوش)، لأن
     * المستقبل محتاجه عشان يبني الاتصال الصوتي.
     *
     * Answers a call and returns the relay server the Worker sent with it (null when the reply has
     * none), because the callee needs it to build the audio connection.
     */
    fun answerWithTurn(token: String, callId: String): Result<TurnConfig?> {
        senderOverride?.let { stand -> return stand(callId).map { null } }
        guard(token, callId, isConfigured())?.let { return Result.failure(it) }
        return try {
            sendForTurn(AssistantClient.endpoint() + "/call/answer", token, callId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** جسم الطلب زي ما المسار بيستناه. / The body the route expects. */
    internal fun body(callId: String): String = JSONObject().put("callId", callId).toString()

    /** الاتصال الجاهز: نفس الرؤوس ونفس المهل لكل مسار. / The prepared connection: same headers, same timeouts. */
    internal fun open(url: String, token: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            useCaches = false
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer " + token)
        }

    /** الطلب نفسه: كتابة الجسم، وقراءة الرد أو الخطأ. / The request itself. */
    internal fun send(url: String, token: String, callId: String): Result<Unit> {
        val conn = open(url, token)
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

    /** نفس [send] لكن الرد بيتقرا لخادم الترحيل. / The same as [send], with the reply read for the relay server. */
    internal fun sendForTurn(url: String, token: String, callId: String): Result<TurnConfig?> {
        val conn = open(url, token)
        try {
            conn.outputStream.use { it.write(body(callId).toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) return Result.failure(parseError(code, text))
            return Result.success(parseTurn(text))
        } finally {
            conn.disconnect()
        }
    }

    /** `turn` من رد فيه `{turn: {...}}`، أو null. / The `turn` of a `{turn: {...}}` reply, or null. */
    internal fun parseTurn(text: String): TurnConfig? = try {
        TurnConfig.from(JSONObject(text).optJSONObject("turn"))
    } catch (e: Exception) {
        null
    }

    /** بدء المكالمة نفسه: نفس الاتصال، والرد بيتقرا لمعرّف مكالمة. / The start request, read for a call id. */
    internal fun sendStart(url: String, token: String, calleeUid: String): Result<CallStart> {
        val conn = open(url, token)
        try {
            conn.outputStream.use { it.write(startBody(calleeUid).toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) return Result.failure(parseError(code, text))
            val started = parseStart(text)
            return if (started == null) {
                Result.failure(CallFailure("bad_reply", ""))
            } else {
                Result.success(started)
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
