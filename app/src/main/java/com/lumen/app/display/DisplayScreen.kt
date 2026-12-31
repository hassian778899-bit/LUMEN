package com.lumen.app.display

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lumen.app.core.OpticalStage
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.roundToInt

@Composable
fun DisplayScreen(
    repository: ExperimentRepository,
    onBack: () -> Unit
) {
    var pattern by remember { mutableStateOf(DisplayPattern.BARS) }
    var maxBrightness by remember { mutableStateOf(true) }
    var signalLevelPct by remember { mutableFloatStateOf(100f) }
    var savedNote by remember { mutableStateOf<String?>(null) }

    val view = LocalView.current
    val activity = LocalContext.current as? Activity
    val scope = rememberCoroutineScope()
    val originalBrightness = remember(activity) {
        activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    }

    DisposableEffect(view, activity) {
        val prevKeep = view.keepScreenOn
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = prevKeep
            activity?.window?.let { window ->
                val lp = window.attributes
                lp.screenBrightness = originalBrightness
                window.attributes = lp
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(activity, maxBrightness) {
        activity?.window?.let { window ->
            val lp = window.attributes
            lp.screenBrightness = if (maxBrightness) 1.0f else originalBrightness
            window.attributes = lp
        }
    }

    val levelFactor = (signalLevelPct / 100f).coerceIn(0.1f, 1.0f)
    fun scaleColor(r: Float, g: Float, b: Float) = Color(r * levelFactor, g * levelFactor, b * levelFactor)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("display_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
                }
                Text("Display Lab", style = MaterialTheme.typography.titleMedium)
            }
            FilterChip(
                selected = maxBrightness,
                onClick = { maxBrightness = !maxBrightness },
                modifier = Modifier.testTag("display_brightness_toggle"),
                label = { Text(if (maxBrightness) "100% Bright" else "Auto") }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DisplayPattern.entries.forEach { item ->
                FilterChip(
                    selected = pattern == item,
                    onClick = {
                        pattern = item
                        savedNote = null
                    },
                    modifier = Modifier.testTag("display_pattern_${item.name.lowercase()}"),
                    label = { Text(item.label) }
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
        ) {
            when (pattern) {
                DisplayPattern.WHITE -> drawRect(scaleColor(1f, 1f, 1f))
                DisplayPattern.BLACK -> drawRect(Color.Black)
                DisplayPattern.RED -> drawRect(scaleColor(1f, 0f, 0f))
                DisplayPattern.GREEN -> drawRect(scaleColor(0f, 1f, 0f))
                DisplayPattern.BLUE -> drawRect(scaleColor(0f, 0f, 1f))
                DisplayPattern.ANSI -> {
                    val cols = 4
                    val rows = 4
                    val cw = size.width / cols
                    val ch = size.height / rows
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            drawRect(
                                color = if ((r + c) % 2 == 0) scaleColor(1f, 1f, 1f) else Color.Black,
                                topLeft = Offset(c * cw, r * ch),
                                size = Size(cw + 1f, ch + 1f)
                            )
                        }
                    }
                }
                DisplayPattern.BARS -> {
                    val colors = listOf(
                        scaleColor(1f, 1f, 1f),
                        scaleColor(1f, 1f, 0f),
                        scaleColor(0f, 1f, 1f),
                        scaleColor(0f, 1f, 0f),
                        scaleColor(1f, 0f, 1f),
                        scaleColor(1f, 0f, 0f),
                        scaleColor(0f, 0f, 1f),
                        Color.Black
                    )
                    val bw = size.width / colors.size
                    colors.forEachIndexed { i, color ->
                        drawRect(color, topLeft = Offset(i * bw, 0f), size = Size(bw + 1f, size.height))
                    }
                }
                DisplayPattern.GRID -> {
                    drawRect(Color(0xFF06060A))
                    val lineColor = LumenPurple.copy(alpha = levelFactor)
                    var x = 0f
                    while (x <= size.width) {
                        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
                        x += 48f
                    }
                    var y = 0f
                    while (y <= size.height) {
                        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
                        y += 48f
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Signal level", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "${signalLevelPct.roundToInt()}%",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        color = LumenPurple
                    )
                }
                Slider(
                    value = signalLevelPct,
                    onValueChange = { signalLevelPct = it },
                    valueRange = 10f..100f
                )
                Button(
                    onClick = {
                        val levelInt = signalLevelPct.roundToInt()
                        scope.launch {
                            val params = JSONObject()
                                .put("pattern", pattern.name)
                                .put("signalLevelPct", levelInt)
                                .put("maxBrightness", maxBrightness)
                            val metrics = JSONObject().put("levelPct", levelInt)
                            repository.insert(
                                ExperimentEntity(
                                    timestampMs = System.currentTimeMillis(),
                                    deviceManufacturer = Build.MANUFACTURER,
                                    deviceModel = Build.MODEL,
                                    androidVersion = "Android ${Build.VERSION.RELEASE}",
                                    module = "Display",
                                    title = "Pattern: ${pattern.label} (${levelInt}%)",
                                    opticalStage = OpticalStage.VIDEO_DISPLAYED.name,
                                    dataSource = "Physical Device API",
                                    parametersJson = params.toString(),
                                    measurementsJson = metrics.toString(),
                                    physicalConstraintNote = "Direct-view RGB display output only; wide Lambertian emission without focusing lens.",
                                    conclusion = "Displayed ${pattern.label} calibration pattern at ${levelInt}%.",
                                    architectureId = "path_b",
                                    objective = "Evaluate display pixel contrast, color channel purity, and brightness uniformity.",
                                    hardwareRequired = "Built-in LCD/OLED display panel",
                                    limitations = "Panel luminance in nits is not exposed by Android WindowManager APIs."
                                )
                            )
                            savedNote = "Saved ${pattern.label} run to History."
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("display_save_run_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Display Run")
                }
                savedNote?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = LumenReady)
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}
