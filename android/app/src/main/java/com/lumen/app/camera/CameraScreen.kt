package com.lumen.app.camera

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lumen.app.core.OpticalStage
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenError
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun CameraScreen(
    repository: ExperimentRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var useRearCamera by remember { mutableStateOf(true) }
    var bindError by remember { mutableStateOf<String?>(null) }
    var savedNote by remember { mutableStateOf<String?>(null) }
    var lastLuma by remember { mutableStateOf<Double?>(null) }
    val previewView = remember(context) { PreviewView(context) }
    val scope = rememberCoroutineScope()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }

    androidx.compose.runtime.DisposableEffect(context) {
        onDispose {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        }
    }

    LaunchedEffect(hasPermission, useRearCamera) {
        if (!hasPermission) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val provider = future.get()
                val selector = if (useRearCamera) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                if (!provider.hasCamera(selector)) {
                    provider.unbindAll()
                    bindError = "Selected ${if (useRearCamera) "rear" else "front"} camera is unavailable on this device or emulator."
                    return@addListener
                }
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build().also {
                        it.setAnalyzer(ContextCompat.getMainExecutor(context)) { image ->
                            try {
                                lastLuma = CameraFrameAnalyzer.sampleYPlaneLuminance(image.planes[0].buffer)
                            } finally {
                                image.close()
                            }
                        }
                    }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                bindError = null
            } catch (e: Exception) {
                bindError = e.message ?: "Unable to bind camera."
            }
        }, ContextCompat.getMainExecutor(context))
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
            Text("Camera Laboratory", style = MaterialTheme.typography.titleLarge)
        }

        if (!hasPermission) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Camera permission needed", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "LUMEN needs camera access to preview your real front/rear sensors and measure actual frame luminance.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        onClick = { launcher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                    ) { Text("Allow Camera") }
                }
            }
        } else {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp),
                factory = { previewView }
            )
            bindError?.let { Text(it, color = LumenError, style = MaterialTheme.typography.bodySmall) }
            Text(
                "Live Y-plane luminance: ${lastLuma?.let { "%.1f / 255".format(it) } ?: "Sampling..."}",
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { useRearCamera = !useRearCamera }) {
                    Text(if (useRearCamera) "Switch Front" else "Switch Rear", color = LumenText)
                }
                Button(
                    enabled = lastLuma != null,
                    onClick = {
                        val luma = lastLuma ?: return@Button
                        scope.launch {
                            val metrics = JSONObject().put("meanYLuma", luma)
                            val params = JSONObject().put("lens", if (useRearCamera) "rear" else "front")
                            repository.insert(
                                ExperimentEntity(
                                    timestampMs = System.currentTimeMillis(),
                                    deviceManufacturer = Build.MANUFACTURER,
                                    deviceModel = Build.MODEL,
                                    androidVersion = "Android ${Build.VERSION.RELEASE}",
                                    module = "Camera",
                                    title = "Camera Y-Luma Sample",
                                    opticalStage = OpticalStage.CAMERA_CAPTURE.name,
                                    dataSource = "Physical Device API",
                                    parametersJson = params.toString(),
                                    measurementsJson = metrics.toString(),
                                    physicalConstraintNote = "Measured live from CameraX Y-plane buffer.",
                                    conclusion = "Recorded mean Y-plane luminance of ${"%.1f".format(luma)}."
                                )
                            )
                            savedNote = "Saved camera reading to History."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                ) { Text("Log Reading") }
            }
            savedNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LumenPurple) }
        }
    }
}
