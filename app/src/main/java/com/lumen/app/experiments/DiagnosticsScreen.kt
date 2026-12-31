package com.lumen.app.experiments

import android.os.Build
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lumen.app.core.OpticalStage
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.data.db.ExperimentOutcome
import com.lumen.app.hardware.HardwareDiagnosticsService
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBlack
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenWarning
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun DiagnosticsScreen(
    diagnosticsService: HardwareDiagnosticsService,
    repository: ExperimentRepository,
    onBack: () -> Unit
) {
    var report by remember { mutableStateOf(diagnosticsService.collectRealDiagnostics()) }
    val scope = rememberCoroutineScope()
    var savedNote by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("diagnostics_back_button")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
                    }
                    Text("Hardware Diagnostics", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(
                    onClick = { report = diagnosticsService.collectRealDiagnostics() },
                    modifier = Modifier.testTag("diagnostics_refresh_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh diagnostics", tint = LumenPurple)
                }
            }
        }

        // Device baseline summary
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("${report.environmentLabel} · MEASURED", style = MaterialTheme.typography.labelMedium, color = LumenPurple)
                    Text("${report.manufacturer} ${report.model}", style = MaterialTheme.typography.titleMedium)
                    Text("Android ${report.androidRelease} · API ${report.sdkInt} · ABI ${report.primaryAbi}", style = MaterialTheme.typography.bodySmall)
                    Text("Display ${report.screenWidthPx}×${report.screenHeightPx}px · ${report.densityDpi} dpi · ${report.refreshRateHz.toInt()} Hz", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "USB Host (OTG): ${if (report.supportsUsbHost) "Supported" else "Unavailable"} · Bluetooth: ${if (report.hasBluetooth) "Available" else "Unavailable"} · Rear Flash: ${if (report.hasRearFlash) "Yes" else "No"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        report.physicalPlacementNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = LumenWarning
                    )
                    Text(
                        "Safe check: diagnostics read static system metadata only and never activate the camera or flashlight.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LumenMuted
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val metrics = JSONObject()
                                    .put("width", report.screenWidthPx)
                                    .put("height", report.screenHeightPx)
                                    .put("dpi", report.densityDpi)
                                    .put("refreshHz", report.refreshRateHz.toInt())
                                    .put("cameras", report.cameras.size)
                                    .put("sensors", report.sensors.size)
                                    .put("wifiIpv4", report.networkInfo?.wifiIpv4 ?: "none")
                                val params = JSONObject()
                                    .put("sdk", report.sdkInt)
                                    .put("environment", report.environmentLabel)
                                    .put("abi", report.primaryAbi)
                                    .put("usbHost", report.supportsUsbHost)
                                repository.insert(
                                    ExperimentEntity(
                                        timestampMs = System.currentTimeMillis(),
                                        deviceManufacturer = Build.MANUFACTURER,
                                        deviceModel = Build.MODEL,
                                        androidVersion = "Android ${Build.VERSION.RELEASE}",
                                        module = "Diagnostics",
                                        title = "Device Baseline Snapshot",
                                        opticalStage = OpticalStage.DIAGNOSTIC_BASELINE.name,
                                        dataSource = report.environmentLabel,
                                        parametersJson = params.toString(),
                                        measurementsJson = metrics.toString(),
                                        physicalConstraintNote = report.projectionRealityNote,
                                        conclusion = "Baseline hardware, Camera2 optical metadata, and network inventory recorded from real Android APIs.",
                                        objective = "Record real device capabilities without activating emitters.",
                                        hardwareRequired = "Built-in Android device only",
                                        procedure = "Query Camera2 characteristics, SensorManager, DisplayMetrics, and ConnectivityManager.",
                                        outcomeStatus = ExperimentOutcome.SUCCESSFUL.name,
                                        limitations = "Static HAL metadata only; absolute lux/nits require external instruments.",
                                        nextRecommended = "Open Optical Feasibility Lab or start Connect Laptop benchmark."
                                    )
                                )
                                savedNote = "Saved baseline report to History."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LumenPurple),
                        modifier = Modifier.testTag("diagnostics_save_button")
                    ) { Text("Save Baseline Report") }
                    savedNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LumenReady) }
                }
            }
        }

        // Network connectivity diagnostics
        report.networkInfo?.let { net ->
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = LumenSurface),
                    border = BorderStroke(1.dp, LumenBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Network Connectivity · MEASURED", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Status: ${if (net.isConnected) "Connected" else "Offline / Local"} · Transport: ${net.transportType}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (net.isWifi || net.isEthernet) LumenReady else LumenWarning
                        )
                        Text(
                            "LAN IPv4: ${net.wifiIpv4 ?: "Not detected"}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                            color = Color(0xFFE9D5FF)
                        )
                        val linkDetails = buildList {
                            net.wifiFrequencyMhz?.let { add("${it} MHz") }
                            net.wifiLinkSpeedMbps?.let { add("$it Mbps link") }
                            net.linkDownstreamKbps?.let { add("Down ${it / 1000} Mbps (est.)") }
                        }
                        if (linkDetails.isNotEmpty()) {
                            Text(linkDetails.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        }
                        Text(net.note, style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                    }
                }
            }
        }

        item { Text("Camera2 Optical Metadata (${report.cameras.size})", style = MaterialTheme.typography.titleSmall) }
        items(report.cameras, key = { "cam_${it.cameraId}" }) { cam ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Camera ${cam.cameraId} · ${cam.lensFacing} (${cam.hardwareLevel})", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Flash: ${if (cam.hasFlash) "Yes" else "No"} · Torch strength API: ${if (cam.supportsTorchStrength) "Yes (max ${cam.maxTorchStrengthLevel})" else "No (binary/OS limit)"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = LumenBlack,
                        border = BorderStroke(1.dp, LumenBorder)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val focalStr = if (cam.focalLengthsMm.isNotEmpty()) cam.focalLengthsMm.joinToString { "%.2f mm".format(it) } else "Unreported"
                            val apStr = if (cam.apertures.isNotEmpty()) cam.apertures.joinToString { "f/%.2f".format(it) } else "Unreported"
                            val sensorStr = if (cam.sensorPhysicalWidthMm != null && cam.sensorPhysicalHeightMm != null) {
                                "${"%.2f".format(cam.sensorPhysicalWidthMm)} × ${"%.2f".format(cam.sensorPhysicalHeightMm)} mm"
                            } else "Unreported"
                            val pixelStr = if (cam.pixelArrayWidth != null && cam.pixelArrayHeight != null) {
                                "${cam.pixelArrayWidth} × ${cam.pixelArrayHeight} px"
                            } else "Unreported"
                            val fovStr = if (cam.horizontalFovDeg != null && cam.verticalFovDeg != null) {
                                "${"%.1f".format(cam.horizontalFovDeg)}° H × ${"%.1f".format(cam.verticalFovDeg)}° V (derived)"
                            } else "Unmeasured"
                            val fpsStr = if (cam.aeFpsRanges.isNotEmpty()) cam.aeFpsRanges.joinToString(" ") else "Unreported"

                            Text("Focal: $focalStr · Aperture: $apStr", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
                            Text("Sensor: $sensorStr · Array: $pixelStr", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
                            Text("FOV: $fovStr", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color(0xFF22D3EE))
                            Text("AE FPS: $fpsStr", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = LumenMuted)
                            val minFocusStr = cam.minFocusDistanceDiopters?.let { "%.2f D".format(it) } ?: "Unreported"
                            val hyperStr = cam.hyperfocalDistanceDiopters?.let { "%.2f D".format(it) } ?: "Unreported"
                            Text(
                                "Min focus: $minFocusStr · Hyperfocal: $hyperStr · OIS: ${if (cam.opticalStabilizationAvailable) "Yes" else "No"}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = LumenMuted
                            )
                        }
                    }
                }
            }
        }

        item { Text("Sensors (${report.sensors.size})", style = MaterialTheme.typography.titleSmall) }
        itemsIndexed(
            items = report.sensors.take(25),
            key = { index, sensor -> "sensor_${index}_${sensor.typeName}_${sensor.name}" }
        ) { _, sensor ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(sensor.name, style = MaterialTheme.typography.bodyMedium)
                    Text("${sensor.vendor} · max ${sensor.maxRange} · res ${sensor.resolution}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
