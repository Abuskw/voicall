package com.voicall.voicecall.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Terms & privacy") },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                "Terms of Service",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Voicall lets you make voice calls over the internet. You must be 18 or older to use it. Don't use Voicall for harassment, spam, or illegal activity. We may suspend accounts that violate these rules. Voicall is not a replacement for your phone's dialer and cannot connect emergency services — dial 112 for emergencies.",
                style = MaterialTheme.typography.bodyMedium,
            )

            Spacer(Modifier.height(24.dp))

            Text(
                "Privacy",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "We collect your phone number, name, optional photo, contacts (to find friends), and call metadata (who called whom, when, how long). Call audio is transmitted over encrypted WebRTC and is not recorded. We don't sell your data. You can delete your account any time from Settings.",
                style = MaterialTheme.typography.bodyMedium,
            )

            Spacer(Modifier.height(24.dp))

            OutlinedButton(
                onClick = {
                    SettingsActions.openUrl(ctx, SettingsActions.TERMS_URL)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("View full documents online")
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "The full Terms of Service and Privacy Policy are available online.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}