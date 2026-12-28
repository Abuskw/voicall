package com.voicall.voicecall.webrtc

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.SignalBody
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import com.voicall.voicecall.data.SignalMessage
import com.voicall.voicecall.data.CrashLogger
class WebRtcClient(
    private val context: Context,
    private val token: String,
    private val callId: String,
    private val isCaller: Boolean,
    initialAudioRoute: AudioRoute = AudioRoute.EARPIECE,
    private val onConnected: () -> Unit = {},
    private val onDisconnected: () -> Unit = {},
    private val onError: (String) -> Unit = {},
) {
    enum class AudioRoute { EARPIECE, SPEAKER, BLUETOOTH }

    // ─── FILL THESE IN ─────────────────────────────────────────────────
    private val TURN_USERNAME = "c94fa253b5fdeb7da0f5ff84"
    private val TURN_CREDENTIAL = "hXgNN+ViovjT+wOq"
    private val TURN_URLS = listOf(
        "stun:stun.relay.metered.ca:80",
        "turn:eu-central.relay.metered.ca:80",
        "turn:eu-central.relay.metered.ca:443",
        "turns:eu-central.relay.metered.ca:443?transport=tcp",
    )
    // ───────────────────────────────────────────────────────────────────

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var factory: PeerConnectionFactory? = null
    @Volatile
    private var audioRoute = initialAudioRoute

    private var lastSignalTimestamp: Long = 0L
    private var pendingOfferSdp: String? = null
    private val pendingIceCandidates = mutableListOf<IceCandidate>()
    private val processedPayloads = mutableSetOf<String>()
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun start() {
        Log.d("WRTC", "start() isCaller=$isCaller callId=$callId")
        CrashLogger.log("WebRtc.start isCaller=$isCaller callId=$callId")
        CrashLogger.key("rtc_call_id", callId)
        CrashLogger.key("rtc_is_caller", isCaller)
        initFactory()
        initPeerConnection()
        initLocalAudio()
        replayPendingSignals()
        if (isCaller) {
            createOffer()
        } else {
            Log.d("WRTC", "Callee waiting for offer")
        }
    }

    private fun initFactory() {
        val initOptions = PeerConnectionFactory.InitializationOptions.builder(context)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOptions)

        val audioDeviceModule = org.webrtc.audio.JavaAudioDeviceModule.builder(context)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .setAudioSource(android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION)
            .createAudioDeviceModule()

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(null))
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(null, true, true))
            .createPeerConnectionFactory()
    }

    private fun initPeerConnection() {
        val iceServers = TURN_URLS.map { url ->
            PeerConnection.IceServer.builder(url)
                .setUsername(TURN_USERNAME)
                .setPassword(TURN_CREDENTIAL)
                .createIceServer()
        }

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            iceTransportsType = PeerConnection.IceTransportsType.ALL
        }

        peerConnection = factory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                Log.d("WRTC", "Local ICE: ${candidate.sdpMid}")
                sendSignal("ice", iceCandidateToJson(candidate))
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {
                Log.d("WRTC", "ICE candidates removed: ${candidates?.size}")
            }

            override fun onSignalingChange(state: PeerConnection.SignalingState?) {
                Log.d("WRTC", "Signaling state: $state")
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                Log.d("WRTC", "ICE connection: $state")
                CrashLogger.log("ICE: $state")
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        setupAudioForCall()
                        onConnected()
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        CrashLogger.nonFatal(Exception("ICE disconnected"), "WebRtcClient")
                        onDisconnected()
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        onDisconnected()
                        onError("ICE connection failed")
                    }
                    else -> {}
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                Log.d("WRTC", "ICE gathering: $state")
            }

            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                Log.d("WRTC", "Remote track added")
            }
        })
    }

    private fun initLocalAudio() {
        val audioConstraints = MediaConstraints().apply {

            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }

        audioSource = factory?.createAudioSource(audioConstraints)
        localAudioTrack = factory?.createAudioTrack("voicall_audio", audioSource)

        localAudioTrack?.let {
            peerConnection?.addTrack(it, listOf("voicall_stream"))
        }
        Log.d("WRTC", "Local audio track added")
    }

    private fun createOffer() {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }

        peerConnection?.createOffer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) {
                Log.d("WRTC", "Offer created")
                peerConnection?.setLocalDescription(SimpleSdpObserver(), sdp)
                sendSignal("offer", sdp.description)
            }

            override fun onCreateFailure(error: String?) {
                Log.e("WRTC", "Offer creation failed: $error")
                CrashLogger.nonFatal(Exception("Offer creation failed: $error"), "WebRtcClient")
                onError("Offer failed: $error")
            }

            override fun onSetSuccess() {}
            override fun onSetFailure(error: String?) {}
        }, constraints)
    }
    fun handleSignal(type: String, payload: String) {
        val key = "$type:$payload"
        if (key in processedPayloads) {
            Log.d("WRTC", "Duplicate signal skipped: $type")
            return
        }
        processedPayloads.add(key)
        Log.d("WRTC", "handleSignal: $type")
        CrashLogger.log("signal received: $type (${payload.length} bytes)")
        when (type) {
            "offer" -> handleOffer(payload)
            "answer" -> handleAnswer(payload)
            "ice" -> handleRemoteIce(payload)
        }
    }
    private fun handleOffer(sdp: String) {
        Log.d("WRTC", "Handling offer")
        val remoteSdp = SessionDescription(SessionDescription.Type.OFFER, sdp)
        peerConnection?.setRemoteDescription(SimpleSdpObserver(), remoteSdp)

        // Drain any ICE candidates that arrived before the offer
        pendingIceCandidates.forEach { peerConnection?.addIceCandidate(it) }
        pendingIceCandidates.clear()

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }

        peerConnection?.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) {
                Log.d("WRTC", "Answer created")
                peerConnection?.setLocalDescription(SimpleSdpObserver(), sdp)
                sendSignal("answer", sdp.description)
            }

            override fun onCreateFailure(error: String?) {
                Log.e("WRTC", "Answer creation failed: $error")
                onError("Answer failed: $error")
            }

            override fun onSetSuccess() {}
            override fun onSetFailure(error: String?) {}
        }, constraints)
    }

    private fun handleAnswer(sdp: String) {
        Log.d("WRTC", "Handling answer")
        val remoteSdp = SessionDescription(SessionDescription.Type.ANSWER, sdp)
        peerConnection?.setRemoteDescription(SimpleSdpObserver(), remoteSdp)
    }
    private fun replayPendingSignals() {
        scope.launch {
            try {
                val res = ApiClient.api.getSignals("Bearer $token", callId, null)
                val signals = res.body().orEmpty()
                Log.d("WRTC", "Replaying ${signals.size} pending signal(s)")
                CrashLogger.log("replay: ${signals.size} pending signals")
                for (s in signals) {
                    handleSignal(s.type, s.payload)
                }
            } catch (e: Exception) {
                Log.e("WRTC", "Replay failed", e)
                CrashLogger.nonFatal(e, "replayPendingSignals")
            }
        }
    }
    private fun handleRemoteIce(json: String) {
        val candidate = jsonToIceCandidate(json) ?: return
        if (peerConnection?.remoteDescription == null) {
            Log.d("WRTC", "Buffering ICE (no remote desc yet)")
            pendingIceCandidates.add(candidate)
        } else {
            peerConnection?.addIceCandidate(candidate)
        }
    }



    private fun sendSignal(type: String, payload: String) {
        scope.launch {
            try {
                ApiClient.api.sendSignal(
                    "Bearer $token",
                    callId,
                    SignalBody(type, payload),
                )
            } catch (e: Exception) {
                Log.e("WRTC", "Send signal failed", e)
            }
        }
    }

    private fun setupAudioForCall() {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isMicrophoneMute = false
        applyAudioRoute(audioRoute)
        Log.d("WRTC", "Audio mode: IN_COMMUNICATION, route=$audioRoute")
    }
    fun hangup() {
        Log.d("WRTC", "hangup()")
        pollJob?.cancel()
        pollJob = null
        try {
            localAudioTrack?.dispose()
            localAudioTrack = null
        } catch (_: Exception) {}
        try {
            audioSource?.dispose()
            audioSource = null
        } catch (_: Exception) {}
        try {
            peerConnection?.close()
            peerConnection?.dispose()
            peerConnection = null
        } catch (_: Exception) {}
        try {
            factory?.dispose()
            factory = null
        } catch (_: Exception) {}
        try {
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {}
        scope.cancel()
    }
    fun setSpeaker(on: Boolean) {
        setAudioRoute(if (on) AudioRoute.SPEAKER else AudioRoute.EARPIECE)
    }

    fun setAudioRoute(route: AudioRoute) {
        audioRoute = route
        applyAudioRoute(route)
        Log.d("WRTC", "Audio route: $route")
    }

    private fun applyAudioRoute(route: AudioRoute) {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        when (route) {
            AudioRoute.SPEAKER -> {
                if (audioManager.isBluetoothScoOn) audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
                audioManager.isSpeakerphoneOn = true
            }
            AudioRoute.BLUETOOTH -> {
                audioManager.isSpeakerphoneOn = false
                audioManager.startBluetoothSco()
                audioManager.isBluetoothScoOn = true
            }
            AudioRoute.EARPIECE -> {
                if (audioManager.isBluetoothScoOn) audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
                audioManager.isSpeakerphoneOn = false
            }
        }
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
        Log.d("WRTC", "Muted: $muted")
    }
    private fun iceCandidateToJson(c: IceCandidate): String =
        JSONObject().apply {
            put("sdpMid", c.sdpMid)
            put("sdpMLineIndex", c.sdpMLineIndex)
            put("sdp", c.sdp)
        }.toString()

    private fun jsonToIceCandidate(json: String): IceCandidate? = try {
        val o = JSONObject(json)
        IceCandidate(
            o.getString("sdpMid"),
            o.getInt("sdpMLineIndex"),
            o.getString("sdp"),
        )
    } catch (e: Exception) {
        Log.e("WRTC", "Bad ICE json", e)
        null
    }

    private class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) { Log.e("WRTC", "SDP create fail: $error") }
        override fun onSetFailure(error: String?) { Log.e("WRTC", "SDP set fail: $error") }
    }
}