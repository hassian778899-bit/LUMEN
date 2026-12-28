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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.core.OpticalStage
import com.lumen.app.core.SafetyPolicy
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.hardware.FlashlightLabService
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import com.lumen.app.ui.theme.LumenWarning
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.roundToInt

@Composable
fun FlashlightScreen(
    flashlightService: FlashlightLabService,
    repository: ExperimentRepository,
    onBack: () -> Unit
) {
    var safety by remember { mutableStateOf(flashlightService.inspectSafetyState()) }
    val torchActive by flashlightService.isTorchActive.collectAsStateWithLifecycle()
    var isPulsing by remember { mutableStateOf(false) }
    var pulseMs by remember { mutableFloatStateOf(500f) }
    var strengthLevel by remember { mutableIntStateOf(1) }
    var statusText by remember { mutableStateOf("Standby · No continuous run active") }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        onDispose { flashlightService.setTorchEnabled(false) }
    }

    val strengthLabel = when {
        safety.supportsStrengthControl -> "1–${safety.maxStrengthLevel} steps (API 33+)"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> "Fixed binary (hardware limit)"
        else -> "Fixed binary (Android < 13)"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("flashlight_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
                }
                Text("Flashlight Laboratory", style = MaterialTheme.typography.titleLarge)
            }
            IconButton(
                onClick = { safety = flashlightService.inspectSafetyState() },
                modifier = Modifier.testTag("flashlight_refresh_button")
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh telemetry", tint = LumenPurple)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Battery ${if (safety.batteryPercent >= 0) "${safety.batteryPercent}%" else "Unknown"} · ${"%.1f".format(safety.batteryTempCelsius)}°C · Torch: ${if (torchActive) "ON" else "OFF"}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                    color = if (torchActive) LumenReady else LumenMuted
                )
                Text(
                    "Strength API: $strengthLabel",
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
                Text(
                    "Timed pulse: ${pulseMs.roundToInt()} ms (max ${SafetyPolicy.MAX_SINGLE_PULSE_MS} ms)",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = pulseMs,
                    onValueChange = { pulseMs = it },
                    valueRange = SafetyPolicy.MIN_SINGLE_PULSE_MS.toFloat()..SafetyPolicy.MAX_SINGLE_PULSE_MS.toFloat()
                )
                if (safety.supportsStrengthControl) {
                    Text(
                        "Torch strength level: $strengthLevel / ${safety.maxStrengthLevel}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        color = LumenPurple
                    )
                    Slider(
                        value = strengthLevel.toFloat(),
                        onValueChange = { strengthLevel = it.roundToInt().coerceIn(1, safety.maxStrengthLevel) },
                        valueRange = 1f..safety.maxStrengthLevel.toFloat(),
                        steps = (safety.maxStrengthLevel - 2).coerceAtLeast(0)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = safety.isSafeToOperate && !isPulsing,
                        modifier = Modifier.testTag("flashlight_run_pulse_button"),
                        onClick = {
                            safety = flashlightService.inspectSafetyState()
                            if (!safety.isSafeToOperate) {
                                statusText = safety.warningMessage ?: "Blocked by safety cutoff."
                                return@Button
                            }
                            scope.launch {
                                isPulsing = true
                                statusText = "Pulsing LED..."
                                val requestedStrength = if (safety.supportsStrengthControl) strengthLevel else null
                                val res = try {
                                    flashlightService.runTimedPulse(pulseMs.toLong(), requestedStrength)
                                } finally {
                                    isPulsing = false
                                }
                                safety = flashlightService.inspectSafetyState()
                                res.onSuccess { elapsed ->
                                    statusText = "Completed $elapsed ms pulse"
                                    val params = JSONObject()
                                        .put("requestedMs", pulseMs.roundToInt())
                                        .apply { if (requestedStrength != null) put("strengthLevel", requestedStrength) }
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
                        enabled = (torchActive || (safety.isSafeToOperate && !isPulsing)),
                        modifier = Modifier.testTag("flashlight_manual_toggle_button"),
                        onClick = {
                            val next = !torchActive
                            safety = flashlightService.inspectSafetyState()
                            val requestedStrength = if (next && safety.supportsStrengthControl) strengthLevel else null
                            flashlightService.setTorchEnabled(next, requestedStrength)
                                .onSuccess { statusText = if (next) "Manual torch ON" else "Torch OFF" }
                                .onFailure { statusText = it.message ?: "Torch error" }
                        }
                    ) { Text(if (torchActive) "Turn Off" else "Manual On", color = LumenText) }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}
