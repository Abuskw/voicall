package com.voicall.voicecall.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.AppCache
import com.voicall.voicecall.data.ErrorMapper
import com.voicall.voicecall.data.PersistentCache
import com.voicall.voicecall.data.ReportBody
import com.voicall.voicecall.data.TokenStore

data class ContactMenuState(
    val userId: String,
    val name: String,
    val phone: String,
    val photoUrl: String?,
)

@Composable
fun ContactMenuOverlay(
    menu: ContactMenuState,
    onDismiss: () -> Unit,
    onCall: () -> Unit,
) {
    val ctx = LocalContext.current
    val store = remember { TokenStore(ctx.applicationContext) }
    val scope = rememberCoroutineScope()

    var showBlockConfirm by remember { mutableStateOf(false) }
    var showReportConfirm by remember { mutableStateOf(false) }

    // Scrim — covers entire screen, click dismisses
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Menu card — centered
        Surface(
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 16.dp,
            tonalElevation = 0.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.width(280.dp),
        ) {
            Column {
                // Contact header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(name = menu.name, photoUrl = menu.photoUrl, size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            menu.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            menu.phone,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                MenuCardItem(
                    icon = Icons.Default.Call,
                    label = "Call",
                    onClick = {
                        onDismiss()
                        onCall()
                    },
                )
                val isFav = menu.userId in AppCache.favoriteIds
                MenuCardItem(
                    icon = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                    label = if (isFav) "Remove from favorites" else "Add to favorites",
                    onClick = {
                        val newFavs = if (isFav) AppCache.favoriteIds - menu.userId else AppCache.favoriteIds + menu.userId
                        AppCache.favoriteIds = newFavs
                        scope.launch {
                            PersistentCache.save(ctx.applicationContext)
                        }
                        onDismiss()
                    },
                )
                MenuCardItem(
                    icon = Icons.Default.ContentCopy,
                    label = "Copy number",
                    onClick = {
                        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("phone", menu.phone))
                        Toast.makeText(ctx, "Number copied", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                MenuCardItem(
                    icon = Icons.Default.Block,
                    label = "Block",
                    danger = true,
                    onClick = { showBlockConfirm = true },
                )
                MenuCardItem(
                    icon = Icons.Default.Flag,
                    label = "Report",
                    danger = true,
                    onClick = { showReportConfirm = true },
                )
            }
        }
    }

    if (showBlockConfirm) {
        AlertDialog(
            onDismissRequest = { showBlockConfirm = false },
            title = { Text("Block ${menu.name}?") },
            text = { Text("They won't be able to call you and won't appear in People.") },
            confirmButton = {
                TextButton(onClick = {
                    showBlockConfirm = false
                    scope.launch {
                        val jwt = store.read() ?: return@launch
                        try {
                            val res = ApiClient.api.blockUser("Bearer $jwt", menu.userId)
                            if (res.isSuccessful) {
                                AppCache.matchedUsers =
                                    AppCache.matchedUsers.filter { it.id != menu.userId }
                                AppCache.invalidatePeople()
                                AppCache.invalidateBlocked()
                                Toast.makeText(ctx, "Blocked ${menu.name}", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(ctx, ErrorMapper.fromResponse(res), Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(ctx, ErrorMapper.fromException(e), Toast.LENGTH_SHORT).show()
                        }
                    }
                    onDismiss()
                }) { Text("Block", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showReportConfirm) {
        AlertDialog(
            onDismissRequest = { showReportConfirm = false },
            title = { Text("Report ${menu.name}?") },
            text = { Text("Tell us what's wrong. We'll review and take action.") },
            confirmButton = {
                TextButton(onClick = {
                    showReportConfirm = false
                    scope.launch {
                        val jwt = store.read() ?: return@launch
                        try {
                            val res = ApiClient.api.reportUser(
                                "Bearer $jwt",
                                menu.userId,
                                ReportBody("unspecified"),
                            )
                            if (res.isSuccessful) {
                                Toast.makeText(ctx, "Reported", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(ctx, ErrorMapper.fromResponse(res), Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(ctx, ErrorMapper.fromException(e), Toast.LENGTH_SHORT).show()
                        }
                    }
                    onDismiss()
                }) { Text("Report") }
            },
            dismissButton = {
                TextButton(onClick = { showReportConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun MenuCardItem(
    icon: ImageVector,
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (danger) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (danger) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurface,
        )
    }
}