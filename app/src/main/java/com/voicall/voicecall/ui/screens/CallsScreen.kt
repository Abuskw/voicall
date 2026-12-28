package com.voicall.voicecall.ui.screens
import com.voicall.voicecall.ui.ads.NativeAdCard
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import android.content.Context
import com.voicall.voicecall.data.PersistentCache
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.AppCache
import com.voicall.voicecall.data.HistoryItem
import com.voicall.voicecall.data.TokenStore
import java.time.LocalDate
import java.time.OffsetDateTime
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch

class CallsViewModel : ViewModel() {
    val calls: List<HistoryItem> get() = AppCache.calls
    val loading: Boolean get() = !AppCache.callsLoaded

    var error by mutableStateOf<String?>(null)
    var refreshing by mutableStateOf(false)

    fun refresh(context: Context, token: String, force: Boolean = false) {
        if (!force && AppCache.callsIsFresh()) return

        viewModelScope.launch {
            error = null
            refreshing = true
            try {
                val res = ApiClient.api.callHistory("Bearer $token")
                if (!res.isSuccessful) {
                    error = "Unable to load calls (${res.code()})"
                    return@launch
                }
                AppCache.calls = res.body().orEmpty()
                AppCache.markCallsLoaded()
                AppCache.recentRecipientIds = AppCache.calls
                    .map { it.otherId }
                    .distinct()
                    .take(8)
                PersistentCache.save(context)
            } catch (e: Exception) {
                error = "Network error: ${e.message}"
            } finally {
                refreshing = false
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsScreen(
    modifier: Modifier = Modifier,
    onCall: (calleeUserId: String, calleeName: String, calleePhotoUrl: String?) -> Unit,
    vm: CallsViewModel = viewModel(),
) {
    val ctx = LocalContext.current
    val store = remember { TokenStore(ctx.applicationContext) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var filter by rememberSaveable { mutableStateOf("All") }

    LaunchedEffect(Unit) {
        com.voicall.voicecall.data.CrashLogger.screen("Calls")
        val t = store.read()
        if (t != null) vm.refresh(ctx.applicationContext, t)
    }

    LaunchedEffect(vm.calls) {
        val missedIds = vm.calls.filter { it.state == "missed" }.map { it.id }.toSet()
        if (missedIds.isNotEmpty() && !AppCache.viewedMissedCallIds.containsAll(missedIds)) {
            AppCache.viewedMissedCallIds = AppCache.viewedMissedCallIds + missedIds
            scope.launch {
                PersistentCache.save(ctx.applicationContext)
            }
        }
    }

    val filteredCalls = remember(vm.calls, filter) {
        when (filter) {
            "Missed" -> vm.calls.filter { !it.isOutgoing && (it.state == "missed" || it.state == "unanswered" || it.state == "failed") }
            "Outgoing" -> vm.calls.filter { it.isOutgoing }
            "Incoming" -> vm.calls.filter { !it.isOutgoing && it.state != "missed" && it.state != "unanswered" && it.state != "failed" }
            else -> vm.calls
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            "Calls",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("All", "Missed", "Incoming", "Outgoing").forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text(option) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        when {
            vm.error != null && vm.calls.isEmpty() -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(vm.error!!, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = {
                    scope.launch {
                        store.read()?.let { vm.refresh(ctx.applicationContext, it, force = true) }
                    }
                }) { Text("Retry") }
            }
            vm.loading && !vm.refreshing -> SkeletonList()
            filteredCalls.isEmpty() -> EmptyState(
                icon = Icons.Default.Call,
                title = if (filter == "All") "No calls yet" else "No $filter calls",
                subtitle = if (filter == "All") "Go to People to start calling someone." else "Try another filter.",
            )
            else -> {
                val groups = linkedMapOf<String, MutableList<HistoryItem>>()
                filteredCalls.forEach { call ->
                    val label = callHistoryLabel(call.startedAt)
                    groups.getOrPut(label) { mutableListOf() }.add(call)
                }
                PullToRefreshBox(
                    isRefreshing = vm.refreshing,
                    onRefresh = {
                        scope.launch {
                            store.read()?.let { vm.refresh(ctx.applicationContext, it, force = true) }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        var callsRendered = 0
                        groups.forEach { (label, calls) ->
                            item(key = "header_$label") {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                                )
                            }
                            val callOffset = callsRendered
                            callsRendered += calls.size
                            itemsIndexed(calls, key = { _, c -> c.id }) { index, c ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val isMissedIncoming = !c.isOutgoing && (c.state == "missed" || c.state == "unanswered" || c.state == "failed")
                                    val isUnansweredOutgoing = c.isOutgoing && (c.state == "missed" || c.state == "declined" || c.state == "cancelled" || c.state == "unanswered" || c.state == "failed" || c.durationSeconds == 0)
                                    val prefix = when {
                                        isMissedIncoming -> "↙ Missed"
                                        isUnansweredOutgoing -> "↗ Unanswered"
                                        c.isOutgoing -> "↗ Outgoing"
                                        else -> "↙ Incoming"
                                    }
                                    Text(
                                        "${c.otherName} — $prefix",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isMissedIncoming || isUnansweredOutgoing)
                                            MaterialTheme.colorScheme.error
                                        else
                                            MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        c.startedAt.take(16).replace("T", " "),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    if (c.durationSeconds > 0) {
                                        Text(
                                            formatDuration(c.durationSeconds),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Button(onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCall(c.otherId, c.otherName, c.otherPhotoUrl)
                                }) {
                                    Text("Call")
                                }
                            }
                                }
                                if ((callOffset + index + 1) % 4 == 0) {
                                    Spacer(Modifier.height(4.dp))
                                    NativeAdCard(modifier = Modifier.padding(vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDuration(seconds: Int): String {
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60
    return if (minutes > 0) "${minutes}m ${remainingSeconds}s"
    else "${remainingSeconds}s"
}

private fun callHistoryLabel(timestamp: String): String {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
        val date = try {
            OffsetDateTime.parse(timestamp).toLocalDate()
        } catch (_: Exception) {
            try { LocalDate.parse(timestamp.take(10)) } catch (_: Exception) { null }
        } ?: return "Earlier"

        val today = LocalDate.now()
        return when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> date.toString()
        }
    } else {
        return try {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            val date = sdf.parse(timestamp.take(10)) ?: return "Earlier"
            val cal = java.util.Calendar.getInstance()
            val todayStr = sdf.format(cal.time)
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
            val yesterdayStr = sdf.format(cal.time)
            val dateStr = sdf.format(date)
            when (dateStr) {
                todayStr -> "Today"
                yesterdayStr -> "Yesterday"
                else -> dateStr
            }
        } catch (_: Exception) {
            "Earlier"
        }
    }
}