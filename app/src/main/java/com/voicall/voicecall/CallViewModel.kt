package com.voicall.voicecall
import com.voicall.voicecall.data.AppAnalytics
import com.voicall.voicecall.data.ErrorMapper
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.InviteBody
import com.voicall.voicecall.webrtc.WebRtcClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.voicall.voicecall.data.EventsClient
import com.voicall.voicecall.data.CrashLogger
sealed class CallState {
    object Idle : CallState()
    data class StartingCall(
        val calleeName: String,
        val calleePhotoUrl: String? = null,
    ) : CallState()
    data class OutgoingDialing(
        val callId: String,
        val calleeName: String,
        val calleePhotoUrl: String? = null,   // ← add
    ) : CallState()
    data class IncomingRinging(val callId: String, val callerName: String) : CallState()
    data class Active(
        val callId: String,
        val otherName: String,
        val isCaller: Boolean,
        val otherPhotoUrl: String? = null,    // ← add
    ) : CallState()
    data class Ended(val callId: String, val reason: String) : CallState()
}

object CallViewModel : ViewModel() {
    init {
        EventsClient.onCallState = { json ->
            val callId = json.optString("callId")
            val state = json.optString("state")
            if (callId.isNotEmpty() && state.isNotEmpty()) {
                onFcmCallUpdate(
                    callId,
                    state,
                    json.optString("reason").takeIf { it.isNotEmpty() },
                )
            }
        }
        EventsClient.onCallSignal = { json ->
            val type = json.optString("type")
            val payload = json.optString("payload")
            if (type.isNotEmpty() && payload.isNotEmpty()) {
                rtcClient?.handleSignal(type, payload)
            }
        }
        EventsClient.onConnected = {
            resyncAfterReconnect()
        }
    }

    private val _state = MutableStateFlow<CallState>(CallState.Idle)
    val state: StateFlow<CallState> = _state

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected
    enum class AudioConnectionStatus { CONNECTING, CONNECTED, RECONNECTING, FAILED }
    private val _connectionStatus =
        MutableStateFlow(AudioConnectionStatus.CONNECTING)
    val connectionStatus: StateFlow<AudioConnectionStatus> = _connectionStatus
    private val _lastCallError = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val lastCallError: StateFlow<String?> = _lastCallError
    private val _token = MutableStateFlow<String?>(null)
    private var currentCallId: String? = null
    private var pollJob: Job? = null
    private var heartbeatJob: Job? = null
    private var heartbeatCallId: String? = null
    private var rtcClient: WebRtcClient? = null
    private var appContext: Context? = null
    @Volatile
    private var hasConnected = false
    enum class AudioRoute { EARPIECE, SPEAKER, BLUETOOTH }
    private val _audioRoute = MutableStateFlow(AudioRoute.EARPIECE)
    val audioRoute: StateFlow<AudioRoute> = _audioRoute

    fun setToken(t: String?) { _token.value = t }

    fun startCall(
        calleeUserId: String,
        calleeName: String,
        calleePhotoUrl: String? = null,
    ) {
        if (_state.value != CallState.Idle) return
        val token = _token.value ?: run {
            CrashLogger.nonFatal(IllegalStateException("startCall: no token"), "CallViewModel")
            return
        }
        _state.value = CallState.StartingCall(calleeName, calleePhotoUrl)
        CrashLogger.log("startCall: callee=$calleeName id=${calleeUserId.take(8)}")
        CrashLogger.key("call_role", "caller")
        viewModelScope.launch {
            try {
                val res = ApiClient.api.invite("Bearer $token", InviteBody(calleeUserId))
                val body = res.body()
                if (res.isSuccessful && body != null) {
                    AppAnalytics.logEvent(AppAnalytics.CALL_STARTED)
                    currentCallId = body.callId
                    CrashLogger.log("startCall: invite ok, callId=${body.callId}")
                    CrashLogger.key("call_id", body.callId)
                    _state.value = CallState.OutgoingDialing(
                        body.callId,
                        body.calleeName,
                        body.calleePhotoUrl ?: calleePhotoUrl,
                    )
                    startPolling(body.callId, isCaller = true, otherName = body.calleeName)
                    startHeartbeat(body.callId)
                    resyncAfterReconnect()
                } else {
                    CrashLogger.log("startCall: invite failed code=${res.code()}")
                    _state.value = CallState.Ended("", ErrorMapper.fromResponse(res))
                }
            } catch (e: Exception) {
                val msg = ErrorMapper.fromException(e)
                CrashLogger.nonFatal(e, "startCall")
                Log.e("CALL", "invite failed: $msg", e)
                _state.value = CallState.Ended("", msg)
            }
        }
    }

