package com.lumen.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val LumenBlack = Color(0xFF07070B)
val LumenSurface = Color(0xFF101018)
val LumenElevated = Color(0xFF171722)
val LumenBorder = Color(0xFF252538)
val LumenText = Color(0xFFF4F4F8)
val LumenMuted = Color(0xFF94A3B8)
val LumenDim = Color(0xFF64748B)
val LumenPurple = Color(0xFFA855F7)
val LumenPurpleDeep = Color(0xFF7C3AED)
val LumenWarning = Color(0xFFF59E0B)
val LumenError = Color(0xFFEF4444)
val LumenReady = Color(0xFF22C55E)

private val LumenColorScheme = darkColorScheme(
    primary = LumenPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2E1450),
    onPrimaryContainer = Color(0xFFE9D5FF),
    secondary = LumenPurpleDeep,
    onSecondary = Color.White,
    background = LumenBlack,
    onBackground = LumenText,
    surface = LumenSurface,
    onSurface = LumenText,
    surfaceVariant = LumenElevated,
    onSurfaceVariant = LumenMuted,
    outline = LumenBorder,
    error = LumenError,
    onError = Color.White
)

private val LumenTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, color = LumenText),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = LumenText),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = LumenText),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = LumenText),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, color = LumenMuted),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = LumenMuted),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = LumenDim)
)

@Composable
fun LumenTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LumenColorScheme,
        typography = LumenTypography,
        content = content
    )
}
