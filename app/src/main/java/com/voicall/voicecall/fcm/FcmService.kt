package com.voicall.voicecall.fcm

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.voicall.voicecall.CallViewModel
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.AuthState
import com.voicall.voicecall.data.DeviceBody
import com.voicall.voicecall.data.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.voicall.voicecall.data.CrashLogger
class FcmService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        Log.d("FCM", "New token: $token")
        CoroutineScope(Dispatchers.IO).launch {
            val store = TokenStore(applicationContext)
            val jwt = store.read()
            val previousFcmToken = store.readFcmToken()
            if (
                jwt.isNullOrBlank() ||
                previousFcmToken.isNullOrBlank() ||
                previousFcmToken == token
            ) {
                return@launch
            }

            try {
                val response = ApiClient.api.registerDevice(
                    "Bearer $jwt",
                    DeviceBody(
                        fcmToken = token,
                        previousFcmToken = previousFcmToken,
                    ),
                )
                val body = response.body()
                if (body?.loggedOut == true || response.code() == 401) {
                    handleSessionReplaced()
                } else if (
                    response.isSuccessful &&
                    body?.ok == true &&
                    store.read() == jwt
                ) {
                    store.saveFcmToken(token)
                } else if (!response.isSuccessful) {
                    Log.w("FCM", "Token refresh registration failed: HTTP ${response.code()}")
                }
            } catch (e: Exception) {
                Log.e("FCM", "Failed to register refreshed FCM token", e)
            }
        }
    }
    override fun onMessageReceived(message: RemoteMessage) {
        Log.d("FCM", "Data: ${message.data}")
        val data = message.data
        CrashLogger.log("FCM: type=${data["type"]}")

        when (data["type"]) {
            "incoming_call" -> handleIncomingCall(data)
            "call_update" -> handleCallUpdate(data)
            "incoming_cancel" -> handleIncomingCancel(data)
            "session_replaced" -> handleSessionReplaced()
            else -> {
                val title = message.notification?.title ?: data["title"] ?: "Voicall"
                val body = message.notification?.body ?: data["body"] ?: "New message"
                NotificationHelper.showBasic(this, title, body)
            }
        }
    }

    private fun handleIncomingCall(data: Map<String, String>) {
        val callId = data["callId"].orEmpty()
        val callerName = data["callerName"] ?: "Unknown"
        val callerPhotoUrl = data["callerPhotoUrl"]?.takeIf { it.isNotBlank() }

        CrashLogger.log("FCM incoming_call: $callId from $callerName")

        val expiresAt = data["expiresAt"]?.toLongOrNull() ?: 0L
        val now = System.currentTimeMillis()
        if (expiresAt > 0 && now > expiresAt) {
            CrashLogger.log("FCM incoming_call: EXPIRED, ignoring $callId")
            Log.d("FCM", "Ignoring expired incoming_call $callId")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            val store = TokenStore(applicationContext)
            val token = store.read()
            val userId = store.readUserId()
            if (
                token.isNullOrBlank() ||
                userId.isNullOrBlank() ||
                AuthState.loggedOut.value
            ) {
                NotificationHelper.cancel(this@FcmService, callId)
                return@launch
            }

            val response = try {
                ApiClient.api.callState("Bearer $token", callId)
            } catch (e: Exception) {
                Log.w("FCM", "Could not verify incoming call $callId", e)
                NotificationHelper.cancel(this@FcmService, callId)
                return@launch
            }
            val call = response.body()
            if (
                !response.isSuccessful ||
                call == null ||
                !isLiveIncomingCall(
                    call.state,
                    call.calleeId,
                    userId,
                    expiresAt,
                    System.currentTimeMillis(),
                ) ||
                AuthState.loggedOut.value ||
                store.read() != token
            ) {
                Log.d("FCM", "Ignoring inactive incoming_call $callId")
                NotificationHelper.cancel(this@FcmService, callId)
                return@launch
            }

            try {
                NotificationHelper.showIncomingCall(
                    this@FcmService,
                    callId,
                    callerName,
                    callerPhotoUrl,
                )
            } catch (e: SecurityException) {
                Log.e("FCM", "Missing notification permission to show incoming call", e)
            }
        }
    }

    private fun handleCallUpdate(data: Map<String, String>) {
        val callId = data["callId"].orEmpty()
        val newState = data["state"].orEmpty()
        Log.d("FCM", "Call update: $callId -> $newState")

        if (newState in listOf("ended", "declined", "missed", "cancelled")) {
            NotificationHelper.cancel(this, callId)
        }

        CallViewModel.onFcmCallUpdate(
            callId,
            newState,
            data["reason"],
        )
    }

    private fun handleIncomingCancel(data: Map<String, String>) {
        val callId = data["callId"].orEmpty()
        Log.d("FCM", "Incoming call cancelled: $callId")
        NotificationHelper.cancel(this, callId)
    }

    private fun handleSessionReplaced() {
        CrashLogger.log("FCM: session_replaced — logging out")
        Log.d("FCM", "Session replaced — logging out")
        com.voicall.voicecall.data.EventsClient.disconnect()
        AuthState.logout()
        try {
            CallViewModel.endCall()
        } catch (_: Exception) { }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                TokenStore(applicationContext).clear()
                Log.d("FCM", "DataStore cleared after session_replaced")
            } catch (e: Exception) {
                Log.e("FCM", "Clear DataStore failed", e)
            }
        }
    }
}