    suspend fun acceptIncomingAwait(
        callId: String,
        callerName: String,
        callerPhotoUrl: String? = null,
    ): Boolean {
        val token = _token.value ?: run {
            CrashLogger.nonFatal(IllegalStateException("acceptIncoming: no token"), "CallViewModel")
            _lastCallError.value = "Not logged in. Please log in again."
            return false
        }
        CrashLogger.log("acceptIncoming: callId=$callId from $callerName")
        CrashLogger.key("call_role", "callee")
        CrashLogger.key("call_id", callId)
        _lastCallError.value = null
        return try {
            val res = ApiClient.api.accept("Bearer $token", callId)
            if (!res.isSuccessful) {
                val msg = ErrorMapper.fromResponse(res)
                CrashLogger.log("acceptIncoming: failed code=${res.code()} msg=$msg")
                CrashLogger.nonFatal(Exception("accept HTTP ${res.code()}: $msg"), "acceptIncoming")
                Log.e("CALL", "accept failed: ${res.code()} — $msg")
                _lastCallError.value = msg
                return false
            }
            currentCallId = callId
            AppAnalytics.logEvent(AppAnalytics.CALL_ACCEPTED)
            _state.value = CallState.Active(
                callId, callerName, isCaller = false,
                otherPhotoUrl = callerPhotoUrl,
            )
            startPolling(callId, isCaller = false, otherName = callerName)
            startHeartbeat(callId)
            Log.d("CALL", "accept succeeded for $callId")
            true
        } catch (e: Exception) {
            val msg = ErrorMapper.fromException(e)
            CrashLogger.nonFatal(e, "acceptIncoming")
            Log.e("CALL", "accept error: $msg", e)
            _lastCallError.value = msg
            false
        }
    }
    fun declineIncoming(callId: String) {
        val token = _token.value ?: return
        viewModelScope.launch {
            try {
                val response = ApiClient.api.decline("Bearer $token", callId)
                if (response.isSuccessful) {
                    AppAnalytics.logEvent(AppAnalytics.CALL_DECLINED)
                }
            } catch (_: Exception) {}
            currentCallId = null
            _state.value = CallState.Idle
        }
    }
    fun resyncAfterReconnect() {
        val token = _token.value ?: return
        val callId = currentCallId ?: return
        Log.d("CALL", "Resync after reconnect for $callId")
        viewModelScope.launch {
            try {
                val res = ApiClient.api.callState("Bearer $token", callId)
                val response = res.body() ?: return@launch
                val state = response.state
                Log.d("CALL", "Resync state: $state")
                onFcmCallUpdate(callId, state, response.endReason)
            } catch (e: Exception) {
                Log.e("CALL", "Resync failed", e)
            }
        }
    }
    fun endCall() {
        val token = _token.value ?: run {
            CrashLogger.nonFatal(IllegalStateException("endCall: no token"), "CallViewModel")
            return
        }
        val callId = currentCallId ?: run {
            CrashLogger.log("endCall: no current callId — no-op")
            return
        }
        val completionEvent = when (_state.value) {
            is CallState.OutgoingDialing -> AppAnalytics.CALL_CANCELLED
            is CallState.Active -> AppAnalytics.CALL_ENDED
            else -> null
        }
        CrashLogger.log("endCall: callId=$callId")
        CrashLogger.key("call_id", "")
        stopHeartbeat()
        currentCallId = null
        viewModelScope.launch {
            try {
                val response = ApiClient.api.end("Bearer $token", callId)
                if (response.isSuccessful && completionEvent != null) {
                    AppAnalytics.logEvent(completionEvent)
                }
            } catch (e: Exception) {
                CrashLogger.nonFatal(e, "endCall")
            }
            stopRtc()
            stopPolling()
            _state.value = CallState.Idle
        }
    }

    fun cancelDialing() = endCall()

    fun onFcmCallUpdate(callId: String, newState: String, reason: String? = null) {
        Log.d("CALL", "FCM update: $callId -> $newState")
        CrashLogger.log("call state: $callId -> $newState")
        when (newState) {
            "accepted" -> {
                val curr = _state.value
                if (curr is CallState.OutgoingDialing && curr.callId == callId) {
                    _state.value = CallState.Active(
                        callId, curr.calleeName, isCaller = true,
                        otherPhotoUrl = curr.calleePhotoUrl,
                    )
                    currentCallId = callId
                    startHeartbeat(callId)
                }
            }
            "reconnecting" -> {
                val curr = _state.value
                if (curr is CallState.Active && curr.callId == callId) {
                    _connectionStatus.value = AudioConnectionStatus.RECONNECTING
                }
            }
            "declined", "missed", "ended" -> {
                stopHeartbeat()
                stopRtc()
                stopPolling()
                currentCallId = null
                _state.value = CallState.Ended(
                    callId,
                    when {
                        reason == "connection_lost" -> "Connection lost"
                        newState == "declined" -> "Declined"
                        newState == "missed" -> "No answer"
                        else -> "Call ended"
                    },
                )
            }
        }
    }

    fun resetToIdle() {
        stopHeartbeat()
        stopRtc()
        stopPolling()
        currentCallId = null
        _audioRoute.value = AudioRoute.EARPIECE
        _state.value = CallState.Idle
    }

