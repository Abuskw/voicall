package com.voicall.voicecall.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.BlockedUser
import com.voicall.voicecall.data.AppCache
import com.voicall.voicecall.data.TokenStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { TokenStore(ctx.applicationContext) }
    val scope = rememberCoroutineScope()

    var blocked by remember { mutableStateOf(AppCache.blockedUsers) }
    var loading by remember { mutableStateOf(!AppCache.blockedLoaded) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    suspend fun load(force: Boolean = false) {
        if (!force && AppCache.blockedIsFresh()) {
            blocked = AppCache.blockedUsers
            loading = false
            return
        }
        val jwt = store.read()
        if (jwt == null) {
            loading = false
            return
        }
        refreshing = true
        try {
            val res = ApiClient.api.listBlocked("Bearer $jwt")
            if (res.isSuccessful) {
                blocked = res.body().orEmpty()
                AppCache.blockedUsers = blocked
                AppCache.markBlockedLoaded()
                error = null
            } else {
                error = "Unable to load blocked users (${res.code()})"
            }
        } catch (e: Exception) {
            error = "Network error: ${e.message}"
        } finally {
            refreshing = false
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (AppCache.blockedIsFresh()) {
            blocked = AppCache.blockedUsers
            loading = false
            return@LaunchedEffect
        }
        val jwt = store.read()
        if (jwt == null) {
            loading = false
            return@LaunchedEffect
        }
        scope.launch { load() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Blocked users") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { pad ->
        Box(
            modifier = Modifier.fillMaxSize().padding(pad),
        ) {
            when {
                loading || refreshing -> SkeletonList(modifier = Modifier.fillMaxSize(), rows = 5)
                error != null -> Text(
                    error!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(24.dp),
                )
                blocked.isEmpty() -> Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "No blocked users",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "People you block won't be able to call you.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> LazyColumn {
                    items(blocked, key = { it.id }) { u ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(name = u.name, size = 48.dp)
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(u.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    u.phone,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        val jwt = store.read() ?: return@launch
                                        try {
                                            ApiClient.api.unblockUser("Bearer $jwt", u.id)
                                            blocked = blocked.filter { it.id != u.id }
                                            AppCache.blockedUsers = blocked
                                            AppCache.invalidatePeople()
                                        } catch (_: Exception) { }
                                    }
                                },
                            ) { Text("Unblock") }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(start = 80.dp),
                        )
                    }
                }
            }
        }
    }
}