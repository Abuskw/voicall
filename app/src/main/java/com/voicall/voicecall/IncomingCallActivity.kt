package com.voicall.voicecall
import android.util.Log
import kotlinx.coroutines.awaitCancellation
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.voicall.voicecall.data.TokenStore
import com.voicall.voicecall.fcm.NotificationHelper
import com.voicall.voicecall.ui.screens.Avatar
import com.voicall.voicecall.data.ThemePreferences
import com.voicall.voicecall.ui.theme.VoicallTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd

class IncomingCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        com.voicall.voicecall.data.CrashLogger.screen("IncomingCall")
        super.onCreate(savedInstanceState)

        val callId = intent.getStringExtra("callId").orEmpty()
        val callerName = intent.getStringExtra("callerName") ?: "Unknown"
        val callerPhotoUrl = intent.getStringExtra("callerPhotoUrl")

        setContent {
            val darkTheme by ThemePreferences.darkTheme.collectAsState()
            LaunchedEffect(Unit) {
                ThemePreferences.load(applicationContext)
            }
            VoicallTheme(darkTheme = darkTheme, dynamicColor = false) {
            val ctx = LocalContext.current
            val store = remember { TokenStore(ctx.applicationContext) }
            val scope = rememberCoroutineScope()
            var loading by remember { mutableStateOf(false) }
            var accepting by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<String?>(null) }
            var tokenReady by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                val jwt = store.read()
                if (jwt != null) CallViewModel.setToken(jwt)
                tokenReady = true
            }

                LaunchedEffect(callId) {
                    val prev = com.voicall.voicecall.data.EventsClient.onCallState
                    com.voicall.voicecall.data.EventsClient.onCallState = { json ->
                        prev?.invoke(json)
                        val evCallId = json.optString("callId")
                        val state = json.optString("state")
                        if (evCallId == callId && state != "ringing" && !accepting) {
                            Log.d("CALL", "Socket says call state=$state → dismiss")
                            NotificationHelper.cancel(this@IncomingCallActivity, callId)
                            finish()
                        }
                    }
                    try {
                        kotlinx.coroutines.awaitCancellation()
                    } finally {
                        com.voicall.voicecall.data.EventsClient.onCallState = prev
                    }
                }

            IncomingCallScreen(
                callerName = callerName,
                callerPhotoUrl = callerPhotoUrl,
                loading = loading,
                error = error,
                onAccept = {
                    if (!tokenReady || accepting) return@IncomingCallScreen
                    accepting = true
                    loading = true
                    error = null
                    scope.launch {
                        NotificationHelper.cancel(this@IncomingCallActivity, callId)
                        val ok = CallViewModel.acceptIncomingAwait(callId, callerName, callerPhotoUrl)
                        if (ok) {
                            val mainIntent = Intent(this@IncomingCallActivity, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                            startActivity(mainIntent)
                            @Suppress("DEPRECATION")
                            overridePendingTransition(0, 0)
                            finish()
                        } else {
                            accepting = false
                            loading = false
                            val errMsg = CallViewModel.lastCallError.value
                                ?: "Couldn't accept. Try again."
                            error = errMsg

                            // Auto-dismiss only for terminal errors (call truly ended)
                            val isTerminal = errMsg.contains("ended", ignoreCase = true) ||
                                    errMsg.contains("expired", ignoreCase = true) ||
                                    errMsg.contains("not found", ignoreCase = true) ||
                                    errMsg.contains("no longer", ignoreCase = true)
                            if (isTerminal) {
                                Handler(Looper.getMainLooper()).postDelayed({ finish() }, 2000)
                            }
                            // Otherwise: buttons stay enabled so user can retry or tap Decline
                        }
                    }
                },
                onDecline = {
                    NotificationHelper.cancel(this@IncomingCallActivity, callId)
                    CallViewModel.declineIncoming(callId)
                    finish()
                },
            )
            }
        }
    }
}

@Composable
private fun IncomingCallScreen(
    callerName: String,
    callerPhotoUrl: String? = null,
    loading: Boolean,
    error: String?,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.7f))
            Surface(shape = CircleShape, tonalElevation = 8.dp, shadowElevation = 12.dp) {
                Avatar(name = callerName, photoUrl = callerPhotoUrl, size = 164.dp)
            }
            Spacer(Modifier.height(24.dp))
            Text("Incoming voice call", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                callerName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (loading) {
                Spacer(Modifier.height(16.dp))
                CircularProgressIndicator()
                Spacer(Modifier.height(8.dp))
                Text("Connecting call…")
            }
            if (error != null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(64.dp, Alignment.CenterHorizontally),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FloatingActionButton(
                        onClick = onDecline,
                        modifier = Modifier.size(72.dp),
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = androidx.compose.ui.graphics.Color.White,
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "Decline")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Decline")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FloatingActionButton(
                        onClick = onAccept,
                        modifier = Modifier.size(72.dp),
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.secondary,
                    ) {
                        Icon(Icons.Default.Call, contentDescription = if (error != null) "Retry" else "Accept")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(if (error != null) "Retry" else "Accept")
                }
            }
            Spacer(Modifier.height(48.dp))
        }
    }
}
