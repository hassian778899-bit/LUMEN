package com.lumen.app.experiments

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.ObservationStorage
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.data.db.ExperimentOutcome
import com.lumen.app.data.db.ObservationClass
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(repository: ExperimentRepository) {
    val experiments by repository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val formatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    var expandedId by remember { mutableStateOf<Long?>(null) }
    var compareIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var showCompareDialog by remember { mutableStateOf(false) }

    val comparePair = remember(compareIds, experiments) {
        if (compareIds.size == 2) {
            val a = experiments.firstOrNull { it.id == compareIds[0] }
            val b = experiments.firstOrNull { it.id == compareIds[1] }
            if (a != null && b != null) a to b else null
        } else null
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Experiment Reports", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${experiments.size} records stored locally. Tap to expand, export, or compare 2 observations.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (compareIds.size == 2) {
                    Button(
                        onClick = { showCompareDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = LumenPurple),
                        modifier = Modifier.testTag("history_open_compare_button")
                    ) {
                        Icon(Icons.Rounded.CompareArrows, contentDescription = null)
                        Text(" Compare")
                    }
                }
            }
        }

        if (experiments.isEmpty()) {
            item {
                Text(
                    "No logs saved yet. Run a test in Lab or Optical Projection Engine to record real measurements.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumenMuted
                )
            }
        }

        items(experiments, key = { it.id }) { exp ->
            val outcome = ExperimentOutcome.fromStored(exp.outcomeStatus)
            val obsClass = ObservationClass.fromStored(exp.observationClass)
            val expanded = expandedId == exp.id
            val selectedForCompare = exp.id in compareIds
            val photoBitmap = remember(exp.photoPath) {
                if (exp.photoPath.isNotBlank()) ObservationStorage.loadBoundedImage(exp.photoPath, maxDimension = 480) else null
            }

            val (badgeBg, badgeFg) = when (outcome) {
                ExperimentOutcome.SUCCESSFUL -> LumenReady.copy(alpha = 0.16f) to LumenReady
                ExperimentOutcome.PARTIALLY_SUCCESSFUL -> Color(0xFF22D3EE).copy(alpha = 0.18f) to Color(0xFF22D3EE)
                ExperimentOutcome.FAILED -> LumenError.copy(alpha = 0.18f) to LumenError
                ExperimentOutcome.UNSUPPORTED -> LumenMuted.copy(alpha = 0.2f) to LumenMuted
                ExperimentOutcome.INCONCLUSIVE -> LumenWarning.copy(alpha = 0.16f) to LumenWarning
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedId = if (expanded) null else exp.id }
                    .testTag("history_card_${exp.id}"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, if (selectedForCompare || expanded) LumenPurple.copy(alpha = 0.7f) else LumenBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(exp.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Icon(
                            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Collapse report" else "Expand report",
                            tint = LumenMuted
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(6.dp), color = badgeBg) {
                            Text(
                                outcome.label,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg
                            )
                        }
                        if (obsClass != ObservationClass.NOT_APPLICABLE) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (obsClass.countsAsProjection) LumenReady.copy(alpha = 0.18f) else LumenWarning.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    obsClass.label,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (obsClass.countsAsProjection) LumenReady else LumenWarning
                                )
                            }
                        }
                    }

                    Text(
                        "${exp.module} · ${exp.deviceManufacturer} ${exp.deviceModel} · ${formatter.format(Date(exp.timestampMs))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumenMuted
                    )
                    Text(exp.conclusion, style = MaterialTheme.typography.bodySmall)

                    photoBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp,
                            contentDescription = "Saved wall observation thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = selectedForCompare,
                            onClick = {
                                compareIds = if (selectedForCompare) {
                                    compareIds - exp.id
                                } else {
                                    (compareIds + exp.id).takeLast(2)
                                }
                            },
                            label = { Text(if (selectedForCompare) "Selected" else "Compare") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LumenPurple.copy(alpha = 0.25f)),
                            modifier = Modifier.testTag("history_compare_${exp.id}")
                        )
                        Row {
                            TextButton(
                                onClick = { ObservationStorage.shareTextReport(context, exp) },
                                modifier = Modifier.testTag("history_export_text_${exp.id}")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = LumenPurple)
                                Text(" Text", color = LumenPurple)
                            }
                            TextButton(
                                onClick = {
                                    ObservationStorage.shareJsonReport(context, exp).onFailure {
                                        Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.testTag("history_export_json_${exp.id}")
                            ) {
                                Text("JSON", color = Color(0xFF22D3EE))
                            }
                        }
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = LumenBlack,
                                border = BorderStroke(1.dp, LumenBorder)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Source: ${exp.dataSource} (${exp.androidVersion})", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color(0xFFE9D5FF))
                                    if (exp.architectureId.isNotBlank()) {
                                        Text("Architecture: ${exp.architectureId}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
                                    }
                                    if (exp.durationMs > 0L) {
                                        Text("Duration: ${"%.1f".format(exp.durationMs / 1000.0)} s", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
                                    }
                                    if (exp.batteryStartPct >= 0 || exp.batteryEndPct >= 0) {
                                        Text("Battery: ${exp.batteryStartPct}% → ${exp.batteryEndPct}% · Temp: ${"%.1f".format(exp.tempStartC)}°C → ${"%.1f".format(exp.tempEndC)}°C", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = LumenWarning)
                                    }
                                    if (exp.objective.isNotBlank()) Text("Objective: ${exp.objective}", style = MaterialTheme.typography.labelSmall)
                                    if (exp.hardwareRequired.isNotBlank()) Text("Hardware: ${exp.hardwareRequired}", style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                                    if (exp.measurementsJson.isNotBlank()) Text("Measurements: ${exp.measurementsJson}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color(0xFF22D3EE))
                                    if (exp.userObservations.isNotBlank()) Text("Observations: ${exp.userObservations}", style = MaterialTheme.typography.labelSmall)
                                    if (exp.errors.isNotBlank()) Text("Errors: ${exp.errors}", style = MaterialTheme.typography.labelSmall, color = LumenError)
                                    if (exp.limitations.isNotBlank()) Text("Limitations: ${exp.limitations}", style = MaterialTheme.typography.labelSmall, color = LumenWarning)
                                    if (exp.physicalConstraintNote.isNotBlank()) Text("Science note: ${exp.physicalConstraintNote}", style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                                    if (exp.nextRecommended.isNotBlank()) Text("Next step: ${exp.nextRecommended}", style = MaterialTheme.typography.labelSmall, color = LumenReady)
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(
                                    onClick = {
                                        compareIds = compareIds - exp.id
                                        scope.launch { repository.delete(exp) }
                                    },
                                    modifier = Modifier.testTag("history_delete_${exp.id}")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = LumenError)
                                    Text(" Delete Report", color = LumenError)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showCompareDialog && comparePair != null) {
        CompareObservationsDialog(
            first = comparePair.first,
            second = comparePair.second,
            formatter = formatter,
            onDismiss = { showCompareDialog = false }
        )
    }
}

@Composable
private fun CompareObservationsDialog(
    first: ExperimentEntity,
    second: ExperimentEntity,
    formatter: SimpleDateFormat,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LumenSurface,
        title = { Text("Side-by-Side Comparison") },
        text = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompareColumn(Modifier.weight(1f), first, formatter)
                CompareColumn(Modifier.weight(1f), second, formatter)
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss) { Text("Close", color = LumenText) }
        }
    )
}

@Composable
private fun CompareColumn(modifier: Modifier, exp: ExperimentEntity, formatter: SimpleDateFormat) {
    val obsClass = ObservationClass.fromStored(exp.observationClass)
    val bmp = remember(exp.photoPath) {
        if (exp.photoPath.isNotBlank()) ObservationStorage.loadBoundedImage(exp.photoPath, maxDimension = 320) else null
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = LumenBlack,
        border = BorderStroke(1.dp, LumenBorder)
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(exp.title, style = MaterialTheme.typography.labelMedium, maxLines = 2)
            Text(formatter.format(Date(exp.timestampMs)), style = MaterialTheme.typography.labelSmall, color = LumenMuted)
            bmp?.let {
                Image(
                    bitmap = it,
                    contentDescription = "Observation photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            }
            Text("Class: ${obsClass.label}", style = MaterialTheme.typography.labelSmall, color = if (obsClass.countsAsProjection) LumenReady else LumenWarning)
            Text("Device: ${exp.deviceModel}", style = MaterialTheme.typography.labelSmall, color = LumenMuted)
            if (exp.durationMs > 0L) Text("Time: ${exp.durationMs / 1000}s", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
            Text(exp.measurementsJson, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color(0xFF22D3EE))
            if (exp.userObservations.isNotBlank()) Text(exp.userObservations, style = MaterialTheme.typography.labelSmall)
        }
    }
}
