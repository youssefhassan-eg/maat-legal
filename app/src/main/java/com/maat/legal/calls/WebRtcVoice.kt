package com.maat.legal.calls

import android.content.Context
import com.maat.legal.util.AppExecutors
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * محرك الصوت الحقيقي على WebRTC: مسار صوت واحد بس (مايك ← الطرف التاني)، من غير فيديو ولا قنوات
 * بيانات ولا أي تسجيل على القرص. الصوت بيمشي بين الجهازين، والمرحّل (TURN) بيشتغل لما الاتصال
 * المباشر مايعديش.
 *
 * The real voice engine on WebRTC: one audio path only (microphone to the other side), with no
 * video, no data channel and no recording to disk. The sound goes between the two devices, and the
 * relay (TURN) carries it when a direct link cannot.
 *
 * كل النداءات من الخيط الرئيسي، وكل رد على [VoiceEngine.Listener] بيرجع على الخيط الرئيسي.
 * Every call comes from the main thread, and every reply to the listener returns on the main thread.
 */
class WebRtcVoice(context: Context) : VoiceEngine {

    private val app: Context = context.applicationContext
    private val lock = Any()

    private var listener: VoiceEngine.Listener? = null
    private var factory: PeerConnectionFactory? = null
    private var module: JavaAudioDeviceModule? = null
    private var source: AudioSource? = null
    private var track: AudioTrack? = null
    private var connection: PeerConnection? = null

    @Volatile
    private var stopped = false
    private var remoteReady = false
    private val waiting = ArrayList<SignalCandidate>()

