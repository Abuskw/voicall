package com.voicall.voicecall.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd

@Composable
fun DialingScreen(
    calleeName: String,
    calleePhotoUrl: String? = null,
    isStartingCall: Boolean = false,
    onCancel: (() -> Unit)? = null,
) {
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
            Spacer(Modifier.weight(0.7f))
            Surface(
                shape = CircleShape,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp,
            ) {
                Avatar(name = calleeName, photoUrl = calleePhotoUrl, size = 164.dp)
            }
            Spacer(Modifier.height(24.dp))
            Text(
                calleeName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Calling…",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isStartingCall) {
                        "Please wait. We'll let you know when they answer."
                    } else {
                        "Waiting for them to answer"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.weight(1f))
            if (!isStartingCall && onCancel != null) {
                FloatingActionButton(
                    onClick = onCancel,
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White,
                ) {
                    Icon(
                        Icons.Default.CallEnd,
                        contentDescription = "Cancel call",
                        modifier = Modifier.size(32.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("Cancel", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(48.dp))
        }
    }
}