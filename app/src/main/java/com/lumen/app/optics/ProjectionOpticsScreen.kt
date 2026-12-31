package com.lumen.app.optics

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ScreenRotation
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.connectivity.EmbeddedSenderServer
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBlack
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import com.lumen.app.ui.theme.LumenWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

@Composable
fun ProjectionOpticsScreen(
    senderServer: EmbeddedSenderServer,
    onOpenConnect: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val telemetry by senderServer.telemetry.collectAsStateWithLifecycle()
    val rawFrame by senderServer.latestFrame.collectAsStateWithLifecycle()

    var config by remember { mutableStateOf(OpticsTransformConfig()) }
    var activeTab by remember { mutableIntStateOf(0) } // 0: Stage & Warp, 1: Test Grids, 2: Lens Math
    var showFullscreenStage by remember { mutableStateOf(false) }
    var latestBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    val context = LocalContext.current

    // Decode live laptop MJPEG frames off the main thread
    LaunchedEffect(rawFrame?.sequence) {
        val frame = rawFrame ?: return@LaunchedEffect
        val decoded = withContext(Dispatchers.Default) {
            decodeOpticsBitmap(frame.jpegBytes, maxDimension = 1280)
        }
        if (decoded != null) {
            latestBitmap = decoded
        }
    }

    LaunchedEffect(telemetry.isListening) {
        if (!telemetry.isListening) {
            latestBitmap = null
        }
    }

    val displayMetrics = remember(context) { context.resources.displayMetrics }
    val estDisplayWidthMm = remember(displayMetrics) {
        if (displayMetrics.xdpi > 50f) (displayMetrics.widthPixels / displayMetrics.xdpi) * 25.4f else 68f
    }
    val estDisplayHeightMm = remember(displayMetrics) {
        if (displayMetrics.ydpi > 50f) (displayMetrics.heightPixels / displayMetrics.ydpi) * 25.4f else 142f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LumenBlack)
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("optics_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = LumenText)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Projection Optics Mode", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Screen + external lens optical prep",
                    style = MaterialTheme.typography.labelSmall,
                    color = LumenPurple
                )
            }
            IconButton(
                onClick = { showFullscreenStage = true },
                modifier = Modifier.testTag("optics_top_fullscreen_button")
            ) {
                Icon(Icons.Rounded.Fullscreen, contentDescription = "Enter projection stage", tint = LumenReady)
            }
        }

        // Section chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Warp & Stage", "Test Grids", "Lens Math").forEachIndexed { idx, label ->
                FilterChip(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    label = { Text(label, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LumenPurple.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.testTag("optics_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Honest physics banner
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = LumenSurface,
                    border = BorderStroke(1.dp, LumenWarning.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = "Optical physics note",
                            tint = LumenWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            "Prepares your front display for an external convex or achromatic lens inside a dark box (not the rear flashlight LED). Use in a pitch-black room.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LumenText
                        )
                    }
                }
            }

            // Live warped preview (always visible on tabs 0 & 1)
            if (activeTab == 0 || activeTab == 1) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = LumenSurface),
                        border = BorderStroke(
                            1.dp,
                            if (telemetry.isStreaming && config.pattern == OpticsAlignmentPattern.NONE) {
                                LumenReady.copy(alpha = 0.6f)
                            } else {
                                LumenBorder
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (config.pattern == OpticsAlignmentPattern.NONE) {
                                        if (telemetry.isStreaming) "Live Stream (Pre-Corrected)" else "Standby Reticle (No Stream)"
                                    } else {
                                        config.pattern.label
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = if (telemetry.isStreaming) LumenReady else LumenMuted
                                )
                                Text(
                                    text = buildString {
                                        if (config.flip180) append("180° ")
                                        if (config.mirrorHorizontal) append("MIRROR ")
                                        if (config.hasKeystoneAdjustments()) append("KEYSTONE")
                                        if (isEmpty()) append("RAW")
                                    }.trim(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = LumenPurple
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black)
                                    .clickable { showFullscreenStage = true }
                                    .testTag("optics_preview_stage")
                            ) {
                                ProjectionOpticsCanvas(
                                    bitmap = latestBitmap,
                                    config = config,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = LumenBlack.copy(alpha = 0.8f)
                                ) {
                                    Text(
                                        "Tap for Full-Screen Stage",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LumenText
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { showFullscreenStage = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("optics_enter_stage_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                                ) {
                                    Icon(Icons.Rounded.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Launch Stage")
                                }
                                if (!telemetry.isStreaming) {
                                    OutlinedButton(
                                        onClick = onOpenConnect,
                                        modifier = Modifier.testTag("optics_open_connect_button")
                                    ) {
                                        Text("Connect Laptop", color = LumenText)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            when (activeTab) {
                0 -> {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = LumenSurface),
                            border = BorderStroke(1.dp, LumenBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Orientation & Display Lock", style = MaterialTheme.typography.titleSmall)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = config.flip180,
                                        onClick = { config = config.copy(flip180 = !config.flip180) },
                                        label = { Text("Flip 180°") },
                                        leadingIcon = { Icon(Icons.Rounded.ScreenRotation, null, Modifier.size(16.dp)) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LumenPurple.copy(alpha = 0.25f)),
                                        modifier = Modifier.testTag("optics_toggle_flip180")
                                    )
                                    FilterChip(
                                        selected = config.mirrorHorizontal,
                                        onClick = { config = config.copy(mirrorHorizontal = !config.mirrorHorizontal) },
                                        label = { Text("Mirror H") },
                                        leadingIcon = { Icon(Icons.Rounded.Flip, null, Modifier.size(16.dp)) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LumenPurple.copy(alpha = 0.25f)),
                                        modifier = Modifier.testTag("optics_toggle_mirror")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = config.lockMaxBrightness,
                                        onClick = { config = config.copy(lockMaxBrightness = !config.lockMaxBrightness) },
                                        label = { Text("Max Brightness") },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LumenReady.copy(alpha = 0.22f)),
                                        modifier = Modifier.testTag("optics_toggle_brightness")
                                    )
                                    FilterChip(
                                        selected = config.cropToFill,
                                        onClick = { config = config.copy(cropToFill = !config.cropToFill) },
                                        label = { Text(if (config.cropToFill) "Crop Fill" else "Fit Frame") },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LumenPurple.copy(alpha = 0.25f)),
                                        modifier = Modifier.testTag("optics_toggle_crop")
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = LumenSurface),
                            border = BorderStroke(1.dp, LumenBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("4-Corner Keystone & Optical Mask", style = MaterialTheme.typography.titleSmall)
                                    IconButton(
                                        onClick = { config = config.resetOpticalAdjustments() },
                                        modifier = Modifier.testTag("optics_reset_button")
                                    ) {
                                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset warp", tint = LumenPurple)
                                    }
                                }

                                OpticsSliderRow(
                                    label = "Top edge pinch",
                                    valueText = "${(config.keystoneTopInset * 100).toInt()}%",
                                    value = config.keystoneTopInset,
                                    range = -0.22f..0.22f,
                                    onChange = { config = config.copy(keystoneTopInset = it) },
                                    tag = "optics_slider_keystone_top"
                                )
                                OpticsSliderRow(
                                    label = "Bottom edge pinch",
                                    valueText = "${(config.keystoneBottomInset * 100).toInt()}%",
                                    value = config.keystoneBottomInset,
                                    range = -0.22f..0.22f,
                                    onChange = { config = config.copy(keystoneBottomInset = it) },
                                    tag = "optics_slider_keystone_bottom"
                                )
                                OpticsSliderRow(
                                    label = "Left vertical tilt",
                                    valueText = "${(config.keystoneLeftTilt * 100).toInt()}%",
                                    value = config.keystoneLeftTilt,
                                    range = -0.22f..0.22f,
                                    onChange = { config = config.copy(keystoneLeftTilt = it) },
                                    tag = "optics_slider_keystone_left"
                                )
                                OpticsSliderRow(
                                    label = "Right vertical tilt",
                                    valueText = "${(config.keystoneRightTilt * 100).toInt()}%",
                                    value = config.keystoneRightTilt,
                                    range = -0.22f..0.22f,
                                    onChange = { config = config.copy(keystoneRightTilt = it) },
                                    tag = "optics_slider_keystone_right"
                                )
                                OpticsSliderRow(
                                    label = "Black spill-mask border",
                                    valueText = "${(config.matteBorderFraction * 100).toInt()}%",
                                    value = config.matteBorderFraction,
                                    range = 0f..0.20f,
                                    onChange = { config = config.copy(matteBorderFraction = it) },
                                    tag = "optics_slider_matte"
                                )
                            }
                        }
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = LumenSurface),
                            border = BorderStroke(1.dp, LumenBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Tone & Inverse Vignetting", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Slightly darkens the center hotspot to even out cos⁴(θ) corner dimming from single lenses.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LumenMuted
                                )
                                OpticsSliderRow(
                                    label = "Inverse vignette (center trim)",
                                    valueText = "${(config.inverseVignetteStrength * 100).toInt()}%",
                                    value = config.inverseVignetteStrength,
                                    range = 0f..0.70f,
                                    onChange = { config = config.copy(inverseVignetteStrength = it) },
                                    tag = "optics_slider_vignette"
                                )
                                OpticsSliderRow(
                                    label = "Contrast",
                                    valueText = "${"%.2f".format(config.contrast)}×",
                                    value = config.contrast,
                                    range = 0.6f..2.0f,
                                    onChange = { config = config.copy(contrast = it) },
                                    tag = "optics_slider_contrast"
                                )
                                OpticsSliderRow(
                                    label = "Exposure / gamma gain",
                                    valueText = "${"%.2f".format(config.gammaGain)}×",
                                    value = config.gammaGain,
                                    range = 0.6f..1.8f,
                                    onChange = { config = config.copy(gammaGain = it) },
                                    tag = "optics_slider_gamma"
                                )
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OpticsAlignmentPattern.entries.forEach { pat ->
                                val selected = config.pattern == pat
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { config = config.copy(pattern = pat) }
                                        .testTag("optics_pattern_${pat.name.lowercase()}"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (selected) LumenPurple.copy(alpha = 0.16f) else LumenSurface
                                    ),
                                    border = BorderStroke(1.dp, if (selected) LumenPurple else LumenBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.GridOn,
                                            contentDescription = null,
                                            tint = if (selected) LumenPurple else LumenMuted
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pat.label, style = MaterialTheme.typography.titleSmall)
                                            Text(pat.subtitle, style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (selected) {
                                            Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = LumenReady)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        LensCalculatorPanel(
                            defaultDisplayWidthMm = estDisplayWidthMm.coerceIn(45f, 100f),
                            defaultDisplayHeightMm = estDisplayHeightMm.coerceIn(80f, 180f)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showFullscreenStage) {
        FullscreenOpticsStageDialog(
            bitmap = latestBitmap,
            config = config,
            onUpdateConfig = { config = it },
            onDismiss = { showFullscreenStage = false }
        )
    }
}

@Composable
private fun FullscreenOpticsStageDialog(
    bitmap: ImageBitmap?,
    config: OpticsTransformConfig,
    onUpdateConfig: (OpticsTransformConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showHud by remember { mutableStateOf(false) }

    // Keep screen awake & optionally lock window brightness to 100% while in projection box stage
    DisposableEffect(context, config.lockMaxBrightness) {
        val window = context.findActivity()?.window
        val prevBrightness = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (config.lockMaxBrightness) {
                val attrs = window.attributes
                attrs.screenBrightness = 1.0f
                window.attributes = attrs
            }
        }
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val attrs = window.attributes
                attrs.screenBrightness = prevBrightness
                window.attributes = attrs
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { showHud = !showHud }
                .testTag("optics_fullscreen_stage")
        ) {
            ProjectionOpticsCanvas(
                bitmap = bitmap,
                config = config,
                modifier = Modifier.fillMaxSize()
            )

            AnimatedVisibility(
                visible = showHud,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xE0101018),
                    border = BorderStroke(1.dp, LumenBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onUpdateConfig(config.copy(flip180 = !config.flip180)) },
                            modifier = Modifier.testTag("stage_flip_button")
                        ) {
                            Icon(
                                Icons.Rounded.ScreenRotation,
                                contentDescription = "Toggle 180 flip",
                                tint = if (config.flip180) LumenPurple else Color.White
                            )
                        }
                        IconButton(
                            onClick = { onUpdateConfig(config.copy(mirrorHorizontal = !config.mirrorHorizontal)) },
                            modifier = Modifier.testTag("stage_mirror_button")
                        ) {
                            Icon(
                                Icons.Rounded.Flip,
                                contentDescription = "Toggle mirror",
                                tint = if (config.mirrorHorizontal) LumenPurple else Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                val all = OpticsAlignmentPattern.entries
                                val next = all[(all.indexOf(config.pattern) + 1) % all.size]
                                onUpdateConfig(config.copy(pattern = next))
                            },
                            modifier = Modifier.testTag("stage_cycle_pattern_button")
                        ) {
                            Icon(
                                Icons.Rounded.GridOn,
                                contentDescription = "Cycle alignment pattern",
                                tint = if (config.pattern != OpticsAlignmentPattern.NONE) LumenReady else Color.White
                            )
                        }
                        IconButton(
                            onClick = { onUpdateConfig(config.resetOpticalAdjustments()) },
                            modifier = Modifier.testTag("stage_reset_button")
                        ) {
                            Icon(
                                Icons.Rounded.RestartAlt,
                                contentDescription = "Reset warp",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("stage_close_button")
                        ) {
                            Surface(shape = CircleShape, color = Color(0xFF252538)) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Exit stage",
                                    tint = Color.White,
                                    modifier = Modifier.padding(6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun decodeOpticsBitmap(bytes: ByteArray, maxDimension: Int): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / sample > maxDimension) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    } catch (_: Throwable) {
        null
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
