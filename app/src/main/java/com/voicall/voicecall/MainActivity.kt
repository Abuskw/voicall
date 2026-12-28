package com.voicall.voicecall

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.voicall.voicecall.data.TokenStore
import com.voicall.voicecall.data.ThemePreferences
import com.voicall.voicecall.data.PersistentCache
import com.voicall.voicecall.ui.navigation.NavGraph
import com.voicall.voicecall.ui.screens.ActiveCallScreen
import com.voicall.voicecall.ui.screens.DialingScreen
import com.voicall.voicecall.ui.theme.VoicallTheme

import kotlinx.coroutines.delay


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val store = TokenStore(applicationContext)


        setContent {
            val darkTheme by ThemePreferences.darkTheme.collectAsState()
            LaunchedEffect(Unit) {
                ThemePreferences.load(applicationContext)
                PersistentCache.load(applicationContext)
            }
            VoicallTheme(darkTheme = darkTheme, dynamicColor = false) {
            Surface(modifier = Modifier.fillMaxSize()) {
                val callState by CallViewModel.state.collectAsState()

                LaunchedEffect(Unit) {
                    val jwt = store.read()
                    if (jwt != null) CallViewModel.setToken(jwt)
                }

                Log.d("NAV", "MainActivity render: callState=$callState")

                when (val s = callState) {
                    is CallState.StartingCall -> {
                        DialingScreen(
                            calleeName = s.calleeName,
                            calleePhotoUrl = s.calleePhotoUrl,
                            isStartingCall = true,
                        )
                    }
                    is CallState.Active -> {
                        LaunchedEffect(s.callId) {
                            CallViewModel.startRtc(this@MainActivity)
                        }
                        ActiveCallScreen(
                            otherName = s.otherName,
                            otherPhotoUrl = s.otherPhotoUrl,
                            onEnd = { CallViewModel.endCall() },
                        )
                    }
                    is CallState.OutgoingDialing -> {
                        LaunchedEffect(s.callId) {
                            CallViewModel.startRtc(this@MainActivity)
                        }
                        DialingScreen(
                            calleeName = s.calleeName,
                            calleePhotoUrl = s.calleePhotoUrl,
                            onCancel = { CallViewModel.cancelDialing() },
                        )
                    }
                    is CallState.Ended -> {
                        LaunchedEffect(s) {
                            delay(3000)
                            CallViewModel.resetToIdle()
                        }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val text = when (s.reason) {
                                "Declined" -> "Call declined"
                                "No answer" -> "No answer"
                                "Call ended" -> "Call ended"
                                else -> s.reason    // error message — display as-is
                            }
                            Text(
                                text,
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(24.dp),
                            )
                        }
                    }
                    else -> NavGraph()
                }
            }
            }
        }
    }
}