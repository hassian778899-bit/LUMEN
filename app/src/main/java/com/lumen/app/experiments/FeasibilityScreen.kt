package com.lumen.app.experiments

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lumen.app.hardware.DeviceDiagnosticsReport
import com.lumen.app.hardware.HardwareDiagnosticsService
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBlack
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenError
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenWarning

@Composable
fun FeasibilityScreen(
    diagnosticsService: HardwareDiagnosticsService,
    onBack: () -> Unit
) {
    val report: DeviceDiagnosticsReport = remember { diagnosticsService.collectRealDiagnostics() }
    val rearCam = remember(report) { report.cameras.firstOrNull { it.lensFacing == "Rear" } ?: report.cameras.firstOrNull() }
    val stages = remember(report) {
        FeasibilityModel.buildValidationStages(
            hasFlash = report.hasRearFlash,
            hasDisplay = report.screenWidthPx > 0 && report.screenHeightPx > 0
        )
    }
    val paths = remember(report) {
        FeasibilityModel.buildPathInvestigations(
            hasRearFlash = report.hasRearFlash,
            supportsTorchStrength = report.cameras.any { it.supportsTorchStrength },
            screenWidthPx = report.screenWidthPx,
            screenHeightPx = report.screenHeightPx,
            rearFocalLengthMm = rearCam?.focalLengthsMm?.firstOrNull(),
            rearFovDeg = rearCam?.horizontalFovDeg
        )
    }

    var expandedPathId by remember { mutableStateOf<String?>("path_a") }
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
                    Text("Optical Projection Lab", style = MaterialTheme.typography.titleLarge)
                    Text("Honest feasibility analysis for ${report.model}", style = MaterialTheme.typography.bodySmall)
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
                                Text(
                                    "${stage.number}. ${stage.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                ProvenanceBadge(stage.provenance)
                            }
                            Text(
                                stage.statusLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = when (stage.number) {
                                    1, 2 -> LumenReady
                                    else -> LumenWarning
                                }
                            )
                            Text(stage.explanation, style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                        }
                    }
                }
            }
        }

        item {
            Text("Hardware Investigation Paths (A–D)", style = MaterialTheme.typography.titleSmall)
        }

        items(paths, key = { it.id }) { path ->
            val expanded = expandedPathId == path.id
            val verdictColor = when (path.verdict) {
                OpticalPathVerdict.SUPPORTED -> LumenReady
                OpticalPathVerdict.LIMITED -> LumenWarning
                OpticalPathVerdict.RECEIVE_ONLY -> Color(0xFF22D3EE)
                OpticalPathVerdict.NOT_CAPABLE -> LumenError
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedPathId = if (expanded) null else path.id }
                    .testTag("optical_path_${path.id}"),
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
                            Text(path.title, style = MaterialTheme.typography.titleSmall)
                            Text(path.hardwareComponent, style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                        }
                        Icon(
                            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            tint = LumenMuted
                        )
                    }
                    Text(path.verdict.label, style = MaterialTheme.typography.labelSmall, color = verdictColor)

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(path.physicsSummary, style = MaterialTheme.typography.bodySmall)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = LumenBlack,
                                border = BorderStroke(1.dp, LumenBorder)
                            ) {
                                Text(
                                    path.measuredFact,
                                    modifier = Modifier.padding(10.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = Color(0xFFE9D5FF)
                                )
                            }
                            Text("Missing requirement: ${path.missingRequirement}", style = MaterialTheme.typography.bodySmall, color = LumenWarning)
                            Text("Safe test: ${path.safeTestIdea}", style = MaterialTheme.typography.bodySmall, color = LumenReady)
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
                        "Assumed 450-nit display & ~20 cd diffuse LED (not measured on this device). Wall distance: ${"%.2f".format(distanceM)} m",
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
                    Text(
                        "Actual projection lux, focus distance, and wall image size remain UNMEASURED until tested with external optics and a lux meter.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LumenMuted
                    )
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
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
