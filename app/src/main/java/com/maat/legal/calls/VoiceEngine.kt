package com.maat.legal.calls

/**
 * محرك الصوت اللي بيبني الاتصال بين الطرفين. ده الحد الفاصل بين منطق المكالمة (اللي بيتجرّب على
 * الجهاز الافتراضي) وبين WebRTC نفسه (اللي محتاج مكتبة نيتف). كل النداءات والردود بتيجي على الخيط
 * الرئيسي، والمحرك بيرد على [Listener] على الخيط الرئيسي كمان.
 *
 * The voice engine that builds the connection between the two sides. It is the line between the
 * call logic (tested on the JVM) and WebRTC itself (which needs the native library). Every call and
 * every reply is on the main thread, and the engine answers its [Listener] on the main thread too.
 */
interface VoiceEngine {

    /** اللي المحرك بيقوله للمكالمة. / What the engine tells the call. */
    interface Listener {
        /** عرض المتصل جاهز، يتكتب في المستند. / The caller's offer is ready, to be written. */
        fun onLocalOffer(sdp: String)

        /** رد المستقبل جاهز. / The callee's answer is ready. */
        fun onLocalAnswer(sdp: String)

        /** مرشح اتصال جديد من الجهاز ده. / A new connection candidate from this device. */
        fun onLocalCandidate(candidate: SignalCandidate)

        /** الصوت اتوصّل فعلًا. / The audio is really connected. */
        fun onConnected()

        /** الاتصال ضعف أو اتقطع ولسه ممكن يرجع. / The link weakened or dropped and may still come back. */
        fun onDisconnected()

        /** الاتصال فشل لقدّام، بكود قصير. / The connection failed for good, with a short code. */
        fun onFailed(code: String)
    }

    /** يبدأ: يجهّز المايك والاتصال. المتصل بيطلع منه عرض، والمستقبل بيستنى العرض. */
    /** Starts: prepares the microphone and the connection. The caller makes an offer, the callee waits for one. */
    fun start(turn: TurnConfig?, asCaller: Boolean, listener: Listener)

    /** عرض المتصل وصل (عند المستقبل). / The caller's offer arrived (on the callee). */
    fun onRemoteOffer(sdp: String)

    /** رد المستقبل وصل (عند المتصل). / The callee's answer arrived (on the caller). */
    fun onRemoteAnswer(sdp: String)

    /** مرشح من الطرف التاني. / A candidate from the other side. */
    fun addRemoteCandidate(candidate: SignalCandidate)

    /** كتم المايك أو فكّه. المحادثة بتفضل متوصلة. / Mutes or unmutes the microphone; the link stays up. */
    fun setMuted(muted: Boolean)

    /** يقفل كل حاجة ويحرر الموارد. آمن يتنده أكتر من مرة. / Closes everything and frees it. Safe to call twice. */
    fun stop()
}
