package com.voicall.voicecall.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.AppCache
import com.voicall.voicecall.data.TokenStore
import com.voicall.voicecall.data.ThemePreferences
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onLogout: () -> Unit,
    onEditProfile: () -> Unit,
    onBlocked: () -> Unit,
    onDeleteAccount: () -> Unit,
    onDataUsage: () -> Unit,
    onBatteryGuide: () -> Unit,
    onTerms: () -> Unit,
) {
    val ctx = LocalContext.current
    val store = remember { TokenStore(ctx.applicationContext) }
    val scope = rememberCoroutineScope()
    val darkTheme by ThemePreferences.darkTheme.collectAsState()

    val name = AppCache.profileName
    val phone = AppCache.profilePhone
    val photoUrl = AppCache.profilePhotoUrl
    val loading = !AppCache.profileLoaded

    var showEmergencyDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        com.voicall.voicecall.data.CrashLogger.screen("Settings")
        if (AppCache.profileIsFresh()) return@LaunchedEffect
        val jwt = store.read() ?: return@LaunchedEffect
        try {
            val res = ApiClient.api.getMe("Bearer $jwt")
            val body = res.body()
            if (res.isSuccessful && body != null) {
                AppCache.profileName = body.user.name
                AppCache.profilePhone = body.user.phone
                AppCache.profilePhotoUrl = body.user.photoUrl
                AppCache.markProfileLoaded()
            }
        } catch (_: Exception) { }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        Surface(
            shape = MaterialTheme.shapes.large,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Avatar(
                        name = name ?: "?",
                        photoUrl = photoUrl,
                        size = 112.dp,
                        expandable = true,
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                text = name ?: "Unknown",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = phone ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onEditProfile,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Edit profile")
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection("Appearance") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Dark theme",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Use a dark appearance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = darkTheme,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            ThemePreferences.setDarkTheme(ctx.applicationContext, enabled)
                        }
                    },
                )
            }
        }
        SettingsSection("Notifications") {
            SettingsItem("Ringtone & vibration") {
                SettingsActions.openNotificationSettings(ctx)
            }
        }
        SettingsSection("Data") {
            SettingsItem("Data usage") { onDataUsage() }
        }
        SettingsSection("Battery") {
            SettingsItem("Battery optimization guide") { onBatteryGuide() }
        }
        SettingsSection("Privacy") {
            SettingsItem(label = "Blocked users", onClick = onBlocked)
        }
        SettingsSection("Info") {
            SettingsItem("Terms & privacy") { onTerms() }
            SettingsItem("Not for emergency calls") {
                showEmergencyDialog = true
            }
        }
        SettingsSection("Account") {
            SettingsItem(
                label = "Delete account",
                danger = true,
                onClick = onDeleteAccount,
            )
            SettingsItem("Log out", onClick = onLogout)

        }

        Spacer(Modifier.height(32.dp))
    }

    if (showEmergencyDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyDialog = false },
            title = { Text("Emergency calls") },
            text = {
                Text(
                    "Voicall is not a replacement for your phone's dialer.\n\nFor emergency help in Nigeria, dial 112. Voicall cannot connect you to emergency services."
                )
            },
            confirmButton = {
                TextButton(onClick = { showEmergencyDialog = false }) {
                    Text("OK")
                }
            },
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
    Surface(
        shape = MaterialTheme.shapes.medium,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun SettingsItem(
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        color = if (danger) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
    )
}