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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentOutcome
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBlack
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenError
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenWarning
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(repository: ExperimentRepository) {
    val experiments by repository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val formatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    var expandedId by remember { mutableStateOf<Long?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Experiment Reports", style = MaterialTheme.typography.titleLarge)
            Text(
                "${experiments.size} records stored locally in Room (tap any report to expand details).",
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (experiments.isEmpty()) {
            item {
                Text(
                    "No logs saved yet. Run a test in Lab or Experiment Control Center to record real hardware measurements.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumenMuted
                )
            }
        }

        items(experiments, key = { it.id }) { exp ->
            val outcome = ExperimentOutcome.fromStored(exp.outcomeStatus)
            val expanded = expandedId == exp.id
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
                border = BorderStroke(1.dp, if (expanded) LumenPurple.copy(alpha = 0.6f) else LumenBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            exp.title,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Collapse report" else "Expand report",
                            tint = LumenMuted
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(shape = RoundedCornerShape(6.dp), color = badgeBg) {
                            Text(
                                outcome.label,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg
                            )
                        }
                        Text(
                            "${exp.module} · ${exp.opticalStage.replace('_', ' ')}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LumenPurple
                        )
                    }

                    Text(
                        "${exp.deviceManufacturer} ${exp.deviceModel} (${exp.androidVersion}) · ${formatter.format(Date(exp.timestampMs))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumenMuted
                    )
                    Text(exp.conclusion, style = MaterialTheme.typography.bodySmall)

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = LumenBlack,
                                border = BorderStroke(1.dp, LumenBorder)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Source: ${exp.dataSource}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color(0xFFE9D5FF))
                                    if (exp.objective.isNotBlank()) {
                                        Text("Objective: ${exp.objective}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (exp.hardwareRequired.isNotBlank()) {
                                        Text("Hardware: ${exp.hardwareRequired}", style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                                    }
                                    if (exp.measurementsJson.isNotBlank()) {
                                        Text("Measurements: ${exp.measurementsJson}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color(0xFF22D3EE))
                                    }
                                    if (exp.userObservations.isNotBlank()) {
                                        Text("Observations: ${exp.userObservations}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (exp.errors.isNotBlank()) {
                                        Text("Errors: ${exp.errors}", style = MaterialTheme.typography.labelSmall, color = LumenError)
                                    }
                                    if (exp.limitations.isNotBlank()) {
                                        Text("Limitations: ${exp.limitations}", style = MaterialTheme.typography.labelSmall, color = LumenWarning)
                                    }
                                    if (exp.physicalConstraintNote.isNotBlank()) {
                                        Text("Science note: ${exp.physicalConstraintNote}", style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                                    }
                                    if (exp.nextRecommended.isNotBlank()) {
                                        Text("Next step: ${exp.nextRecommended}", style = MaterialTheme.typography.labelSmall, color = LumenReady)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = { scope.launch { repository.delete(exp) } },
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
}
