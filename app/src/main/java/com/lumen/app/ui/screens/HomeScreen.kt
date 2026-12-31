package com.lumen.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.hardware.HardwareDiagnosticsService
import com.lumen.app.navigation.LumenRoute
import com.lumen.app.ui.components.LumenLogo
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import com.lumen.app.update.AppUpdateParser
import com.lumen.app.update.AppUpdateService
import com.lumen.app.update.UpdateCheckResult

@Composable
fun HomeScreen(
    diagnosticsService: HardwareDiagnosticsService,
    repository: ExperimentRepository,
    updateService: AppUpdateService,
    onNavigate: (String) -> Unit
) {
    val report = remember { diagnosticsService.collectRealDiagnostics() }
    val experiments by repository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val updateState by updateService.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LumenLogo(size = 40.dp)
                    Column {
                        Text("LUMEN", style = MaterialTheme.typography.titleLarge)
                        Text("Beyond the limits of light.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                IconButton(
                    onClick = { onNavigate(LumenRoute.Settings.route) },
                    modifier = Modifier.testTag("home_settings_button")
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = LumenMuted)
                }
            }
        }

        val available = updateState as? UpdateCheckResult.UpdateAvailable
        if (available != null) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_update_banner"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = BorderStroke(1.dp, LumenPurple)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.SystemUpdate, contentDescription = null, tint = LumenPurple)
                            Text(
                                "Update available: ${available.release.versionTag}",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Text(
                            available.release.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3
                        )
                        Button(
                            onClick = {
                                val url = available.release.downloadUrl
                                if (AppUpdateParser.isSafeHttpsUrl(url)) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                }
                            },
                            modifier = Modifier.testTag("home_update_now_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                        ) {
                            Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (available.release.isDirectApk) "Update Now (APK)" else "Open Release")
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(report.environmentLabel, style = MaterialTheme.typography.labelMedium, color = LumenPurple)
                    Text("${report.manufacturer} ${report.model}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Android ${report.androidRelease} · API ${report.sdkInt} · ${report.screenWidthPx}×${report.screenHeightPx} · ${report.primaryAbi}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                    )
                    Text(
                        text = if (report.hasRearFlash) "● Ready for hardware diagnostics" else "○ Limited optical hardware detected",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (report.hasRearFlash) LumenReady else LumenMuted
                    )
                }
            }
        }

        item {
            Text("Quick hardware tests", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickActionTile(Modifier.weight(1f).testTag("quick_torch_tile"), "Torch", Icons.Outlined.FlashlightOn) {
                    onNavigate(LumenRoute.Flashlight.route)
                }
                QuickActionTile(Modifier.weight(1f).testTag("quick_camera_tile"), "Camera", Icons.Outlined.CameraAlt) {
                    onNavigate(LumenRoute.Camera.route)
                }
                QuickActionTile(Modifier.weight(1f).testTag("quick_display_tile"), "Display", Icons.Outlined.Monitor) {
                    onNavigate(LumenRoute.Display.route)
                }
                QuickActionTile(Modifier.weight(1f).testTag("quick_specs_tile"), "Specs", Icons.Outlined.Assessment) {
                    onNavigate(LumenRoute.Diagnostics.route)
                }
            }
        }

        item {
            ActionCard(
                modifier = Modifier.testTag("home_connect_card"),
                title = "Connect laptop",
                subtitle = "Stream over Wi-Fi or USB tunnel. Bluetooth is control-only.",
                icon = Icons.Outlined.Cast,
                onClick = { onNavigate(LumenRoute.Connect.route) }
            )
        }

        item {
            ActionCard(
                modifier = Modifier.testTag("home_feasibility_card"),
                title = "Optical projection lab",
                subtitle = "Investigate Paths A–D and 5-stage validation.",
                icon = Icons.Outlined.Science,
                onClick = { onNavigate(LumenRoute.Feasibility.route) }
            )
        }

        item {
            ActionCard(
                modifier = Modifier.testTag("home_experiment_center_card"),
                title = "Experiment control center",
                subtitle = "Run protocols, log observations, and save reports.",
                icon = Icons.AutoMirrored.Outlined.Assignment,
                onClick = { onNavigate(LumenRoute.ExperimentCenter.route) }
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Latest results", style = MaterialTheme.typography.titleSmall)
                TextButton(
                    onClick = { onNavigate(LumenRoute.History.route) },
                    modifier = Modifier.testTag("home_see_all_history_button")
                ) {
                    Text(
                        "See all (${experiments.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = LumenPurple
                    )
                }
            }
        }

        if (experiments.isEmpty()) {
            item {
                Text(
                    "No experiments recorded yet. Run Hardware Diagnostics or Flashlight Lab to store real readings.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
        } else {
            items(experiments.take(3), key = { it.id }) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = LumenSurface),
                    border = BorderStroke(1.dp, LumenBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                        Text("${item.module} · ${item.opticalStage.replace('_', ' ')}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun QuickActionTile(
    modifier: Modifier,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = LumenSurface),
        border = BorderStroke(1.dp, LumenBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = LumenPurple, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = LumenText, maxLines = 1)
        }
    }
}

@Composable
private fun ActionCard(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = LumenSurface),
        border = BorderStroke(1.dp, LumenBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = LumenPurple, modifier = Modifier.size(24.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = LumenMuted)
        }
    }
}
