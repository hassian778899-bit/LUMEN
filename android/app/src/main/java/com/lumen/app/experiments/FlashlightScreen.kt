package com.lumen.app.experiments

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lumen.app.core.OpticalStage
import com.lumen.app.core.SafetyPolicy
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.hardware.FlashlightLabService
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import com.lumen.app.ui.theme.LumenWarning
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun FlashlightScreen(
    flashlightService: FlashlightLabService,
    repository: ExperimentRepository,
    onBack: () -> Unit
) {
    var safety by remember { mutableStateOf(flashlightService.inspectSafetyState()) }
    val torchActive by flashlightService.isTorchActive.collectAsState()
    var isPulsing by remember { mutableStateOf(false) }
    var pulseMs by remember { mutableFloatStateOf(500f) }
    var statusText by remember { mutableStateOf("Standby · No continuous run active") }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        onDispose { flashlightService.setTorchEnabled(false) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
            }
            Text("Flashlight Laboratory", style = MaterialTheme.typography.titleLarge)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Battery ${safety.batteryPercent}% · ${safety.batteryTempCelsius}°C · Torch: ${if (torchActive) "ON" else "OFF"}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Strength API: ${if (safety.supportsStrengthControl) "1–${safety.maxStrengthLevel} steps" else "Fixed binary (Android < 13)"}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    safety.warningMessage ?: "Rear LED outputs diffuse flood light only — cannot project video frames.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumenWarning
                )
                Text(statusText, style = MaterialTheme.typography.bodyMedium)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Timed pulse: ${pulseMs.toInt()} ms (max ${SafetyPolicy.MAX_SINGLE_PULSE_MS} ms)", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = pulseMs,
                    onValueChange = { pulseMs = it },
                    valueRange = SafetyPolicy.MIN_SINGLE_PULSE_MS.toFloat()..SafetyPolicy.MAX_SINGLE_PULSE_MS.toFloat()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = safety.isSafeToOperate && !isPulsing,
                        onClick = {
                            scope.launch {
                                isPulsing = true
                                statusText = "Pulsing LED..."
                                val res = try {
                                    flashlightService.runTimedPulse(pulseMs.toLong())
                                } finally {
                                    isPulsing = false
                                }
                                safety = flashlightService.inspectSafetyState()
                                res.onSuccess { elapsed ->
                                    statusText = "Completed $elapsed ms pulse"
                                    val params = JSONObject().put("requestedMs", pulseMs.toInt())
                                    val metrics = JSONObject()
                                        .put("elapsedMs", elapsed)
                                        .put("batteryTempC", safety.batteryTempCelsius)
                                    repository.insert(
                                        ExperimentEntity(
                                            timestampMs = System.currentTimeMillis(),
                                            deviceManufacturer = Build.MANUFACTURER,
                                            deviceModel = Build.MODEL,
                                            androidVersion = "Android ${Build.VERSION.RELEASE}",
                                            module = "Flashlight",
                                            title = "LED Pulse (${elapsed} ms)",
                                            opticalStage = OpticalStage.DIFFUSE_ILLUMINATION.name,
                                            dataSource = "Physical Device API",
                                            parametersJson = params.toString(),
                                            measurementsJson = metrics.toString(),
                                            physicalConstraintNote = "Diffuse emitter only; no SLM or focusing lens.",
                                            conclusion = "Measured pulse completed with automatic shutoff."
                                        )
                                    )
                                }.onFailure { statusText = it.message ?: "Pulse failed" }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                    ) { Text(if (isPulsing) "Pulsing..." else "Run Pulse") }

                    OutlinedButton(
                        enabled = safety.isSupported && !isPulsing,
                        onClick = {
                            val next = !torchActive
                            flashlightService.setTorchEnabled(next)
                                .onSuccess { statusText = if (next) "Manual torch ON" else "Torch OFF" }
                                .onFailure { statusText = it.message ?: "Torch error" }
                        }
                    ) { Text(if (torchActive) "Turn Off" else "Manual On", color = LumenText) }
                }
            }
        }
    }
}
