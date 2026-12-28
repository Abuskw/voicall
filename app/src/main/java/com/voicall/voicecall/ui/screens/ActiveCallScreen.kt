package com.voicall.voicecall.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voicall.voicecall.CallViewModel
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material3.RadioButton

@Composable
fun ActiveCallScreen(
    otherName: String,
    otherPhotoUrl: String? = null,
    onEnd: () -> Unit,
) {
    val connected by CallViewModel.connected.collectAsState()
    val connectionStatus by CallViewModel.connectionStatus.collectAsState()
    var elapsed by remember { mutableStateOf(0) }
    LaunchedEffect(connected) {
        if (!connected) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(1000)
            elapsed++
        }
    }

    var muted by remember { mutableStateOf(false) }
    var showAudioRoutes by remember { mutableStateOf(false) }
    val audioRoute by CallViewModel.audioRoute.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current

    DisposableEffect(audioRoute) {
        val powerManager = ctx.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
        val wakeLock = if (powerManager != null && powerManager.isWakeLockLevelSupported(android.os.PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            powerManager.newWakeLock(android.os.PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "Voicall:InCallProximity")
        } else null

        if (audioRoute == CallViewModel.AudioRoute.EARPIECE) {
            try {
                wakeLock?.acquire(10 * 60 * 1000L)
            } catch (_: Exception) {}
        }

        onDispose {
            try {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            } catch (_: Exception) {}
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.55f))

            Surface(
                shape = CircleShape,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp,
            ) {
                Avatar(name = otherName, photoUrl = otherPhotoUrl, size = 164.dp)
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = otherName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            val statusText = when (connectionStatus) {
                CallViewModel.AudioConnectionStatus.CONNECTING -> "Connecting audio…"
                CallViewModel.AudioConnectionStatus.CONNECTED -> formatElapsed(elapsed)
                CallViewModel.AudioConnectionStatus.RECONNECTING ->
                    "Connection lost — reconnecting…"
                CallViewModel.AudioConnectionStatus.FAILED ->
                    "Couldn't connect audio. End the call and try again."
            }
            val statusColor = when (connectionStatus) {
                CallViewModel.AudioConnectionStatus.CONNECTED ->
                    MaterialTheme.colorScheme.onSecondaryContainer
                CallViewModel.AudioConnectionStatus.FAILED ->
                    MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val statusContainer = when (connectionStatus) {
                CallViewModel.AudioConnectionStatus.CONNECTED ->
                    MaterialTheme.colorScheme.secondaryContainer
                CallViewModel.AudioConnectionStatus.FAILED ->
                    MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            Surface(shape = CircleShape, color = statusContainer) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (connectionStatus == CallViewModel.AudioConnectionStatus.CONNECTING ||
                        connectionStatus == CallViewModel.AudioConnectionStatus.RECONNECTING
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = statusColor,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.weight(0.75f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally),
            ) {
                CallControl(
                    selected = muted,
                    label = if (muted) "Unmute" else "Mute",
                    icon = if (muted) Icons.Default.MicOff else Icons.Default.Mic,
                    onClick = {
                        com.voicall.voicecall.util.CallFeedback.vibrateClick(ctx)
                        muted = !muted
                        CallViewModel.toggleMute(muted)
                    },
                )
                CallControl(
                    selected = audioRoute == CallViewModel.AudioRoute.SPEAKER,
                    label = "Speaker",
                    icon = if (audioRoute == CallViewModel.AudioRoute.SPEAKER)
                        Icons.Default.VolumeUp
                    else
                        Icons.Default.VolumeOff,
                    onClick = {
                        com.voicall.voicecall.util.CallFeedback.vibrateClick(ctx)
                        CallViewModel.toggleSpeaker(
                            audioRoute != CallViewModel.AudioRoute.SPEAKER,
                        )
                    },
                )
                CallControl(
                    selected = audioRoute == CallViewModel.AudioRoute.BLUETOOTH,
                    label = when (audioRoute) {
                        CallViewModel.AudioRoute.EARPIECE -> "Earpiece"
                        CallViewModel.AudioRoute.SPEAKER -> "Speaker"
                        CallViewModel.AudioRoute.BLUETOOTH -> "Bluetooth"
                    },
                    icon = when (audioRoute) {
                        CallViewModel.AudioRoute.EARPIECE -> Icons.Default.Headset
                        CallViewModel.AudioRoute.SPEAKER -> Icons.Default.VolumeUp
                        CallViewModel.AudioRoute.BLUETOOTH -> Icons.Default.BluetoothAudio
                    },
                    onClick = {
                        com.voicall.voicecall.util.CallFeedback.vibrateClick(ctx)
                        showAudioRoutes = true
                    },
                )
            }

            Spacer(Modifier.height(40.dp))
            FloatingActionButton(
                onClick = onEnd,
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = Color.White,
            ) {
                Icon(
                    imageVector = Icons.Default.CallEnd,
                    contentDescription = "End call",
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "End call",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(40.dp))
        }
    }

    if (showAudioRoutes) {
        AlertDialog(
            onDismissRequest = { showAudioRoutes = false },
            title = { Text("Audio route") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        CallViewModel.AudioRoute.EARPIECE to "Phone / Earpiece",
                        CallViewModel.AudioRoute.SPEAKER to "Speaker",
                        CallViewModel.AudioRoute.BLUETOOTH to "Bluetooth",
                    ).forEach { (route, label) ->
                        TextButton(
                            onClick = {
                                CallViewModel.setAudioRoute(route)
                                showAudioRoutes = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (route == CallViewModel.AudioRoute.BLUETOOTH)
                                        Icons.Default.BluetoothAudio
                                    else if (route == CallViewModel.AudioRoute.SPEAKER)
                                        Icons.Default.VolumeUp
                                    else
                                        Icons.Default.Headset,
                                    contentDescription = null,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(label)
                                Spacer(Modifier.weight(1f))
                                RadioButton(
                                    selected = audioRoute == route,
                                    onClick = {
                                        CallViewModel.setAudioRoute(route)
                                        showAudioRoutes = false
                                    },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAudioRoutes = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CallControl(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(
            onClick = onClick,
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (selected)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (selected)
                    MaterialTheme.colorScheme.onPrimary
                else
                    MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatElapsed(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)

}