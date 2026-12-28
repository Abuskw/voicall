package com.voicall.voicecall.data

import android.util.Log
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject
import com.voicall.voicecall.data.CrashLogger
object EventsClient {
    private var socket: Socket? = null
    private var currentToken: String? = null

    var onCallIncoming: ((JSONObject) -> Unit)? = null
    var onCallState: ((JSONObject) -> Unit)? = null
    var onCallSignal: ((JSONObject) -> Unit)? = null
    var onConnected: (() -> Unit)? = null

    fun connect(token: String, baseUrl: String) {
        if (socket?.connected() == true && currentToken == token) {
            Log.d("SOCKET", "Already connected")
            return
        }
        disconnect()
        currentToken = token

        val url = baseUrl.trimEnd('/')
        val options = IO.Options().apply {
            auth = mapOf("token" to "Bearer $token")
            transports = arrayOf("websocket")
            reconnection = true
            reconnectionDelay = 2000
            reconnectionDelayMax = 10000
            timeout = 10000
        }

        val s = IO.socket(url, options)

        s.on(Socket.EVENT_CONNECT) {
            Log.d("SOCKET", "Connected: ${s.id()}")
            CrashLogger.log("Socket connected: ${s.id()}")
            onConnected?.invoke()
        }

        s.on(Socket.EVENT_DISCONNECT) { args ->
            val reason = args.firstOrNull() as? String ?: "unknown"
            Log.d("SOCKET", "Disconnected: $reason")
            CrashLogger.log("Socket disconnected: $reason")
            if (reason == "io server disconnect") {
                AuthState.logout()
            }
        }

        s.on(Socket.EVENT_CONNECT_ERROR) { args ->
            Log.e("SOCKET", "Connect error: ${args.firstOrNull()}")
            CrashLogger.nonFatal(Exception("Socket connect error: ${args.firstOrNull()}"), "EventsClient")
        }

        s.on("call:incoming") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            Log.d("SOCKET", "call:incoming: $data")
            onCallIncoming?.invoke(data)
        }

        s.on("call:state") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            Log.d("SOCKET", "call:state: $data")
            onCallState?.invoke(data)
        }

        s.on("call:signal") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            Log.d("SOCKET", "call:signal: type=${data.optString("type")}")
            onCallSignal?.invoke(data)
        }

        s.on("session:replaced") {
            Log.d("SOCKET", "session:replaced event received")
            AuthState.logout()
        }

        s.connect()
        socket = s
    }

    fun disconnect() {
        socket?.disconnect()
        socket?.off()
        socket = null
        currentToken = null
        Log.d("SOCKET", "Client disconnected")
    }

    fun isConnected(): Boolean = socket?.connected() == true
}