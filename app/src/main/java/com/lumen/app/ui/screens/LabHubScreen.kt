package com.lumen.app.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SettingsOverscan
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lumen.app.hardware.HardwareDiagnosticsService
import com.lumen.app.navigation.LumenRoute
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenSurface

private data class LabEntry(
    val route: String,
    val title: String,
    val description: String,
    val status: String,
    val icon: ImageVector
)

@Composable
fun LabHubScreen(
    diagnosticsService: HardwareDiagnosticsService,
    onOpenExperiment: (String) -> Unit
) {
    val report = remember { diagnosticsService.collectRealDiagnostics() }
    val entries = listOf(
        LabEntry(
            LumenRoute.Flashlight.route,
            "Flashlight Laboratory",
            "Timed LED pulses with battery and temperature safety cutoffs.",
            if (report.hasRearFlash) "Flash detected" else "No flash",
            Icons.Outlined.FlashlightOn
        ),
        LabEntry(
            LumenRoute.Camera.route,
            "Camera Laboratory",
            "Live CameraX preview, photo analysis, and luminance metrics.",
            "${report.cameras.size} cameras",
            Icons.Outlined.CameraAlt
        ),
        LabEntry(
            LumenRoute.Display.route,
            "Display Laboratory",
            "Full-screen ANSI contrast, color bars, alignment grid, and brightness.",
            "${report.screenWidthPx}×${report.screenHeightPx}",
            Icons.Outlined.Monitor
        ),
        LabEntry(
            LumenRoute.Diagnostics.route,
            "Hardware Diagnostics",
            "Full Android system report covering cameras, sensors, and USB host.",
            "${report.sensors.size} sensors",
            Icons.Outlined.Assessment
        ),
        LabEntry(
            LumenRoute.Feasibility.route,
            "Optical Projection Lab",
            "Investigate Paths A–D, 5-stage scientific checklist, and illuminance math.",
            "Physics lab",
            Icons.Outlined.Science
        ),
        LabEntry(
            LumenRoute.ProjectionOptics.route,
            "Projection Optics Mode",
            "180° flip, keystone warp, inverse vignette, test grids & thin-lens focus calculator.",
            "External lens",
            Icons.Outlined.SettingsOverscan
        ),
        LabEntry(
            LumenRoute.ExperimentCenter.route,
            "Experiment Control Center",
            "Run structured protocols, log observations, and save full Room reports.",
            "6 protocols",
            Icons.AutoMirrored.Outlined.Assignment
        )
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Hardware Lab", style = MaterialTheme.typography.titleLarge)
            Text("Select an experiment to inspect actual device capabilities.", style = MaterialTheme.typography.bodySmall)
        }
        items(entries) { entry ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lab_entry_${entry.route.replace('/', '_')}")
                    .clickable { onOpenExperiment(entry.route) },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(entry.icon, contentDescription = null, tint = LumenPurple)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall)
                        Text(entry.description, style = MaterialTheme.typography.bodySmall)
                        Text(entry.status, style = MaterialTheme.typography.labelSmall, color = LumenPurple)
                    }
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = LumenMuted)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
