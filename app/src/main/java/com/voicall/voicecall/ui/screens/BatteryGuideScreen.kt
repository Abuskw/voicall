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
fun BatteryGuideScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Battery guide") },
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
                "Make calls ring reliably",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Some phones (Tecno, Infinix, itel, Redmi) stop apps in the background. If Voicall doesn't ring when someone calls, follow these steps.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = { SettingsActions.openBatteryOptimization(ctx) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Open battery settings")
            }

            Spacer(Modifier.height(16.dp))

            StepsCard(
                title = "Tecno / Infinix / itel",
                steps = listOf(
                    "Settings → Apps → Voicall → Autostart → ON",
                    "Settings → Apps → Voicall → Battery → Unrestricted",
                    "Open Recents → pull down on Voicall → lock",
                ),
            )

            Spacer(Modifier.height(12.dp))

            StepsCard(
                title = "Xiaomi / Redmi",
                steps = listOf(
                    "Settings → Apps → Manage apps → Voicall",
                    "Autostart → ON",
                    "Battery saver → No restrictions",
                    "Lock Voicall in the Recents screen",
                ),
            )

            Spacer(Modifier.height(12.dp))

            StepsCard(
                title = "Samsung",
                steps = listOf(
                    "Settings → Apps → Voicall → Battery → Unrestricted",
                    "Settings → Battery → Background usage limits → remove Voicall from Deep sleeping apps",
                ),
            )
        }
    }
}

@Composable
private fun StepsCard(title: String, steps: List<String>) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            steps.forEachIndexed { index, step ->
                Row {
                    Text(
                        "${index + 1}. ",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(step, style = MaterialTheme.typography.bodyMedium)
                }
                if (index < steps.size - 1) Spacer(Modifier.height(4.dp))
            }
        }
    }
}