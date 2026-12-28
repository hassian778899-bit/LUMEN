package com.lumen.app.display

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.lumen.app.core.OpticalStage
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun DisplayScreen(
    repository: ExperimentRepository,
    onBack: () -> Unit
) {
    var pattern by remember { mutableStateOf(DisplayPattern.BARS) }
    var maxBrightness by remember { mutableStateOf(true) }
    val view = LocalView.current
    val activity = LocalContext.current as? Activity
    val scope = rememberCoroutineScope()

    DisposableEffect(view, maxBrightness) {
        val prevKeep = view.keepScreenOn
        view.keepScreenOn = true
        val window = activity?.window
        val prevBrightness = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window != null && maxBrightness) {
            val lp = window.attributes
            lp.screenBrightness = 1.0f
            window.attributes = lp
        }
        onDispose {
            view.keepScreenOn = prevKeep
            if (window != null) {
                val lp = window.attributes
                lp.screenBrightness = prevBrightness
                window.attributes = lp
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
                }
                Text("Display Lab", style = MaterialTheme.typography.titleMedium)
            }
            FilterChip(
                selected = maxBrightness,
                onClick = { maxBrightness = !maxBrightness },
                label = { Text(if (maxBrightness) "100% Bright" else "Auto") }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DisplayPattern.entries.forEach { item ->
                FilterChip(
                    selected = pattern == item,
                    onClick = {
                        pattern = item
                        scope.launch {
                            val params = JSONObject().put("pattern", item.name).put("maxBrightness", maxBrightness)
                            repository.insert(
                                ExperimentEntity(
                                    timestampMs = System.currentTimeMillis(),
                                    deviceManufacturer = Build.MANUFACTURER,
                                    deviceModel = Build.MODEL,
                                    androidVersion = "Android ${Build.VERSION.RELEASE}",
                                    module = "Display",
                                    title = "Pattern: ${item.label}",
                                    opticalStage = OpticalStage.VIDEO_DISPLAYED.name,
                                    dataSource = "Physical Device API",
                                    parametersJson = params.toString(),
                                    measurementsJson = "{}",
                                    physicalConstraintNote = "Phone display output only; not a wall projection.",
                                    conclusion = "Displayed ${item.label} optical calibration pattern."
                                )
                            )
                        }
                    },
                    label = { Text(item.label) }
                )
            }
        }

        Canvas(modifier = Modifier.fillMaxSize().weight(1f)) {
            when (pattern) {
                DisplayPattern.WHITE -> drawRect(Color.White)
                DisplayPattern.BLACK -> drawRect(Color.Black)
                DisplayPattern.ANSI -> {
                    val cols = 4
                    val rows = 4
                    val cw = size.width / cols
                    val ch = size.height / rows
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            drawRect(
                                color = if ((r + c) % 2 == 0) Color.White else Color.Black,
                                topLeft = Offset(c * cw, r * ch),
                                size = Size(cw, ch)
                            )
                        }
                    }
                }
                DisplayPattern.BARS -> {
                    val colors = listOf(Color.White, Color.Yellow, Color.Cyan, Color.Green, Color.Magenta, Color.Red, Color.Blue, Color.Black)
                    val bw = size.width / colors.size
                    colors.forEachIndexed { i, color ->
                        drawRect(color, topLeft = Offset(i * bw, 0f), size = Size(bw + 1f, size.height))
                    }
                }
                DisplayPattern.GRID -> {
                    drawRect(Color.Black)
                    var x = 0f
                    while (x <= size.width) {
                        drawLine(LumenPurple, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                        x += 48f
                    }
                    var y = 0f
                    while (y <= size.height) {
                        drawLine(LumenPurple, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        y += 48f
                    }
                }
            }
        }
    }
}
