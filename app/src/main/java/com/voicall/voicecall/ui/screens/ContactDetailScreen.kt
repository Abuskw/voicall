package com.voicall.voicecall.ui.screens

import android.widget.Toast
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
import com.voicall.voicecall.data.ErrorMapper
import com.voicall.voicecall.data.ReportBody
import com.voicall.voicecall.data.TokenStore
import com.voicall.voicecall.ui.ads.NativeAdCard
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactDetailScreen(
    userId: String,
    userName: String,
    photoUrl: String? = null,
    onBack: () -> Unit,
    onCall: () -> Unit,
) {
    val ctx = LocalContext.current
    val store = remember { TokenStore(ctx.applicationContext) }
    val scope = rememberCoroutineScope()

    var showBlockConfirm by remember { mutableStateOf(false) }
    var showReportConfirm by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Contact") },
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
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Avatar(name = userName, photoUrl = photoUrl, size = 96.dp, expandable = true)
            Spacer(Modifier.height(16.dp))
            Text(
                text = userName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(32.dp))

            Button(
                onClick = onCall,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Call")
            }
            Spacer(Modifier.height(16.dp))

            OutlinedButton(
                onClick = { showBlockConfirm = true },
                enabled = !working,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Text("Block user")
            }
            Spacer(Modifier.height(8.dp))

            TextButton(
                onClick = { showReportConfirm = true },
                enabled = !working,
            ) {
                Text("Report user")
            }
            Spacer(Modifier.height(32.dp))
            NativeAdCard(modifier = Modifier.fillMaxWidth())
        }
    }

    if (showBlockConfirm) {
        AlertDialog(
            onDismissRequest = { showBlockConfirm = false },
            title = { Text("Block $userName?") },
            text = { Text("They won't be able to call you, and you won't see them in People.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBlockConfirm = false
                        working = true
                        scope.launch {
                            val jwt = store.read()
                            if (jwt != null) {
                                try {
                                    val res = ApiClient.api.blockUser("Bearer $jwt", userId)
                                    if (res.isSuccessful) {
                                        Toast.makeText(ctx, "Blocked $userName", Toast.LENGTH_SHORT).show()
                                        onBack()
                                    } else {
                                        Toast.makeText(ctx, ErrorMapper.fromResponse(res), Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    Toast.makeText(ctx, ErrorMapper.fromException(e), Toast.LENGTH_SHORT).show()
                                }
                            }
                            working = false
                        }
                    },
                ) { Text("Block", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showReportConfirm) {
        AlertDialog(
            onDismissRequest = { showReportConfirm = false },
            title = { Text("Report $userName?") },
            text = { Text("Tell us what's wrong. We'll review and take action.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReportConfirm = false
                        working = true
                        scope.launch {
                            val jwt = store.read()
                            if (jwt != null) {
                                try {
                                    val res = ApiClient.api.reportUser(
                                        "Bearer $jwt",
                                        userId,
                                        ReportBody("unspecified"),
                                    )
                                    if (res.isSuccessful) {
                                        Toast.makeText(ctx, "Reported", Toast.LENGTH_SHORT).show()
                                        onBack()
                                    } else {
                                        Toast.makeText(ctx, ErrorMapper.fromResponse(res), Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    Toast.makeText(ctx, ErrorMapper.fromException(e), Toast.LENGTH_SHORT).show()
                                }
                            }
                            working = false
                        }
                    },
                ) { Text("Report") }
            },
            dismissButton = {
                TextButton(onClick = { showReportConfirm = false }) { Text("Cancel") }
            },
        )
    }
}