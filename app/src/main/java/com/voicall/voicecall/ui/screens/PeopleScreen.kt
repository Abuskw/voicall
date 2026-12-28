package com.voicall.voicecall.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.AppCache
import com.voicall.voicecall.data.ContactsHelper
import com.voicall.voicecall.data.LocalContact
import com.voicall.voicecall.data.MatchContactsBody
import com.voicall.voicecall.data.PersistentCache
import com.voicall.voicecall.data.TokenStore
import com.voicall.voicecall.data.UserSummary
import com.voicall.voicecall.ui.ads.NativeAdCard

class PeopleViewModel : ViewModel() {
    val matched: List<UserSummary> get() = AppCache.matchedUsers
    val unmatched: List<LocalContact> get() = AppCache.unmatchedContacts
    val loading: Boolean get() = !AppCache.matchedLoaded

    var error by mutableStateOf<String?>(null)
    var needsPermission by mutableStateOf(false)
    var refreshing by mutableStateOf(false)

    fun refresh(context: Context, token: String, force: Boolean = false) {
        if (!force && AppCache.matchedIsFresh()) return

        viewModelScope.launch {
            refreshing = true
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_CONTACTS,
            ) == PackageManager.PERMISSION_GRANTED

            if (!granted) {
                needsPermission = true
                refreshing = false
                return@launch
            }
            needsPermission = false
            error = null

            try {
                val localContacts = withContext(Dispatchers.IO) {
                    ContactsHelper.readContacts(context)
                }

                if (localContacts.isEmpty()) {
                    AppCache.matchedUsers = emptyList()
                    AppCache.unmatchedContacts = emptyList()
                    AppCache.markMatchedLoaded()
                    PersistentCache.save(context)
                    return@launch
                }

                AppCache.unmatchedContacts = localContacts
                val phones = localContacts.map { it.phone }.distinct()
                val res = ApiClient.api.matchContacts("Bearer $token", MatchContactsBody(phones))
                if (!res.isSuccessful) {
                    error = "Unable to load people (${res.code()})"
                    return@launch
                }
                val matchedUsers = res.body().orEmpty()

                AppCache.matchedUsers = matchedUsers
                AppCache.markMatchedLoaded()
                val matchedPhones = matchedUsers.map { it.phone }.toSet()
                AppCache.unmatchedContacts = localContacts.filter { it.phone !in matchedPhones }
            } catch (e: Exception) {
                error = "Error: ${e.message}"
            } finally {
                refreshing = false
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun PeopleScreen(
    modifier: Modifier = Modifier,
    onCall: (calleeUserId: String, calleeName: String, calleePhotoUrl: String?) -> Unit,
    onContactDetail: (userId: String, userName: String, photoUrl: String?) -> Unit,
    vm: PeopleViewModel = viewModel(),
) {
    val ctx = LocalContext.current
    val store = remember { TokenStore(ctx.applicationContext) }
    val scope = rememberCoroutineScope()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }
    var activeMenu by remember { mutableStateOf<ContactMenuState?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) refreshKey++ }

    LaunchedEffect(refreshKey) {
        com.voicall.voicecall.data.CrashLogger.screen("People")
        val t = store.read() ?: return@LaunchedEffect
        vm.refresh(ctx, t)
    }

    val filteredMatched = remember(vm.matched, searchQuery, favoritesOnly) {
        vm.matched
            .filter { !favoritesOnly || it.id in AppCache.favoriteIds }
            .filter {
                searchQuery.isBlank() ||
                        it.name.contains(searchQuery, ignoreCase = true) ||
                        it.phone.contains(searchQuery)
            }
    }

    Box(modifier = modifier.fillMaxSize()) {

        // Content — blurred when menu is open
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (activeMenu != null) {
                        Modifier.blur(20.dp, BlurredEdgeTreatment.Unbounded)
                    } else Modifier
                ),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "People",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add contact",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search name or number") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !favoritesOnly,
                        onClick = { favoritesOnly = false },
                        leadingIcon = if (!favoritesOnly) ({
                            Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                        }) else null,
                        label = { Text("All contacts") },
                    )
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = true },
                        leadingIcon = if (favoritesOnly) ({
                            Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                        }) else null,
                        label = { Text("Favorites") },
                    )
                }
                val favoriteUsers = remember(vm.matched, AppCache.favoriteIds) {
                    vm.matched.filter { it.id in AppCache.favoriteIds }
                }
                if (favoriteUsers.isNotEmpty() && !favoritesOnly && searchQuery.isBlank()) {
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = PaddingValues(horizontal = 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(favoriteUsers.size) { index ->
                            val fav = favoriteUsers[index]
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable { onCall(fav.id, fav.name, fav.photoUrl) }
                                    .width(64.dp),
                            ) {
                                Avatar(name = fav.name, photoUrl = fav.photoUrl, size = 52.dp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = fav.name.substringBefore(" "),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }

            when {
                vm.needsPermission -> PermissionPrompt(
                    onAllow = {
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                )
                vm.error != null && vm.matched.isEmpty() -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(vm.error!!, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = {
                        scope.launch {
                            store.read()?.let { vm.refresh(ctx, it, force = true) }
                        }
                    }) { Text("Retry") }
                }
                vm.loading && !vm.refreshing && vm.unmatched.isEmpty() -> SkeletonList()
                favoritesOnly && AppCache.favoriteIds.isEmpty() -> EmptyState(
                    icon = Icons.Default.Star,
                    title = "No favorites yet",
                    subtitle = "Tap the star beside a contact to keep your favorite people here.",
                    actionLabel = "View all contacts",
                    onAction = { favoritesOnly = false },
                )
                favoritesOnly && filteredMatched.isEmpty() -> EmptyState(
                    icon = Icons.Default.Search,
                    title = "No matching favorites",
                    subtitle = "Try a different name or phone number.",
                    actionLabel = "View all contacts",
                    onAction = {
                        favoritesOnly = false
                        searchQuery = ""
                    },
                )
                vm.matched.isEmpty() && vm.unmatched.isEmpty() -> EmptyContactsState(
                    onShareInvite = { shareInvite(ctx) },
                )
                else -> {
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
                            state = rememberLazyListState(),
                        ) {
                            if (filteredMatched.isNotEmpty()) {
                                item {
                                    Text(
                                        "On Voicall (${filteredMatched.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                }
                                itemsIndexed(filteredMatched, key = { _, item -> item.id }) { index, u ->
                                    val isFav = u.id in AppCache.favoriteIds
                                    ContactRow(
                                        userId = u.id,
                                        name = u.name,
                                        phone = u.phone,
                                        photoUrl = u.photoUrl,
                                        onRowClick = { onContactDetail(u.id, u.name, u.photoUrl) },
                                        onCallClick = { onCall(u.id, u.name, u.photoUrl) },
                                        onLongPress = { menu -> activeMenu = menu },
                                        favorite = isFav,
                                        onFavoriteClick = {
                                            val newFavs = if (isFav) AppCache.favoriteIds - u.id else AppCache.favoriteIds + u.id
                                            AppCache.favoriteIds = newFavs
                                            scope.launch {
                                                PersistentCache.save(ctx.applicationContext)
                                            }
                                        },
                                    )
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        modifier = Modifier.padding(start = 80.dp),
                                    )

                                    // Insert an ad after every 4 items (between 4 to 5 contacts)
                                    if ((index + 1) % 4 == 0) {
                                        NativeAdCard(modifier = Modifier.padding(vertical = 4.dp))
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }

                            if (!favoritesOnly && vm.unmatched.isNotEmpty()) {
                                item {
                                    Spacer(Modifier.height(16.dp))
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                    ) {
                                        Column(Modifier.padding(16.dp)) {
                                            Text(
                                                "Invite friends to Voicall",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                "${vm.unmatched.size} of your contacts aren't on Voicall yet",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Spacer(Modifier.height(12.dp))
                                            Button(
                                                onClick = { shareInvite(ctx) },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text("Share invite")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Menu overlay — on top, NOT blurred
        activeMenu?.let { menu ->
            ContactMenuOverlay(
                menu = menu,
                onDismiss = { activeMenu = null },
                onCall = { onCall(menu.userId, menu.name, menu.photoUrl) },
            )
        }

        // Add contact dialog — independent of activeMenu
        if (showAddDialog) {
            AddContactDialog(
                onDismiss = { showAddDialog = false },
                onSaved = {
                    showAddDialog = false
                    refreshKey++   // triggers LaunchedEffect → re-fetch contacts
                },
            )
        }
    }
}

@Composable
private fun PermissionPrompt(onAllow: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.Person,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Find friends on Voicall",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Voicall needs access to your contacts to find friends who are already on the app. We don't upload your contacts without permission.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onAllow,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Allow contacts access") }
    }
}

@Composable
private fun EmptyContactsState(onShareInvite: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.Person,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text("No one else on Voicall yet", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Share Voicall with a friend to start calling.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onShareInvite) { Text("Share invite") }
    }
}

private fun shareInvite(context: Context) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(
            Intent.EXTRA_TEXT,
            "Call me on Voicall — over data, no airtime. Get the app: https://voicall.ng/invite",
        )
    }
    context.startActivity(
        Intent.createChooser(sendIntent, "Invite friends to Voicall")
    )
}