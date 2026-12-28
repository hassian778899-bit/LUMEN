package com.lumen.app.camera

import android.Manifest
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lumen.app.core.OpticalStage
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBlack
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenDim
import com.lumen.app.ui.theme.LumenError
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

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
    var permissionDenied by remember { mutableStateOf(false) }
    var useRearCamera by remember { mutableStateOf(true) }
    var bindError by remember { mutableStateOf<String?>(null) }
    var savedNote by remember { mutableStateOf<String?>(null) }
    var photoSavedNote by remember { mutableStateOf<String?>(null) }
    var lastLuma by remember { mutableStateOf<Double?>(null) }
    var pickedPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var analysisResult by remember { mutableStateOf<FrameAnalysisResult?>(null) }
    var photoStatus by remember { mutableStateOf<String?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    val previewView = remember(context) { PreviewView(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val scope = rememberCoroutineScope()

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        photoSavedNote = null
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                decodeSampledBitmap(context.contentResolver, uri, maxDimension = 640)?.let { scaled ->
                    val stats = CameraFrameAnalyzer.analyzeBitmap(scaled, step = 2)
                    Pair(scaled.asImageBitmap(), stats)
                }
            }
            if (loaded != null) {
                pickedPreview = loaded.first
                analysisResult = loaded.second
                photoStatus = "Analyzed real image (${loaded.second.width}×${loaded.second.height})"
            } else {
                photoStatus = "Unable to decode selected image."
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraProviderRef?.unbindAll() }
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(hasPermission, useRearCamera) {
        if (!hasPermission) return@LaunchedEffect
        lastLuma = null
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val provider = future.get()
                cameraProviderRef = provider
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
                        it.setAnalyzer(analysisExecutor) { image ->
                            try {
                                val sample = CameraFrameAnalyzer.sampleYPlaneLuminance(image.planes[0].buffer)
                                if (sample != null) {
                                    lastLuma = sample
                                }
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("camera_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
                }
                Text("Camera Laboratory", style = MaterialTheme.typography.titleLarge)
            }
        }

        if (!hasPermission) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = LumenSurface),
                    border = BorderStroke(1.dp, LumenBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Camera permission needed", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (permissionDenied) {
                                "Camera permission was denied. Enable it in Android App Settings, or analyze a saved photo below."
                            } else {
                                "LUMEN needs camera access to preview your real front/rear sensors and measure actual frame luminance."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (permissionDenied) LumenError else LumenMuted
                        )
                        Button(
                            onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.testTag("camera_allow_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                        ) { Text("Allow Camera") }
                    }
                }
            }
        } else {
            item {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    factory = { previewView }
                )
            }
            item {
                bindError?.let { Text(it, color = LumenError, style = MaterialTheme.typography.bodySmall) }
                Text(
                    "Live Y-plane luminance: ${lastLuma?.let { "%.1f / 255".format(it) } ?: "Sampling..."}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { useRearCamera = !useRearCamera },
                        modifier = Modifier.testTag("camera_switch_lens_button")
                    ) {
                        Text(if (useRearCamera) "Switch Front" else "Switch Rear", color = LumenText)
                    }
                    Button(
                        enabled = lastLuma != null,
                        modifier = Modifier.testTag("camera_log_reading_button"),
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
                savedNote?.let {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = LumenReady)
                }
            }
        }

        // Zero-permission Photo Picker image analysis
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Image Frame Analysis", style = MaterialTheme.typography.titleSmall)
                    Text(
                        photoStatus ?: "Pick any real photo using Android Photo Picker to compute luminance, contrast ratio, and sharpness.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    pickedPreview?.let { bitmap ->
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Selected image for optical analysis",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    analysisResult?.let { stats ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(Modifier.weight(1f), "Luma", "%.1f".format(stats.meanLuminance))
                            MetricTile(Modifier.weight(1f), "Contrast", "%.1f:1".format(stats.contrastRatio))
                            MetricTile(Modifier.weight(1f), "Sharp", "%.0f".format(stats.sharpnessLaplacianVariance))
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val params = JSONObject()
                                        .put("width", stats.width)
                                        .put("height", stats.height)
                                    val metrics = JSONObject()
                                        .put("meanLuminance", stats.meanLuminance)
                                        .put("contrastRatio", stats.contrastRatio)
                                        .put("sharpnessLaplacianVariance", stats.sharpnessLaplacianVariance)
                                    repository.insert(
                                        ExperimentEntity(
                                            timestampMs = System.currentTimeMillis(),
                                            deviceManufacturer = Build.MANUFACTURER,
                                            deviceModel = Build.MODEL,
                                            androidVersion = "Android ${Build.VERSION.RELEASE}",
                                            module = "Camera",
                                            title = "Image Frame Analysis (${stats.width}×${stats.height})",
                                            opticalStage = OpticalStage.CAMERA_CAPTURE.name,
                                            dataSource = "Photo Picker Image",
                                            parametersJson = params.toString(),
                                            measurementsJson = metrics.toString(),
                                            physicalConstraintNote = "Computed locally from decoded image luminance.",
                                            conclusion = "Luma ${"%.1f".format(stats.meanLuminance)}, contrast ${"%.1f:1".format(stats.contrastRatio)}, sharpness ${"%.0f".format(stats.sharpnessLaplacianVariance)}."
                                        )
                                    )
                                    photoSavedNote = "Saved image analysis to History."
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("camera_save_photo_analysis_button")
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, tint = LumenText)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Analysis to History", color = LumenText)
                        }
                        photoSavedNote?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = LumenReady)
                        }
                    }
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("camera_analyze_photo_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Analyze Real Image")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

private fun decodeSampledBitmap(
    resolver: ContentResolver,
    uri: Uri,
    maxDimension: Int
): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null

        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null

        var sample = 1
        while (longest / sample > maxDimension) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val decodedLongest = max(decoded.width, decoded.height)
        if (decodedLongest > maxDimension) {
            val ratio = maxDimension.toFloat() / decodedLongest.toFloat()
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * ratio).roundToInt().coerceAtLeast(1),
                (decoded.height * ratio).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            decoded
        }
    } catch (_: Throwable) {
        null
    }
}

@Composable
private fun MetricTile(modifier: Modifier, label: String, value: String) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = LumenBlack,
        border = BorderStroke(1.dp, LumenBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = LumenDim)
            Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono), color = LumenText)
        }
    }
}
