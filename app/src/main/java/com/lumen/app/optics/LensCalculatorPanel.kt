package com.lumen.app.optics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBlack
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import com.lumen.app.ui.theme.LumenWarning

@Composable
fun LensCalculatorPanel(
    defaultDisplayWidthMm: Float = 68f,
    defaultDisplayHeightMm: Float = 142f
) {
    var focalLengthMm by remember { mutableFloatStateOf(100f) }
    var wallDistanceCm by remember { mutableFloatStateOf(150f) }
    var lensDiameterMm by remember { mutableFloatStateOf(50f) }
    var displayWidthMm by remember { mutableFloatStateOf(defaultDisplayWidthMm) }
    var displayHeightMm by remember { mutableFloatStateOf(defaultDisplayHeightMm) }

    val result = remember(focalLengthMm, wallDistanceCm, lensDiameterMm, displayWidthMm, displayHeightMm) {
        ThinLensCalculator.calculate(
            focalLengthMm = focalLengthMm,
            wallDistanceCm = wallDistanceCm,
            lensDiameterMm = lensDiameterMm,
            displayWidthMm = displayWidthMm,
            displayHeightMm = displayHeightMm
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Primary result readout
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(
                1.dp,
                if (result.isValid) LumenPurple.copy(alpha = 0.55f) else LumenWarning.copy(alpha = 0.6f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Thin-Lens Focus Calculator", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Formula: 1/f = 1/do + 1/di (Gaussian converging lens model)",
                    style = MaterialTheme.typography.labelSmall,
                    color = LumenMuted
                )

                if (result.isValid) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = LumenBlack,
                        border = BorderStroke(1.dp, LumenBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "SCREEN-TO-LENS DISTANCE (do)",
                                style = MaterialTheme.typography.labelSmall,
                                color = LumenMuted
                            )
                            Text(
                                "${"%.1f".format(result.objectDistanceMm / 10f)} cm  (${"%.0f".format(result.objectDistanceMm)} mm)",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp
                                ),
                                color = LumenReady,
                                modifier = Modifier.testTag("optics_calc_object_distance")
                            )
                            Text(
                                "Place your phone screen this far behind the lens center inside a matte-black box.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LumenMuted
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "WALL IMAGE",
                            value = "${"%.0f".format(result.projectedWidthCm)}×${"%.0f".format(result.projectedHeightCm)} cm",
                            sub = "${"%.0f".format(result.projectedDiagonalInches)}\" diag",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "MAGNIFY",
                            value = "${"%.1f".format(result.magnification)}×",
                            sub = "throw ${"%.2f".format(result.throwRatio)}",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "APERTURE",
                            value = "f/${"%.1f".format(result.fNumber)}",
                            sub = "D=${lensDiameterMm.toInt()} mm",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "CORNER LIGHT",
                            value = "${"%.0f".format(result.cornerRelativeLightPct)}%",
                            sub = "cos⁴(${"%.0f".format(result.halfFieldAngleDeg)}°)",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 2D Optical Ray Diagram
                OpticalRayDiagram(
                    result = result,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .background(LumenBlack, RoundedCornerShape(12.dp))
                )

                Text(
                    result.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (result.isValid) Color(0xFFE2E8F0) else LumenWarning
                )
            }
        }

        // Parameter sliders
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Optical Bench Parameters", style = MaterialTheme.typography.titleSmall)

                OpticsSliderRow(
                    label = "Lens focal length (f)",
                    valueText = "${focalLengthMm.toInt()} mm",
                    value = focalLengthMm,
                    range = 40f..300f,
                    onChange = { focalLengthMm = it },
                    tag = "optics_slider_focal"
                )
                OpticsSliderRow(
                    label = "Lens-to-wall distance (di)",
                    valueText = "${wallDistanceCm.toInt()} cm",
                    value = wallDistanceCm,
                    range = 30f..400f,
                    onChange = { wallDistanceCm = it },
                    tag = "optics_slider_wall"
                )
                OpticsSliderRow(
                    label = "Lens clear diameter (D)",
                    valueText = "${lensDiameterMm.toInt()} mm",
                    value = lensDiameterMm,
                    range = 20f..120f,
                    onChange = { lensDiameterMm = it },
                    tag = "optics_slider_diameter"
                )
                OpticsSliderRow(
                    label = "Active screen width",
                    valueText = "${displayWidthMm.toInt()} mm",
                    value = displayWidthMm,
                    range = 45f..100f,
                    onChange = { displayWidthMm = it },
                    tag = "optics_slider_disp_w"
                )
                OpticsSliderRow(
                    label = "Active screen height",
                    valueText = "${displayHeightMm.toInt()} mm",
                    value = displayHeightMm,
                    range = 80f..180f,
                    onChange = { displayHeightMm = it },
                    tag = "optics_slider_disp_h"
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = LumenBlack,
        border = BorderStroke(1.dp, LumenBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = LumenMuted)
            Text(
                value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                color = LumenText
            )
            Text(sub, style = MaterialTheme.typography.labelSmall, color = LumenPurple)
        }
    }
}

