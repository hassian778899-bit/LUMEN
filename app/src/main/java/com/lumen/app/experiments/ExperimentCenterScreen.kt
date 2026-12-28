package com.lumen.app.experiments

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.data.db.ExperimentOutcome
import com.lumen.app.hardware.HardwareDiagnosticsService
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun ExperimentCenterScreen(
    diagnosticsService: HardwareDiagnosticsService,
    repository: ExperimentRepository,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit
) {
    val report = remember { diagnosticsService.collectRealDiagnostics() }
    val protocols = ExperimentCatalog.protocols
    var selectedProtocol by remember { mutableStateOf(protocols.first()) }
    var isRunning by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var observations by remember { mutableStateOf("") }
    var measurementsInput by remember { mutableStateOf("") }
    var errorsInput by remember { mutableStateOf("") }
    var selectedOutcome by remember { mutableStateOf(ExperimentOutcome.INCONCLUSIVE) }
    var savedFeedback by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    LaunchedEffect(isRunning) {
        if (isRunning) {
            while (true) {
                delay(1000L)
                elapsedSec += 1L
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("exp_center_back_button")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
                }
                Column {
                    Text("Experiment Control Center", style = MaterialTheme.typography.titleLarge)
                    Text("Run structured protocols & record honest outcomes", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Protocol selector strip
        item {
            Text("1. Select Protocol", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                protocols.forEach { protocol ->
                    FilterChip(
                        selected = selectedProtocol.id == protocol.id,
                        onClick = {
                            selectedProtocol = protocol
                            isRunning = false
                            elapsedSec = 0L
                            savedFeedback = null
                        },
                        label = { Text(protocol.module, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LumenPurple.copy(alpha = 0.25f)),
                        modifier = Modifier.testTag("protocol_chip_${protocol.id}")
                    )
                }
            }
        }

        // Protocol details + live device status
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(selectedProtocol.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Stage: ${selectedProtocol.opticalStage.name.replace('_', ' ')}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = LumenPurple
                    )
                    Text("Objective: ${selectedProtocol.objective}", style = MaterialTheme.typography.bodySmall)
                    Text("Hardware required: ${selectedProtocol.hardwareRequired}", style = MaterialTheme.typography.bodySmall, color = LumenMuted)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = LumenBlack,
                        border = BorderStroke(1.dp, LumenBorder)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("PROCEDURE", style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                            Text(selectedProtocol.procedure, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text(
                        "Device: ${report.manufacturer} ${report.model} · API ${report.sdkInt} · Rear flash: ${if (report.hasRearFlash) "Yes" else "No"} · Cameras: ${report.cameras.size}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = LumenReady
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (!isRunning) {
                                    isRunning = true
                                    savedFeedback = null
                                } else {
                                    isRunning = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (isRunning) LumenWarning else LumenPurple),
                            modifier = Modifier.testTag("exp_center_timer_button")
                        ) {
                            Text(if (isRunning) "Stop Session (${elapsedSec}s)" else "Start Session")
                        }
                        OutlinedButton(
                            onClick = { onNavigate(selectedProtocol.linkedRoute) },
                            modifier = Modifier.testTag("exp_center_open_tool_button")
                        ) {
                            Text(selectedProtocol.linkedButtonLabel, color = LumenText)
                        }
                    }
                }
            }
        }

        // Observations, measurements & outcome form
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("2. Log Observations & Result", style = MaterialTheme.typography.titleSmall)

                    OutlinedTextField(
                        value = observations,
                        onValueChange = { observations = it },
                        label = { Text("Observation notes (what you actually saw)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exp_center_observations_input"),
                        minLines = 2
                    )

                    OutlinedTextField(
                        value = measurementsInput,
                        onValueChange = { measurementsInput = it },
                        label = { Text("Actual measurements (e.g., 14.2 fps, 720p, 42 ms RTT)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exp_center_measurements_input"),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = errorsInput,
                        onValueChange = { errorsInput = it },
                        label = { Text("Errors or anomalies (optional)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exp_center_errors_input"),
                        singleLine = true
                    )

                    Text("Outcome status", style = MaterialTheme.typography.labelMedium, color = LumenMuted)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExperimentOutcome.entries.forEach { outcome ->
                            val selected = selectedOutcome == outcome
                            FilterChip(
                                selected = selected,
                                onClick = { selectedOutcome = outcome },
                                label = { Text(outcome.label, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = when (outcome) {
                                        ExperimentOutcome.SUCCESSFUL -> LumenReady.copy(alpha = 0.25f)
                                        ExperimentOutcome.PARTIALLY_SUCCESSFUL -> Color(0xFF22D3EE).copy(alpha = 0.25f)
                                        ExperimentOutcome.FAILED -> LumenError.copy(alpha = 0.25f)
                                        else -> LumenWarning.copy(alpha = 0.25f)
                                    }
                                ),
                                modifier = Modifier.testTag("outcome_chip_${outcome.name}")
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = LumenBlack,
                        border = BorderStroke(1.dp, LumenBorder)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Scientific explanation: ${selectedProtocol.scientificExplanation}", style = MaterialTheme.typography.labelSmall)
                            Text("Limitations: ${selectedProtocol.limitations}", style = MaterialTheme.typography.labelSmall, color = LumenWarning)
                            Text("Next recommended: ${selectedProtocol.nextRecommended}", style = MaterialTheme.typography.labelSmall, color = LumenReady)
                        }
                    }

                    Button(
                        onClick = {
                            isRunning = false
                            scope.launch {
                                val params = JSONObject()
                                    .put("protocolId", selectedProtocol.id)
                                    .put("durationSec", elapsedSec)
                                    .put("sdkInt", report.sdkInt)
                                val metrics = JSONObject()
                                    .put("rawMeasurements", measurementsInput.trim().ifBlank { "UNMEASURED" })
                                    .put("durationSec", elapsedSec)
                                repository.insert(
                                    ExperimentEntity(
                                        timestampMs = System.currentTimeMillis(),
                                        deviceManufacturer = Build.MANUFACTURER,
                                        deviceModel = Build.MODEL,
                                        androidVersion = "Android ${Build.VERSION.RELEASE}",
                                        module = selectedProtocol.module,
                                        title = selectedProtocol.title,
                                        opticalStage = selectedProtocol.opticalStage.name,
                                        dataSource = report.environmentLabel,
                                        parametersJson = params.toString(),
                                        measurementsJson = metrics.toString(),
                                        physicalConstraintNote = selectedProtocol.scientificExplanation,
                                        conclusion = "${selectedOutcome.label}: ${observations.trim().ifBlank { "No manual notes recorded." }}",
                                        objective = selectedProtocol.objective,
                                        hardwareRequired = selectedProtocol.hardwareRequired,
                                        procedure = selectedProtocol.procedure,
                                        userObservations = observations.trim(),
                                        outcomeStatus = selectedOutcome.name,
                                        errors = errorsInput.trim(),
                                        limitations = selectedProtocol.limitations,
                                        nextRecommended = selectedProtocol.nextRecommended
                                    )
                                )
                                savedFeedback = "Saved structured report to History."
                                elapsedSec = 0L
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exp_center_save_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                    ) {
                        Text("Save Experiment Report")
                    }

                    savedFeedback?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = LumenReady)
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