    // Call this from MainActivity when state becomes Active
    fun startRtc(context: Context) {
        val s = _state.value
        if (s !is CallState.Active && s !is CallState.OutgoingDialing) {
            CrashLogger.log("startRtc: skipped, state=$s")
            Log.d("CALL", "startRtc: not Active or OutgoingDialing, skipping")
            return
        }
        if (rtcClient != null) {
            CrashLogger.log("startRtc: already running")
            Log.d("CALL", "startRtc: already running")
            return
        }
        val token = _token.value ?: run {
            CrashLogger.nonFatal(IllegalStateException("startRtc: no token"), "CallViewModel")
            return
        }
        val callId = when (s) {
            is CallState.Active -> s.callId
            is CallState.OutgoingDialing -> s.callId
            else -> return
        }
        val isCaller = when (s) {
            is CallState.Active -> s.isCaller
            is CallState.OutgoingDialing -> true
            else -> true
        }

        val appCtx = context.applicationContext
        appContext = appCtx
        CrashLogger.log("startRtc: callId=$callId isCaller=$isCaller")
        CrashLogger.key("call_id", callId)
        CrashLogger.key("call_role", if (isCaller) "caller" else "callee")
        Log.d("CALL", "startRtc for $callId, isCaller=$isCaller")
        _connected.value = false
        _connectionStatus.value = AudioConnectionStatus.CONNECTING
        rtcClient = WebRtcClient(
            context = context.applicationContext,
            token = token,
            callId = callId,
            isCaller = isCaller,
            onConnected = {
                CrashLogger.log("WebRTC connected")
                Log.d("CALL", "WebRTC connected")
                _connectionStatus.value = AudioConnectionStatus.CONNECTED
                _connected.value = true
                appContext?.let { com.voicall.voicecall.util.CallFeedback.vibrateConnect(it) }

                val curr = _state.value
                if (curr is CallState.OutgoingDialing) {
                    _state.value = CallState.Active(
                        curr.callId, curr.calleeName, isCaller = true,
                        otherPhotoUrl = curr.calleePhotoUrl,
                    )
                }
            },
            onDisconnected = {
                CrashLogger.log("WebRTC disconnected")
                Log.d("CALL", "WebRTC disconnected")
                _connected.value = false
                _connectionStatus.value = AudioConnectionStatus.RECONNECTING
            },
            onError = { err ->
                _connected.value = false
                _connectionStatus.value = AudioConnectionStatus.FAILED
                CrashLogger.nonFatal(Exception("WebRTC: $err"), "WebRtcClient")
                Log.e("CALL", "WebRTC error: $err")
            },
        ).also { it.start() }
    }
    fun toggleSpeaker(on: Boolean) {
        setAudioRoute(if (on) AudioRoute.SPEAKER else AudioRoute.EARPIECE)
    }
    fun setAudioRoute(route: AudioRoute) {
        rtcClient?.setAudioRoute(
            when (route) {
                AudioRoute.SPEAKER -> WebRtcClient.AudioRoute.SPEAKER
                AudioRoute.BLUETOOTH -> WebRtcClient.AudioRoute.BLUETOOTH
                AudioRoute.EARPIECE -> WebRtcClient.AudioRoute.EARPIECE
            },
        )
        _audioRoute.value = route
    }
    fun toggleMute(muted: Boolean) { rtcClient?.setMuted(muted) }
    private fun stopRtc() {
        stopHeartbeat()
        appContext?.let {
            com.voicall.voicecall.util.CallFeedback.vibrateEnd(it)
        }
        rtcClient?.hangup()
        rtcClient = null
        _connected.value = false
        hasConnected = false
        _connectionStatus.value = AudioConnectionStatus.CONNECTING
        _audioRoute.value = AudioRoute.EARPIECE
    }
    private fun startPolling(callId: String, isCaller: Boolean, otherName: String) {
        // Polling replaced by WebSocket events (EventsClient.onCallState)
        Log.d("CALL", "startPolling: replaced by WebSocket")
    }

    private fun stopPolling() {
        // No polling to stop
    }

    private fun startHeartbeat(callId: String) {
        if (heartbeatJob?.isActive == true && heartbeatCallId == callId) return
        stopHeartbeat()
        val token = _token.value ?: return
        heartbeatCallId = callId
        heartbeatJob = viewModelScope.launch {
            while (isActive && currentCallId == callId) {
                delay(10_000)
                if (!isActive || currentCallId != callId) break
                try {
                    val response = ApiClient.api.heartbeat("Bearer $token", callId)
                    if (response.isSuccessful) {
                        response.body()?.let {
                            onFcmCallUpdate(callId, it.state, it.endReason)
                        }
                    } else if (response.code() == 404 || response.code() == 409) {
                        val stateResponse = ApiClient.api.callState("Bearer $token", callId)
                        stateResponse.body()?.let {
                            onFcmCallUpdate(callId, it.state, it.endReason)
                        }
                    }
                } catch (e: Exception) {
                    Log.w("CALL", "Heartbeat failed for $callId", e)
                }
            }
        }
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        heartbeatCallId = null
    }

}