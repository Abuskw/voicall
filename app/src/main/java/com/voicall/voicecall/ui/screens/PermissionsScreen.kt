package com.voicall.voicecall.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

@Composable
fun PermissionsScreen(onAllGranted: () -> Unit) {
    val ctx = LocalContext.current

    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= 33)
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED
            else true
        )
    }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    var contactsGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
    }

    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        contactsGranted = granted
    }

    LaunchedEffect(notifGranted, micGranted) {
        if (notifGranted && micGranted) {
            // do not auto-navigate; let user see the green checkmarks, then they tap Continue
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text("A few permissions", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Voicall needs these to ring and to let you talk. We don't use them for anything else.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))

        PermissionRow(
            title = "Notifications",
            subtitle = "So your phone rings when someone calls — even when the app is closed.",
            granted = notifGranted,
            required = true,
            onRequest = {
                if (Build.VERSION.SDK_INT >= 33) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    notifGranted = true
                }
            },
        )

        PermissionRow(
            title = "Microphone",
            subtitle = "So you can talk on calls.",
            granted = micGranted,
            required = true,
            onRequest = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
        )

        PermissionRow(
            title = "Contacts",
            subtitle = "To find friends already on Voicall. Optional.",
            granted = contactsGranted,
            required = false,
            onRequest = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
        )

        Spacer(Modifier.height(16.dp))

        TextButton(
            onClick = {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                ctx.startActivity(intent)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Battery settings (Tecno/Infinix/itel/Redmi)")
        }
        Text(
            "On some phones, you must allow Voicall to run in the background, or calls won't ring.",
            style = MaterialTheme.typography.bodySmall,
        )

        Spacer(Modifier.height(32.dp))

        Button(
            onClick = onAllGranted,
            enabled = notifGranted && micGranted,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text("Continue")
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    required: Boolean,
    onRequest: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (granted) "Granted" else if (required) "Required" else "Optional",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (granted) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
            if (!granted) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onRequest) {
                    Text(if (required) "Allow" else "Allow (optional)")
                }
            }
        }
    }
}