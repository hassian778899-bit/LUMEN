package com.lumen.app.experiments

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.connectivity.EmbeddedSenderServer
import com.lumen.app.core.OpticalStage
import com.lumen.app.core.SafetyPolicy
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.data.db.ExperimentOutcome
import com.lumen.app.data.db.ObservationClass
import com.lumen.app.hardware.DeviceDiagnosticsReport
import com.lumen.app.hardware.FlashlightLabService
import com.lumen.app.hardware.HardwareDiagnosticsService
import com.lumen.app.navigation.LumenRoute
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBlack
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenError
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import com.lumen.app.ui.theme.LumenWarning
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun FeasibilityScreen(
    diagnosticsService: HardwareDiagnosticsService,
    senderServer: EmbeddedSenderServer,
    flashlightService: FlashlightLabService,
    repository: ExperimentRepository,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit
) {
    val report: DeviceDiagnosticsReport = remember { diagnosticsService.collectRealDiagnostics() }
    val streamTelemetry by senderServer.telemetry.collectAsStateWithLifecycle()
    val torchActive by flashlightService.isTorchActive.collectAsStateWithLifecycle()
    val sessionState by flashlightService.sessionState.collectAsStateWithLifecycle()
    val history by repository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var safety by remember { mutableStateOf(flashlightService.inspectSafetyState()) }
    var showConfirmTorch by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val rearCam = remember(report) { report.cameras.firstOrNull { it.lensFacing == "Rear" } ?: report.cameras.firstOrNull() }
    val demonstratedIds = remember(history) {
        history.filter {
            ObservationClass.fromStored(it.observationClass) == ObservationClass.RECOGNIZABLE_ENLARGED_IMAGE &&
                it.architectureId.isNotBlank()
        }.map { it.architectureId }.toSet()
    }

    val stages = remember(report) {
        FeasibilityModel.buildValidationStages(
            hasFlash = report.hasRearFlash,
            hasDisplay = report.screenWidthPx > 0 && report.screenHeightPx > 0
        )
    }

    val architectures = remember(report, demonstratedIds) {
        FeasibilityModel.buildArchitectureEvaluations(
            hasRearFlash = report.hasRearFlash,
            supportsTorchStrength = report.cameras.any { it.supportsTorchStrength },
            screenWidthPx = report.screenWidthPx,
            screenHeightPx = report.screenHeightPx,
            rearFocalLengthMm = rearCam?.focalLengthsMm?.firstOrNull(),
            rearAperture = rearCam?.apertures?.firstOrNull(),
            rearFovDeg = rearCam?.horizontalFovDeg,
            supportsUsbHost = report.supportsUsbHost,
            demonstratedArchitectureIds = demonstratedIds
        )
    }

    var expandedArchId by remember { mutableStateOf<String?>("path_a") }
    var distanceM by remember { mutableFloatStateOf(1.0f) }
    val estDisplayLux = FeasibilityModel.estimateUnfocusedDisplayLux(450.0, 0.068, 0.144, distanceM.toDouble())
    val estLedLux = FeasibilityModel.calculateInverseSquareLux(20.0, distanceM.toDouble())

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("feasibility_back_button")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
                }
                Column {
                    Text("Optical Projection Engine", style = MaterialTheme.typography.titleLarge)
                    Text("Live dashboard & feasibility engine · ${report.model}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Live Optical Experiment Dashboard + Pre-flight Gate
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, if (torchActive) LumenWarning else LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Live Experiment Dashboard", style = MaterialTheme.typography.titleSmall)

                    StatusGridRow(
                        leftLabel = "Laptop Link",
                        leftValue = if (streamTelemetry.isPeerConnected) "CONNECTED" else "DISCONNECTED",
                        leftColor = if (streamTelemetry.isPeerConnected) LumenReady else LumenMuted,
                        rightLabel = "Incoming Video",
                        rightValue = if (streamTelemetry.isStreaming) "${"%.1f".format(streamTelemetry.measuredFps)} fps · ${streamTelemetry.frameWidth}x${streamTelemetry.frameHeight}" else "NO FRAMES",
                        rightColor = if (streamTelemetry.isStreaming) LumenReady else LumenWarning
                    )
                    StatusGridRow(
                        leftLabel = "Flashlight",
                        leftValue = if (torchActive) "ILLUMINATION ON" else "OFF",
                        leftColor = if (torchActive) LumenWarning else LumenMuted,
                        rightLabel = "Battery / Temp",
                        rightValue = "${if (safety.batteryPercent >= 0) "${safety.batteryPercent}%" else "--"} · ${"%.1f".format(safety.batteryTempCelsius)}°C",
                        rightColor = if (safety.isSafeToOperate) LumenReady else LumenError
                    )
                    StatusGridRow(
                        leftLabel = "Display Panel",
                        leftValue = "${report.screenWidthPx}×${report.screenHeightPx}",
                        leftColor = Color(0xFF22D3EE),
                        rightLabel = "Camera / OTG",
                        rightValue = "${report.cameras.size} cams · OTG ${if (report.supportsUsbHost) "Yes" else "No"}",
                        rightColor = LumenText
                    )

                    Text(
                        if (streamTelemetry.isStreaming) {
                            "Incoming frames verified on screen (Stage 2). Note: laptop frames CANNOT be modulated through the rear LED because no SLM or focusing lens exists."
                        } else {
                            "Pre-flight: connect laptop in Connect tab to verify Stage 2 frames, or run Experiments 1–3 directly below."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (streamTelemetry.isStreaming) LumenWarning else LumenMuted
                    )

                    if (sessionState.isActive) {
                        val progress = (sessionState.elapsedMs.toFloat() / sessionState.maxDurationMs.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = LumenWarning,
                            trackColor = LumenBorder
                        )
                        Text(
                            "Illumination Mode timer: ${sessionState.remainingMs / 1000}s left until auto-shutoff",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = LumenWarning
                        )
                    }

                    statusBanner?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = LumenReady)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            enabled = safety.isSafeToOperate && !sessionState.isActive,
                            onClick = {
                                safety = flashlightService.inspectSafetyState()
                                showConfirmTorch = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_illumination_start_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                        ) { Text("Start Illumination (30s)") }

                        Button(
                            enabled = torchActive || sessionState.isActive,
                            onClick = {
                                flashlightService.stopIlluminationSession("Dashboard Emergency OFF")
                                safety = flashlightService.inspectSafetyState()
                                statusBanner = "Emergency OFF — Rear LED turned off."
                            },
                            modifier = Modifier.testTag("dashboard_emergency_off_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LumenError)
                        ) { Text("OFF", color = Color.White) }
                    }

                    // Shortcuts to real Experiments 1–4
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { onNavigate(LumenRoute.Connect.route) }, modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi", color = LumenText, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(onClick = { onNavigate(LumenRoute.Flashlight.route) }, modifier = Modifier.weight(1f)) {
                            Text("Exp 1", color = LumenText, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(onClick = { onNavigate(LumenRoute.Display.route) }, modifier = Modifier.weight(1f)) {
                            Text("Exp 2", color = LumenText, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(onClick = { onNavigate(LumenRoute.Camera.route) }, modifier = Modifier.weight(1f)) {
                            Text("Exp 3/4", color = LumenText, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // Optical Feasibility Engine (Architectures A–D, 10 required fields, 6 exact statuses)
        item {
            Text("Optical Feasibility Engine (Architectures A–D)", style = MaterialTheme.typography.titleSmall)
        }

        items(architectures, key = { it.id }) { arch ->
            val expanded = expandedArchId == arch.id
            val statusColor = when (arch.status) {
                FeasibilityStatus.EXPERIMENTALLY_DEMONSTRATED -> LumenReady
                FeasibilityStatus.PHYSICALLY_PLAUSIBLE -> Color(0xFF22D3EE)
                FeasibilityStatus.PARTIALLY_POSSIBLE -> LumenWarning
                FeasibilityStatus.REQUIRES_ADDITIONAL_HARDWARE -> LumenWarning
                FeasibilityStatus.PHYSICALLY_INFEASIBLE -> LumenError
                FeasibilityStatus.UNKNOWN -> LumenMuted
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedArchId = if (expanded) null else arch.id }
                    .testTag("optical_arch_${arch.id}"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, if (expanded) LumenPurple.copy(alpha = 0.6f) else LumenBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(arch.title, style = MaterialTheme.typography.titleSmall)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = statusColor.copy(alpha = 0.16f),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Text(
                                    arch.status.label,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor
                                )
                            }
                        }
                        Icon(
                            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            tint = LumenMuted
                        )
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = LumenBlack,
                                border = BorderStroke(1.dp, LumenBorder)
                            ) {
                                Text(
                                    arch.measuredFact,
                                    modifier = Modifier.padding(10.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = Color(0xFFE9D5FF)
                                )
                            }
                            SpecLine("Image source", arch.imageSource)
                            SpecLine("Illumination source", arch.illuminationSource)
                            SpecLine("Spatial modulation", arch.spatialModulation)
                            SpecLine("Optical path", arch.opticalPath)
                            SpecLine("Focusing mechanism", arch.focusingMechanism)
                            SpecLine("Required components", arch.requiredComponents)
                            SpecLine("Available on device", arch.availableComponents)
                            SpecLine("Missing components", arch.missingComponents, LumenWarning)
                            SpecLine("Expected limitations", arch.expectedLimitations, LumenMuted)
                            SpecLine("Safe experiment", arch.safeTestIdea, LumenReady)
                        }
                    }
                }
            }
        }

        // 5-stage scientific validation checklist
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("5-Stage Scientific Validation", style = MaterialTheme.typography.titleSmall)
                    stages.forEach { stage ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${stage.number}. ${stage.title}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                ProvenanceBadge(stage.provenance)
                            }
                            Text(
                                stage.statusLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (stage.number <= 2) LumenReady else LumenWarning
                            )
                            Text(stage.explanation, style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                        }
                    }
                }
            }
        }

        // Theoretical inverse-square illuminance model
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Inverse-Square Falloff", style = MaterialTheme.typography.titleSmall)
                        ProvenanceBadge(MeasurementProvenance.ESTIMATED)
                    }
                    Text(
                        "Assumed 450-nit display & ~20 cd diffuse LED (not measured on this device). Distance: ${"%.2f".format(distanceM)} m",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumenMuted
                    )
                    Slider(
                        value = distanceM,
                        onValueChange = { distanceM = it },
                        valueRange = 0.25f..3.0f,
                        modifier = Modifier.testTag("feasibility_distance_slider")
                    )
                    Text(
                        "Bare screen wash: ${"%.2f".format(estDisplayLux)} lux (no focused image)",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono)
                    )
                    Text(
                        "Diffuse rear LED: ${"%.1f".format(estLedLux)} lux (no image)",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        color = LumenPurple
                    )
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showConfirmTorch) {
        AlertDialog(
            onDismissRequest = { showConfirmTorch = false },
            containerColor = LumenSurface,
            title = { Text("Confirm Illumination Mode") },
            text = {
                Text(
                    "Activate rear LED illumination for up to 30 seconds with automatic shutoff and thermal/battery polling?\n\nThis is Illumination Mode only — it does NOT project laptop screen video onto a wall.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmTorch = false
                        val res = flashlightService.startIlluminationSession(
                            maxDurationMs = SafetyPolicy.MAX_CONTINUOUS_TORCH_MS,
                            onFinished = { finalState ->
                                scope.launch {
                                    repository.insert(
                                        ExperimentEntity(
                                            timestampMs = System.currentTimeMillis(),
                                            deviceManufacturer = Build.MANUFACTURER,
                                            deviceModel = Build.MODEL,
                                            androidVersion = "Android ${Build.VERSION.RELEASE}",
                                            module = "Optical Dashboard",
                                            title = "Illumination Mode (${finalState.elapsedMs / 1000}s)",
                                            opticalStage = OpticalStage.DIFFUSE_ILLUMINATION.name,
                                            dataSource = "Physical Device API",
                                            parametersJson = JSONObject().put("laptopStreaming", streamTelemetry.isStreaming).toString(),
                                            measurementsJson = JSONObject().put("elapsedMs", finalState.elapsedMs).toString(),
                                            physicalConstraintNote = "Diffuse illumination only; rear LED cannot modulate incoming video frames.",
                                            conclusion = "Stopped: ${finalState.lastStopReason ?: "Completed"}. Battery ${finalState.batteryStartPct}%→${finalState.batteryCurrentPct}%, Temp ${"%.1f".format(finalState.tempStartC)}°C→${"%.1f".format(finalState.tempCurrentC)}°C.",
                                            outcomeStatus = ExperimentOutcome.SUCCESSFUL.name,
                                            observationClass = ObservationClass.FLASHLIGHT_BEAM.name,
                                            architectureId = "path_a",
                                            durationMs = finalState.elapsedMs,
                                            batteryStartPct = finalState.batteryStartPct,
                                            batteryEndPct = finalState.batteryCurrentPct,
                                            tempStartC = finalState.tempStartC,
                                            tempEndC = finalState.tempCurrentC
                                        )
                                    )
                                }
                            }
                        )
                        res.onSuccess { statusBanner = "Illumination Mode active (30s auto-shutoff)" }
                            .onFailure { statusBanner = it.message ?: "Unable to start torch" }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LumenPurple),
                    modifier = Modifier.testTag("dashboard_confirm_torch_button")
                ) { Text("Confirm & Activate") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmTorch = false }) { Text("Cancel", color = LumenMuted) }
            }
        )
    }
}

@Composable
private fun StatusGridRow(
    leftLabel: String,
    leftValue: String,
    leftColor: Color,
    rightLabel: String,
    rightValue: String,
    rightColor: Color
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = LumenBlack,
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                Text(leftLabel, style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                Text(leftValue, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = leftColor, maxLines = 1)
            }
        }
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = LumenBlack,
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                Text(rightLabel, style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                Text(rightValue, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = rightColor, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SpecLine(label: String, value: String, valueColor: Color = LumenText) {
    Text(
        text = "$label: $value",
        style = MaterialTheme.typography.bodySmall,
        color = valueColor
    )
}

@Composable
private fun ProvenanceBadge(provenance: MeasurementProvenance) {
    val (bg, fg) = when (provenance) {
        MeasurementProvenance.MEASURED -> LumenReady.copy(alpha = 0.16f) to LumenReady
        MeasurementProvenance.ESTIMATED -> LumenPurple.copy(alpha = 0.18f) to Color(0xFFD8B4FE)
        MeasurementProvenance.UNMEASURED -> LumenWarning.copy(alpha = 0.16f) to LumenWarning
    }
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            provenance.label,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
            color = fg
        )
    }
}
