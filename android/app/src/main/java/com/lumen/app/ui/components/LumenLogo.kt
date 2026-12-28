package com.lumen.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenText

/**
 * Minimalist LUMEN optical aperture & diverging light-beam emblem.
 */
@Composable
fun LumenLogo(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val center = Offset(w * 0.42f, h * 0.5f)
        val radius = w * 0.30f

        // Diverging optical beam cone
        val beam = Path().apply {
            moveTo(center.x, center.y)
            lineTo(w * 0.96f, h * 0.16f)
            lineTo(w * 0.96f, h * 0.84f)
            close()
        }
        drawPath(
            path = beam,
            brush = Brush.horizontalGradient(
                colors = listOf(LumenPurple.copy(alpha = 0.34f), Color.Transparent),
                startX = center.x,
                endX = w
            )
        )

        // Aperture ring
        drawCircle(
            color = LumenPurple,
            radius = radius,
            center = center,
            style = Stroke(width = w * 0.065f)
        )

        // Beam rays
        drawLine(
            color = Color(0xFFC084FC),
            start = center,
            end = Offset(w * 0.90f, h * 0.28f),
            strokeWidth = w * 0.032f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFC084FC),
            start = center,
            end = Offset(w * 0.90f, h * 0.72f),
            strokeWidth = w * 0.032f,
            cap = StrokeCap.Round
        )

        // Crisp core point
        drawCircle(
            color = LumenText,
            radius = w * 0.085f,
            center = center
        )
    }
}
