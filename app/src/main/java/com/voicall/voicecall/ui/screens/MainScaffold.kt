package com.voicall.voicecall.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.voicall.voicecall.data.AppCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp

@Composable
fun MainScaffold(
    onLogout: () -> Unit,
    onEditProfile: () -> Unit,
    onBlocked: () -> Unit,
    onDeleteAccount: () -> Unit,
    onDataUsage: () -> Unit,
    onBatteryGuide: () -> Unit,
    onTerms: () -> Unit,
    onCall: (calleeUserId: String, calleeName: String, calleePhotoUrl: String?) -> Unit,
    onContactDetail: (userId: String, userName: String, photoUrl: String?) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current

    Scaffold(
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    shadowElevation = 10.dp,
                    tonalElevation = 2.dp,
                ) {
                    NavigationBar(
                        modifier = Modifier.height(68.dp),
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    ) {
                        val missedCount = AppCache.calls.count { it.state == "missed" && it.id !in AppCache.viewedMissedCallIds }
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedTab = 0
                            },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (missedCount > 0) {
                                            Badge { Text(if (missedCount > 99) "99+" else "$missedCount") }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Default.Call, contentDescription = "Calls")
                                }
                            },
                            label = { Text("Calls") },
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedTab = 1
                            },
                            icon = { Icon(Icons.Default.Person, contentDescription = "People") },
                            label = { Text("People") },
                        )
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedTab = 2
                            },
                            icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                            label = { Text("Settings") },
                        )
                    }
                }
            }
        },
    ) { pad ->
        Crossfade(
            targetState = selectedTab,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            label = "tab-crossfade",
        ) { tab ->
            when (tab) {
                0 -> CallsScreen(
                    modifier = Modifier.padding(pad),
                    onCall = onCall,
                )
                1 -> PeopleScreen(
                    modifier = Modifier.padding(pad),
                    onCall = onCall,
                    onContactDetail = onContactDetail,
                )
                2 -> SettingsScreen(
                    modifier = Modifier.padding(pad),
                    onLogout = onLogout,
                    onEditProfile = onEditProfile,
                    onBlocked = onBlocked,
                    onDeleteAccount = onDeleteAccount,
                    onDataUsage = onDataUsage,
                    onBatteryGuide = onBatteryGuide,
                    onTerms = onTerms,
                )
            }
        }
    }
}