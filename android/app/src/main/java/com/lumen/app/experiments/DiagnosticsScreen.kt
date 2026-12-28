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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lumen.app.core.OpticalStage
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.hardware.HardwareDiagnosticsService
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun DiagnosticsScreen(
    diagnosticsService: HardwareDiagnosticsService,
    repository: ExperimentRepository,
    onBack: () -> Unit
) {
    val report = remember { diagnosticsService.collectRealDiagnostics() }
    val scope = rememberCoroutineScope()
    var savedNote by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
                }
                Text("Hardware Diagnostics", style = MaterialTheme.typography.titleLarge)
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(report.environmentLabel, style = MaterialTheme.typography.labelMedium, color = LumenPurple)
                    Text("${report.manufacturer} ${report.model}", style = MaterialTheme.typography.titleMedium)
                    Text("Android ${report.androidRelease} · API ${report.sdkInt} · ABI ${report.primaryAbi}", style = MaterialTheme.typography.bodySmall)
                    Text("Display ${report.screenWidthPx}×${report.screenHeightPx}px · ${report.densityDpi} dpi · ${report.refreshRateHz.toInt()} Hz", style = MaterialTheme.typography.bodySmall)
                    Text("USB Host (OTG): ${if (report.supportsUsbHost) "Supported" else "Unavailable"} · Bluetooth: ${if (report.hasBluetooth) "Available" else "Unavailable"}", style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = {
                            scope.launch {
                                val metrics = JSONObject()
                                    .put("width", report.screenWidthPx)
                                    .put("height", report.screenHeightPx)
                                    .put("cameras", report.cameras.size)
                                    .put("sensors", report.sensors.size)
                                val params = JSONObject()
                                    .put("sdk", report.sdkInt)
                                    .put("environment", report.environmentLabel)
                                    .put("abi", report.primaryAbi)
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
                                        conclusion = "Baseline hardware inventory recorded from Android APIs."
                                    )
                                )
                                savedNote = "Saved baseline report to History."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                    ) { Text("Save Baseline Report") }
                    savedNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LumenReady) }
                }
            }
        }

        item { Text("Cameras (${report.cameras.size})", style = MaterialTheme.typography.titleSmall) }
        items(report.cameras, key = { "cam_${it.cameraId}" }) { cam ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Camera ${cam.cameraId} · ${cam.lensFacing}", style = MaterialTheme.typography.titleSmall)
                    Text("${cam.hardwareLevel} · Flash: ${if (cam.hasFlash) "Yes" else "No"} · Strength API: ${if (cam.supportsTorchStrength) "Yes" else "No"}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item { Text("Sensors (${report.sensors.size})", style = MaterialTheme.typography.titleSmall) }
        items(report.sensors.take(20), key = { "sensor_${it.name}_${it.vendor}" }) { sensor ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(sensor.name, style = MaterialTheme.typography.bodyMedium)
                    Text("${sensor.vendor} · max ${sensor.maxRange}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