@Composable
fun OpticsSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    tag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = LumenText)
            Text(
                valueText,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = LumenPurple
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = LumenPurple,
                activeTrackColor = LumenPurple,
                inactiveTrackColor = LumenBorder
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun OpticalRayDiagram(
    result: ThinLensResult,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.padding(12.dp)) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val axisDash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

        // Optical axis
        drawLine(
            color = Color(0xFF475569),
            start = Offset(8f, cy),
            end = Offset(w - 8f, cy),
            strokeWidth = 2f,
            pathEffect = axisDash
        )

        val phoneX = w * 0.14f
        val lensX = w * 0.36f
        val wallX = w * 0.88f
        val objHalfH = h * 0.18f
        val imgHalfH = if (result.isValid) h * 0.38f else h * 0.12f

        // Phone screen (upside-down source arrow)
        drawLine(Color(0xFF22C55E), Offset(phoneX, cy - objHalfH), Offset(phoneX, cy + objHalfH), strokeWidth = 5f)
        // Convex lens representation
        drawOval(
            color = Color(0xFF38BDF8).copy(alpha = 0.25f),
            topLeft = Offset(lensX - 9f, cy - h * 0.34f),
            size = androidx.compose.ui.geometry.Size(18f, h * 0.68f)
        )
        drawOval(
            color = Color(0xFF38BDF8),
            topLeft = Offset(lensX - 9f, cy - h * 0.34f),
            size = androidx.compose.ui.geometry.Size(18f, h * 0.68f),
            style = Stroke(width = 2.5f)
        )

        // Wall plane
        drawLine(Color(0xFFE2E8F0), Offset(wallX, 10f), Offset(wallX, h - 10f), strokeWidth = 4f)

        if (result.isValid) {
            // Rays converging & inverting from phone screen through lens to wall
            val rayColor = Color(0xFFA855F7).copy(alpha = 0.85f)
            // Chief ray through lens center
            drawLine(rayColor, Offset(phoneX, cy - objHalfH), Offset(wallX, cy + imgHalfH), strokeWidth = 2f)
            drawLine(rayColor, Offset(phoneX, cy + objHalfH), Offset(wallX, cy - imgHalfH), strokeWidth = 2f)
            // Parallel rays bent to image tips
            drawLine(Color(0xFFF59E0B).copy(alpha = 0.7f), Offset(phoneX, cy - objHalfH), Offset(lensX, cy - objHalfH), strokeWidth = 1.8f)
            drawLine(Color(0xFFF59E0B).copy(alpha = 0.7f), Offset(lensX, cy - objHalfH), Offset(wallX, cy + imgHalfH), strokeWidth = 1.8f)
            // Inverted wall image bar
            drawLine(Color(0xFFA855F7), Offset(wallX - 4f, cy - imgHalfH), Offset(wallX - 4f, cy + imgHalfH), strokeWidth = 6f)
        }
    }
}
