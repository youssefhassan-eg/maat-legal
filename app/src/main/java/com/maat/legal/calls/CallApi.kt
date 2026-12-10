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
 * رد الإضافة: معرّف المكالمة، واسم اللي اتضاف، وعدد الناس بعد الإضافة.
 * The add reply: the call id, the name of the person added, and how many are in the call after it.
 */
data class CallAdded(val callId: String, val calleeName: String, val participants: Int)

/**
 * نداءات المكالمات (`/call/start`، `/call/answer`، `/call/join`، `/call/add`، `/turn`) على نفس الـWorker
 * بتاع المساعد، بنفس أسلوب `AssistantClient`: HttpURLConnection، مفيش مكتبة شبكة جديدة، والتوكن في
 * `Authorization: Bearer`.
 *
 * The call routes (`/call/start`, `/call/answer`, `/call/join`, `/call/add`, `/turn`) on the same
 * Worker as the assistant, in the same style as `AssistantClient`: HttpURLConnection, no new network
 * library, and the token in the header.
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

    /** بديل الانضمام في الاختبار، بمعرّف المكالمة. / A join stand-in for tests, by call id. */
    @Volatile
    var joinOverride: ((String) -> Result<TurnConfig?>)? = null

    /** بديل الإضافة في الاختبار: معرّف المكالمة ومعرّف اللي بيتضاف. / An add stand-in for tests: the call id and the added id. */
    @Volatile
    var addOverride: ((String, String) -> Result<CallAdded>)? = null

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
            sendForTurn(AssistantClient.endpoint() + "/call/answer", token, callId, "answer")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * بينضم لمكالمة شغالة وبيرجع خادم الترحيل. ده اللي التالت بيستخدمه، واللي خرج وبيرجع كمان، لأن
     * المسار بيقبل أي عضو في `participants` مش المستقبل بس.
     *
     * Joins a live call and returns the relay server. This is what the third person uses, and what
     * somebody who left comes back through, because the route takes any member in `participants`, not
     * only the callee.
     */
    fun joinWithTurn(token: String, callId: String): Result<TurnConfig?> {
        joinOverride?.let { stand -> return stand(callId) }
        guard(token, callId, isConfigured())?.let { return Result.failure(it) }
        return try {
            sendForTurn(AssistantClient.endpoint() + "/call/join", token, callId, "join")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** نفس [joinWithTurn] بالحساب الحالي. / The same as [joinWithTurn] with the current account. */
    fun joinWithAccount(callId: String, done: (Result<TurnConfig?>) -> Unit) {
        joinOverride?.let { done(it(callId)); return }
        withAccount(done) { token -> joinWithTurn(token, callId) }
    }

    /** جسم طلب الإضافة: المكالمة واللي بيتضاف، وبس. / The add body: the call and the person added, nothing else. */
    internal fun addBody(callId: String, uid: String): String =
        JSONObject().put("callId", callId).put("uid", uid).toString()

    /**
     * بيضيف واحد للمكالمة. الأخطاء زي ما الـWorker بيبعتها: `full` لو السقف، و`conflict` لو مشغول،
     * و`already_in` لو هو جوه أصلًا، و`callee_unreachable` لو جهازه مش مسجل.
     *
     * Adds somebody to the call. Errors come back as the Worker sends them: `full` at the cap,
     * `conflict` when they are busy, `already_in` when they are already inside, and
     * `callee_unreachable` when their phone is not registered.
     */
    fun addPerson(token: String, callId: String, uid: String): Result<CallAdded> {
        addOverride?.let { stand -> return stand(callId, uid) }
        // الطلب الناقص بيتقال قبل أي حاجة تانية: مش محتاج شبكة عشان تعرف إن مفيش حد يتضاف.
        // A malformed request is answered first: it takes no network to know there is nobody to add.
        if (uid.isBlank()) return Result.failure(CallFailure("bad_request", ""))
        guard(token, callId, isConfigured())?.let { return Result.failure(it) }
        return try {
            sendAdd(AssistantClient.endpoint() + "/call/add", token, callId, uid)
        } catch (e: Exception) {
            Result.failure(classify(e))
        }
    }

    /** نفس [addPerson] بالحساب الحالي. / The same as [addPerson] with the current account. */
    fun addWithAccount(callId: String, uid: String, done: (Result<CallAdded>) -> Unit) {
        addOverride?.let { done(it(callId, uid)); return }
        withAccount(done) { token -> addPerson(token, callId, uid) }
    }

    /** رد الإضافة، أو null لو الرد مش فيه معرّف مكالمة. / The add reply, or null without a call id. */
    internal fun parseAdd(text: String): CallAdded? = try {
        val json = JSONObject(text)
        val id = json.optString("callId").trim()
        if (id.isEmpty()) {
            null
        } else {
            CallAdded(
                callId = id,
                calleeName = json.optString("calleeName").trim(),
                participants = json.optInt("participants", 0)
            )
        }
    } catch (e: Exception) {
        null
    }

    /**
     * توكن الحساب الحالي وبعده النداء، على خيط الشبكة: كل مسارات المكالمات بتحتاجه، ومكتوب مرة
     * واحدة بدل ما يتكرر في كل واحدة.
     *
     * The current account's token and then the call, on the network thread: every call route needs it,
     * written once instead of once per route.
     */
    private fun <T> withAccount(done: (Result<T>) -> Unit, call: (String) -> Result<T>) {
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
                    com.maat.legal.util.AppExecutors.networkIO.execute { done(call(token)) }
                }
            }
        } catch (e: Throwable) {
            done(Result.failure(CallFailure("no_token", "")))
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
    internal fun sendForTurn(url: String, token: String, callId: String, route: String): Result<TurnConfig?> {
        val conn = open(url, token)
        try {
            conn.outputStream.use { it.write(body(callId).toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val failure = parseError(code, text)
                // رد فشل: الحالة والكود بيتسجلوا، فالعطل يبان من السجل بدل ما يفضل تخمين.
                // A failed reply: the status and the code are recorded, so the fault shows in the log
                // instead of staying a guess.
                CallDiagnostics.relayFailed(route, failure.code)
                return Result.failure(failure)
            }
            val turn = parseTurn(text)
            // رد ناجح من غير `turn`: ده اللي بيوصل للشاشة كـ«no_relay»، والسبب بيتسجل هنا.
            // A successful reply with no `turn`: this is what reaches the screen as "no_relay", and
            // the reason is recorded here.
            if (turn == null) CallDiagnostics.relayMissing(route, code, "", turnShape(text))
            return Result.success(turn)
        } finally {
            conn.disconnect()
        }
    }

    /** نفس [send] لكن الرد بيتقرا لمعرّف مكالمة وعدد الناس. / The same as [send], read for a call id and a head count. */
    internal fun sendAdd(url: String, token: String, callId: String, uid: String): Result<CallAdded> {
        val conn = open(url, token)
        try {
            conn.outputStream.use { it.write(addBody(callId, uid).toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) return Result.failure(parseError(code, text))
            val added = parseAdd(text)
            return if (added == null) {
                Result.failure(CallFailure("bad_reply", ""))
            } else {
                Result.success(added)
            }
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

    /**
     * شكل الرد لما `turn` مايتقريش: هل الجسم فاضي، ولا مفيهوش `turn`، ولا فيه `turn` وعناوينه مرفوضة.
     * وعدد العناوين **بعد الفلترة** (اللي التطبيق شافها صالحة)، وبريفيكس العناوين اللي جوه الرد بس —
     * من غير hostname ولا اسم مستخدم ولا كلمة سر، عشان السطر مايبقاش فيه أي جزء من الاعتماد.
     *
     * The shape of the reply when `turn` cannot be read: whether the body is empty, has no `turn`, or
     * has a `turn` whose addresses were rejected. The address count is **after filtering** (the ones the
     * app saw as usable), with the prefixes of the addresses in the reply only — no hostname, no user
     * name and no secret, so no part of the credential ever reaches the line.
     */
    internal fun turnShape(text: String): String {
        if (text.isBlank()) return "body=empty urls=0 prefixes=none"
        val json = try {
            JSONObject(text)
        } catch (e: Exception) {
            return "body=empty urls=0 prefixes=none"
        }
        val raw = json.opt("turn")
        if (raw !is JSONObject) return "body=no_turn urls=0 prefixes=none"
        val all = ArrayList<String>()
        when (val urls = raw.opt("urls")) {
            is String -> all.add(urls)
            is org.json.JSONArray -> for (i in 0 until urls.length()) all.add(urls.optString(i, ""))
        }
        val prefixes = all.map { schemeOf(it) }.distinct().joinToString(",").ifBlank { "none" }
        val kept = TurnConfig.from(raw)
        val shape = if (kept == null) "turn_unusable" else "turn_ok"
        return "body=" + shape + " urls=" + (kept?.urls?.size ?: 0) + " prefixes=" + prefixes
    }

    /** الأنواع المسموحة في عنوان TURN، وأي حاجة تانية بتتقري none. / The schemes a TURN address may carry; anything else reads none. */
    private val TURN_SCHEMES = setOf("turn", "stun", "turns", "stuns")

    /** البريفيكس بتاع العنوان وحده (قبل النقطتين)، ومفيش أي جزء من الـhost. / The address prefix alone, with nothing of the host. */
    private fun schemeOf(url: String): String {
        val cut = url.indexOf(':')
        if (cut <= 0) return "none"
        // اللي قبل النقطتين بيتقري نوع بس لو كان واحد من أنواع TURN، وإلا يبقى none: عنوان من غير
        // نوع زي relay.example.com:3478 النقطتين اللي فيه بتوع البورت، مش نوع، وممنوع يطلع منه أي
        // حرف من العنوان نفسه.
        // What comes before the colon counts as a scheme only when it is one of the TURN schemes,
        // otherwise none: a scheme-less address like relay.example.com:3478 has a port colon, not a
        // scheme, and no character of the address itself may leave the line.
        val head = url.substring(0, cut)
        return if (head.lowercase() in TURN_SCHEMES) head else "none"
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
            if (started == null) return Result.failure(CallFailure("bad_reply", ""))
            // بدء المكالمة بيرجع الترحيل معاه: لو جه من غيره، المتصل بيفشل بعد كده بـ«no_relay»،
            // فالسطر هنا بيقول إن السبب في رد `/call/start` نفسه.
            // A call start carries the relay with it: without one the caller fails later with
            // "no_relay", so the line here says the cause is the `/call/start` reply itself.
            if (started.turn == null) CallDiagnostics.relayMissing("start", code, "", turnShape(text))
            return Result.success(started)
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
