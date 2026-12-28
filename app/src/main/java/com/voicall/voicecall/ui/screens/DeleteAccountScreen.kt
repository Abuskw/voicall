package com.voicall.voicecall.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.TokenStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteAccountScreen(
    onBack: () -> Unit,
    onDeleted: () -> Unit,
) {
    val ctx = LocalContext.current
    val store = remember { TokenStore(ctx.applicationContext) }
    val scope = rememberCoroutineScope()

    var showConfirm by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Delete account") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(24.dp),
        ) {
            Text(
                "This will permanently delete your Voicall account.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "What happens:",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            BulletList(
                listOf(
                    "Your name is removed from call history",
                    "Your phone number is unlinked",
                    "You won't receive calls anymore",
                    "You can sign up again with a new number",
                ),
            )

            Spacer(Modifier.height(32.dp))

            Button(
                onClick = { showConfirm = true },
                enabled = !working,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                if (working) CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onError,
                ) else Text("Delete my account")
            }

            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Text(error!!, color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Delete account?") },
            text = { Text("This can't be undone. You'll be logged out immediately.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirm = false
                        working = true
                        error = null
                        scope.launch {
                            val jwt = store.read()
                            if (jwt == null) {
                                error = "Not logged in"
                                working = false
                                return@launch
                            }
                            try {
                                val res = ApiClient.api.deleteAccount("Bearer $jwt")
                                if (res.isSuccessful) {
                                    store.clear()
                                    onDeleted()
                                } else {
                                    error = "Failed (${res.code()})"
                                }
                            } catch (e: Exception) {
                                error = "Network error: ${e.message}"
                            } finally {
                                working = false
                            }
                        }
                    },
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun BulletList(items: List<String>) {
    Column {
        items.forEach {
            Row {
                Text("• ", style = MaterialTheme.typography.bodyMedium)
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}