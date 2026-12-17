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
            // المصنع والمايك واحد للعملية كلها: تلات legs معناها تلات اتصالات، ومايك واحد.
            // One factory and one microphone for the whole process: three legs mean three connections
            // and one microphone.
            val holder = acquire(app)
            synchronized(holder) { holder.legs.add(this) }
            val f = holder.factory
            val audio = holder.track
            if (f == null || audio == null) {
                fail("voice_init")
                return
            }
            track = audio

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
            // نفس المسار الصوتي بيتضاف لكل اتصال، والكتم عليه بيكتم المايك في كلهم مرة واحدة.
            // The same audio track goes into every connection, so muting it mutes the microphone in
            // all of them at once.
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
        connection = null
        track = null
        listener = null
        val leg = this
        // التنضيف على خيط لوحده: dispose ممكن يستنى، ومانوقفش الشاشة بسببه. المصنع والمايك بيتقفلوا
        // لما آخر leg يخرج بس.
        // Cleanup on its own thread: dispose can wait, and the screen must not stall on it. The factory
        // and the microphone are closed only when the last leg leaves.
        Thread {
            try {
                pc?.close()
                pc?.dispose()
            } catch (e: Throwable) {
                // تنضيف اتصال الصوت على خيطه: فشل التنضيف مايوقفش قفل الleg.
                // Disposing the audio connection on its own thread: a failed dispose does not stop the leg closing.
            }
            release(leg)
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

    /** اللي بيتشارك بين الlegs: المصنع، والمايك، والمسار الصوتي، وعدّاد اللي بيستخدموه. */
    /** What the legs share: the factory, the microphone, the audio track and a count of its users. */
    private class Shared {
        var factory: PeerConnectionFactory? = null
        var module: JavaAudioDeviceModule? = null
        var source: AudioSource? = null
        var track: AudioTrack? = null
        var users = 0
        val legs = ArrayList<WebRtcVoice>()
    }

    companion object {
        private var ready = false
        private val shared = Shared()

        /** تهيئة المكتبة مرة واحدة في العملية. / Initializes the library once per process. */
        @Synchronized
        private fun init(context: Context) {
            if (ready) return
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
            )
            ready = true
        }

        /**
         * المصنع والمايك بيتعملوا أول مرة، وبعد كده كل leg بياخد نفس المصنع ونفس المسار الصوتي.
         * أخطاء المايك أو مخرج الصوت بتروح لكل الlegs الشغالة، لأن المايك واحد.
         *
         * The factory and the microphone are made once, and every leg after that takes the same
         * factory and the same audio track. A microphone or output error reaches every running leg,
         * because there is one microphone.
         */
        @Synchronized
        private fun acquire(context: Context): Shared {
            if (shared.factory == null) {
                init(context)
                val adm = JavaAudioDeviceModule.builder(context)
                    .setUseHardwareAcousticEchoCanceler(true)
                    .setUseHardwareNoiseSuppressor(true)
                    .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                        override fun onWebRtcAudioRecordInitError(message: String?) = allFail("mic_init")
                        override fun onWebRtcAudioRecordStartError(
                            code: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                            message: String?
                        ) = allFail("mic_start")

                        override fun onWebRtcAudioRecordError(message: String?) = allFail("mic_error")
                    })
                    .setAudioTrackErrorCallback(object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                        override fun onWebRtcAudioTrackInitError(message: String?) = allFail("out_init")
                        override fun onWebRtcAudioTrackStartError(
                            code: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                            message: String?
                        ) = allFail("out_start")

                        override fun onWebRtcAudioTrackError(message: String?) = allFail("out_error")
                    })
                    .createAudioDeviceModule()
                shared.module = adm
                val factory = PeerConnectionFactory.builder().setAudioDeviceModule(adm).createPeerConnectionFactory()
                shared.factory = factory
                val source = factory.createAudioSource(MediaConstraints())
                shared.source = source
                shared.track = factory.createAudioTrack("maat-audio", source)
            }
            shared.users++
            return shared
        }

        /** المايك أو مخرج الصوت وقع: كل الlegs الشغالة بتفشل، لأن المايك واحد. */
        /** The microphone or the output failed: every running leg fails, because there is one microphone. */
        private fun allFail(code: String) {
            val running = synchronized(shared) { ArrayList(shared.legs) }
            for (leg in running) leg.fail(code)
        }

        /** leg خرج: بيتشال من القايمة، وآخر واحد بيقفل المصنع والمايك. / A leg leaves; the last one closes the factory and the microphone. */
        @Synchronized
        private fun release(leg: WebRtcVoice) {
            synchronized(shared) { shared.legs.remove(leg) }
            if (shared.users > 0) shared.users--
            if (shared.users > 0) return
            val factory = shared.factory
            val module = shared.module
            val track = shared.track
            val source = shared.source
            shared.factory = null
            shared.module = null
            shared.track = null
            shared.source = null
            Thread {
                try {
                    track?.dispose()
                    source?.dispose()
                    factory?.dispose()
                    module?.release()
                } catch (e: Throwable) {
                    // تنضيف موارد الصوت المشتركة: فشل التنضيف مايوقفش خروج الleg الأخير.
                    // Disposing the shared audio resources: a failed dispose does not stop the last leg leaving.
                }
            }.start()
        }
    }
}
