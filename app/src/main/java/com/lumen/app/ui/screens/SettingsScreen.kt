package com.lumen.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lumen.app.BuildConfig
import com.lumen.app.core.RuntimeEnvironment
import com.lumen.app.core.SafetyPolicy
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenSurface

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val runtime = remember { RuntimeEnvironment.detect() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("settings_back_button")
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
            }
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("LUMEN ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                Text("Beyond the limits of light.", style = MaterialTheme.typography.bodySmall)
                Text("Package: ${BuildConfig.APPLICATION_ID} · Type: ${BuildConfig.BUILD_TYPE}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Runtime: ${runtime.environmentLabel} (${runtime.primaryAbi}, API ${runtime.sdkInt})",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumenPurple
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Safety & Scientific Policy", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Safety thresholds: ${SafetyPolicy.MAX_SAFE_BATTERY_TEMP_C}°C battery cutoff · ${SafetyPolicy.MIN_SAFE_BATTERY_PERCENT}% minimum charge · ${SafetyPolicy.MAX_SINGLE_PULSE_MS} ms pulse limit.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Software cannot convert a smartphone LED flashlight into a full-color video projector.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