    override fun start(turn: TurnConfig?, asCaller: Boolean, listener: VoiceEngine.Listener) {
        this.listener = listener
        if (turn == null) {
            // مفيش خادم ترحيل: مفيش اتصال بنثق فيه على شبكة الموبايل، فبنقول بدل ما نسكت.
            // No relay server: no link we can trust on a mobile network, so it is said, not hidden.
            fail("no_relay")
            return
        }
        try {
            init(app)
            val adm = JavaAudioDeviceModule.builder(app)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                    override fun onWebRtcAudioRecordInitError(message: String?) = fail("mic_init")
                    override fun onWebRtcAudioRecordStartError(
                        code: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                        message: String?
                    ) = fail("mic_start")

                    override fun onWebRtcAudioRecordError(message: String?) = fail("mic_error")
                })
                .setAudioTrackErrorCallback(object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                    override fun onWebRtcAudioTrackInitError(message: String?) = fail("out_init")
                    override fun onWebRtcAudioTrackStartError(
                        code: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                        message: String?
                    ) = fail("out_start")

                    override fun onWebRtcAudioTrackError(message: String?) = fail("out_error")
                })
                .createAudioDeviceModule()
            module = adm
            val f = PeerConnectionFactory.builder().setAudioDeviceModule(adm).createPeerConnectionFactory()
            factory = f

            val server = PeerConnection.IceServer.builder(turn.urls).apply {
                if (turn.username.isNotBlank()) setUsername(turn.username)
                if (turn.credential.isNotBlank()) setPassword(turn.credential)
            }.createIceServer()
            val config = PeerConnection.RTCConfiguration(listOf(server)).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            }
            val pc = f.createPeerConnection(config, observer)
            if (pc == null) {
                fail("pc_null")
                return
            }
            connection = pc
            val src = f.createAudioSource(MediaConstraints())
            source = src
            val audio = f.createAudioTrack("maat-audio", src)
            track = audio
            pc.addTrack(audio, listOf("maat-stream"))
            if (asCaller) makeOffer(pc)
        } catch (e: Throwable) {
            // مكتبة الصوت ماشتغلتش على الجهاز ده: كود قصير مش رسالة عامة.
            // The audio library did not start on this device: a short code, not a generic line.
            fail("voice_init")
        }
    }

    /** المتصل: عرض، وبعدين تثبيته كوصف محلي، وبعدين بيتبعت. / Caller: offer, set it locally, then send it. */
    private fun makeOffer(pc: PeerConnection) {
        pc.createOffer(object : Sdp("offer") {
            override fun created(description: SessionDescription) {
                pc.setLocalDescription(object : Sdp("offer_set") {
                    override fun done() = tell { it.onLocalOffer(description.description) }
                }, description)
            }
        }, MediaConstraints())
    }

    override fun onRemoteOffer(sdp: String) {
        val pc = connection ?: return
        pc.setRemoteDescription(object : Sdp("remote_offer") {
            override fun done() {
                markRemoteReady(pc)
                pc.createAnswer(object : Sdp("answer") {
                    override fun created(description: SessionDescription) {
                        pc.setLocalDescription(object : Sdp("answer_set") {
                            override fun done() = tell { it.onLocalAnswer(description.description) }
                        }, description)
                    }
                }, MediaConstraints())
            }
        }, SessionDescription(SessionDescription.Type.OFFER, sdp))
    }

    override fun onRemoteAnswer(sdp: String) {
        val pc = connection ?: return
        pc.setRemoteDescription(object : Sdp("remote_answer") {
            override fun done() = markRemoteReady(pc)
        }, SessionDescription(SessionDescription.Type.ANSWER, sdp))
    }

    override fun addRemoteCandidate(candidate: SignalCandidate) {
        val pc = connection ?: return
        val ready = synchronized(lock) {
            if (!remoteReady) waiting.add(candidate)
            remoteReady
        }
        if (ready) pc.addIceCandidate(IceCandidate(candidate.mid, candidate.index, candidate.sdp))
    }

    /** الوصف البعيد اتثبّت: المرشحين اللي وصلوا قبله بيتضافوا دلوقتي. / The remote description is set: queued candidates go in. */
    private fun markRemoteReady(pc: PeerConnection) {
        val queued = synchronized(lock) {
            remoteReady = true
            val copy = ArrayList(waiting)
            waiting.clear()
            copy
        }
        for (c in queued) pc.addIceCandidate(IceCandidate(c.mid, c.index, c.sdp))
    }

    override fun setMuted(muted: Boolean) {
        track?.setEnabled(!muted)
    }

    override fun stop() {
        if (stopped) return
        stopped = true
        val pc = connection
        val audio = track
        val src = source
        val f = factory
        val adm = module
        connection = null
        track = null
        source = null
        factory = null
        module = null
        listener = null
        // التنضيف على خيط لوحده: dispose ممكن يستنى، ومانوقفش الشاشة بسببه.
        // Cleanup on its own thread: dispose can wait, and the screen must not stall on it.
        Thread {
            try {
                pc?.close()
                pc?.dispose()
                audio?.dispose()
                src?.dispose()
                f?.dispose()
                adm?.release()
            } catch (e: Throwable) {
            }
        }.start()
    }

    /** الفشل مرة واحدة بس، وعلى الخيط الرئيسي. / A failure is reported once, on the main thread. */
    private fun fail(code: String) = tell { it.onFailed(code) }

    private fun tell(block: (VoiceEngine.Listener) -> Unit) {
        AppExecutors.main {
            if (stopped) return@main
            listener?.let(block)
        }
    }

    private val observer = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED -> tell { it.onConnected() }
                PeerConnection.IceConnectionState.DISCONNECTED -> tell { it.onDisconnected() }
                PeerConnection.IceConnectionState.FAILED -> fail("ice_failed")
                else -> {}
            }
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidate(candidate: IceCandidate?) {
            val c = candidate ?: return
            tell { it.onLocalCandidate(SignalCandidate(c.sdpMid.orEmpty(), c.sdpMLineIndex, c.sdp.orEmpty())) }
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
        override fun onAddStream(stream: MediaStream?) {}
        override fun onRemoveStream(stream: MediaStream?) {}
        override fun onDataChannel(channel: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
    }

    /** مراقب الـSDP: النجاح بيروح لـ[created] أو [done]، والفشل بيتحوّل لكود قصير. */
    /** The SDP observer: success goes to [created] or [done], and a failure becomes a short code. */
    private abstract inner class Sdp(private val what: String) : SdpObserver {
        open fun created(description: SessionDescription) {}
        open fun done() {}
        override fun onCreateSuccess(description: SessionDescription?) {
            if (description != null) created(description)
        }

        override fun onSetSuccess() = done()
        override fun onCreateFailure(error: String?) = fail(what + "_c")
        override fun onSetFailure(error: String?) = fail(what + "_s")
    }

    companion object {
        private var ready = false

        /** تهيئة المكتبة مرة واحدة في العملية. / Initializes the library once per process. */
        @Synchronized
        private fun init(context: Context) {
            if (ready) return
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
            )
            ready = true
        }
    }
}
