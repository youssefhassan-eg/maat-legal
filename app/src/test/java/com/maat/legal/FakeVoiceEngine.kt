package com.maat.legal

import com.maat.legal.calls.SignalCandidate
import com.maat.legal.calls.TurnConfig
import com.maat.legal.calls.VoiceEngine

/**
 * محرك صوت بديل للاختبارات: بيسجّل اللي اتطلب منه، ويسيب الاختبار يقول لـ[VoiceEngine.Listener]
 * إيه اللي حصل (عرض، مرشح، اتصال، فشل) من غير WebRTC ولا مكتبة نيتف.
 *
 * A stand-in voice engine for tests: it records what it was asked, and lets the test tell the
 * [VoiceEngine.Listener] what happened (an offer, a candidate, a link, a failure) with no WebRTC and
 * no native library.
 */
class FakeVoiceEngine : VoiceEngine {
    var startCount = 0
    var stopCount = 0
    var turn: TurnConfig? = null
    var asCaller: Boolean? = null
    var listener: VoiceEngine.Listener? = null
    var mutedState = false
    val remoteOffers = ArrayList<String>()
    val remoteAnswers = ArrayList<String>()
    val remoteCandidates = ArrayList<SignalCandidate>()

    override fun start(turn: TurnConfig?, asCaller: Boolean, listener: VoiceEngine.Listener) {
        startCount++
        this.turn = turn
        this.asCaller = asCaller
        this.listener = listener
    }

    override fun onRemoteOffer(sdp: String) {
        remoteOffers.add(sdp)
    }

    override fun onRemoteAnswer(sdp: String) {
        remoteAnswers.add(sdp)
    }

    override fun addRemoteCandidate(candidate: SignalCandidate) {
        remoteCandidates.add(candidate)
    }

    override fun setMuted(muted: Boolean) {
        mutedState = muted
    }

    override fun stop() {
        stopCount++
    }
}
