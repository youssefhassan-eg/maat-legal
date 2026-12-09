package com.maat.legal.calls

import org.json.JSONArray
import org.json.JSONObject

/**
 * خادم الترحيل اللي الـWorker بيدّيه للمكالمة: العناوين واسم المستخدم وكلمة السر المؤقتة. بيجي من
 * `/call/start` للمتصل ومن `/call/answer` للمستقبل، وبيعيش وقت المكالمة بس: مابيتخزنش ومابيتسجلش.
 *
 * The relay server the Worker hands the call: the addresses, the user name and the short-lived
 * secret. It comes from `/call/start` for the caller and `/call/answer` for the callee, and lives for
 * the call only: it is never stored and never logged.
 */
data class TurnConfig(
    val urls: List<String>,
    val username: String,
    val credential: String
) {
    /** مفيش عنوان تاني يتحط في [toString]: الرموز مابتتسربش في سجل ولا رسالة خطأ. */
    /** The secret never appears in [toString], so it cannot leak into a log or an error line. */
    override fun toString(): String = "TurnConfig(urls=" + urls.size + ")"

    companion object {
        /** أقصى عدد عناوين، عشان رد غريب مايملّاش الذاكرة. / At most this many addresses. */
        const val MAX_URLS = 8

        /**
         * `turn` من رد الـWorker → [TurnConfig]، أو null لو مفيش عناوين صالحة. `urls` ممكن تيجي
         * نص واحد أو مصفوفة، واسم المستخدم وكلمة السر ممكن يغيبوا (STUN بس).
         *
         * The Worker's `turn` object → [TurnConfig], or null when no usable address is there. `urls`
         * may be one string or an array, and the user name and secret may be absent (STUN only).
         */
        fun from(json: JSONObject?): TurnConfig? {
            if (json == null) return null
            val raw = json.opt("urls")
            val found = ArrayList<String>()
            when (raw) {
                is String -> found.add(raw)
                is JSONArray -> for (i in 0 until raw.length()) {
                    val item = raw.optString(i, "")
                    if (item.isNotBlank()) found.add(item)
                }
            }
            val urls = found.map { it.trim() }
                .filter { it.startsWith("turn:") || it.startsWith("turns:") || it.startsWith("stun:") || it.startsWith("stuns:") }
                .take(MAX_URLS)
            if (urls.isEmpty()) return null
            return TurnConfig(
                urls = urls,
                username = json.optString("username", "").trim(),
                credential = json.optString("credential", "").trim()
            )
        }

        /** نفس [from] من نص JSON، وnull لو النص مش JSON. / The same from JSON text; null when it is not JSON. */
        fun parse(text: String?): TurnConfig? {
            if (text.isNullOrBlank()) return null
            return try {
                from(JSONObject(text))
            } catch (e: Exception) {
                null
            }
        }

        /** عكس [parse]، لتمرير المفتاح من شاشة لشاشة في الـIntent. / The reverse, for the Intent. */
        fun toJson(config: TurnConfig): String = JSONObject()
            .put("urls", JSONArray(config.urls))
            .put("username", config.username)
            .put("credential", config.credential)
            .toString()
    }
}

/**
 * مرشح اتصال واحد زي ما بيتكتب في مستند المكالمة: نص JSON صغير فيه الـmid ورقم الـm-line والـSDP.
 * القواعد بتحدد ١٢٨ مرشح كحد أقصى لكل طرف، فالتطبيق بيبعت ١٠٠ مرشح بالكتير وبيرمي الباقي.
 *
 * One connection candidate as written into the call document: a small JSON text carrying the mid,
 * the m-line index and the SDP. The rules cap each side at 128 candidates, so the app sends at most
 * 100 and drops the rest.
 */
data class SignalCandidate(val mid: String, val index: Int, val sdp: String) {

    fun encode(): String = JSONObject().put("m", mid).put("i", index).put("s", sdp).toString()

    companion object {
        /** الحد اللي التطبيق بيقف عنده، تحت حد القواعد (١٢٨). / Where the app stops, under the rules' 128. */
        const val MAX_SENT = 100

        /**
         * سقف الطرف الواحد في الleg: الاتنين في نفس القايمة، ف٦٠ من هنا و٦٠ من هناك بيسيبوا ١٢٠ تحت
         * حد القواعد (١٢٨).
         *
         * One side's cap on a leg: both sides share one list, so 60 from here and 60 from there leave
         * 120 under the rules' 128.
         */
        const val MAX_LEG_SENT = 60

        /** أقصى طول لعرض واحد أو رد واحد، زي القواعد بالظبط. / The longest offer or answer, as the rules say. */
        const val MAX_SDP = 8192

        /** مرشح من نص، أو null لو النص مش مرشح سليم. / A candidate from text, or null when it is not one. */
        fun decode(text: String): SignalCandidate? = try {
            val json = JSONObject(text)
            val sdp = json.optString("s", "")
            if (sdp.isBlank() || sdp.length > 1024) null
            else SignalCandidate(json.optString("m", ""), json.optInt("i", 0), sdp)
        } catch (e: Exception) {
            null
        }
    }
}
