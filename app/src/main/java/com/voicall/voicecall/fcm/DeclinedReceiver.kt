package com.voicall.voicecall.fcm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DeclinedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra("callId").orEmpty()
        Log.d("CALL", "Declined callId=$callId")
        NotificationHelper.cancel(context, callId)

        if (callId.isBlank()) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val token = TokenStore(context.applicationContext).read()
                if (!token.isNullOrBlank()) {
                    ApiClient.api.decline("Bearer $token", callId)
                }
            } catch (e: Exception) {
                Log.e("CALL", "Failed to decline call", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}