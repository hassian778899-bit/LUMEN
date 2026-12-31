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
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.UploadFile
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
import androidx.compose.material3.OutlinedTextField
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
import com.lumen.app.data.ObservationStorage
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.data.db.ExperimentOutcome
import com.lumen.app.data.db.ObservationClass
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
import com.lumen.app.ui.theme.LumenWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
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
    var savedPhotoPath by remember { mutableStateOf("") }
    var analysisResult by remember { mutableStateOf<FrameAnalysisResult?>(null) }
    var photoStatus by remember { mutableStateOf<String?>(null) }
    var observationNotes by remember { mutableStateOf("") }
    var selectedObsClass by remember { mutableStateOf(ObservationClass.BRIGHT_SPOT) }
    var selectedArchId by remember { mutableStateOf("path_a") }
    var selectedSourceLabel by remember { mutableStateOf("Photo Picker Image") }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }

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
                decodeSampledBitmap(context.contentResolver, uri, maxDimension = 800)?.let { scaled ->
                    val stats = CameraFrameAnalyzer.analyzeBitmap(scaled, step = 2)
                    val stored = ObservationStorage.saveObservationBitmap(context, scaled, "wall_pick").orEmpty()
                    Triple(scaled.asImageBitmap(), stats, stored)
                }
            }
            if (loaded != null) {
                pickedPreview = loaded.first
                analysisResult = loaded.second
                savedPhotoPath = loaded.third
                selectedSourceLabel = "Photo Picker Image"
                photoStatus = "Loaded real photo (${loaded.second.width}×${loaded.second.height}). Classify what appeared on the wall below."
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
                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                imageCaptureRef = imageCapture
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
                provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture, analysis)
                bindError = null
            } catch (e: Exception) {
                bindError = e.message ?: "Unable to bind camera."
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun captureWallPhoto() {
        val capture = imageCaptureRef ?: return
        val tempFile = File(context.cacheDir, "capture_${System.currentTimeMillis()}.jpg")
        val opts = ImageCapture.OutputFileOptions.Builder(tempFile).build()
        photoStatus = "Capturing observation photo..."
        photoSavedNote = null
        capture.takePicture(
            opts,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    scope.launch {
                        val loaded = withContext(Dispatchers.IO) {
                            val bmp = decodeSampledFile(tempFile, maxDimension = 800)
                            tempFile.delete()
                            bmp?.let { scaled ->
                                val stats = CameraFrameAnalyzer.analyzeBitmap(scaled, step = 2)
                                val stored = ObservationStorage.saveObservationBitmap(context, scaled, "wall_cam").orEmpty()
                                Triple(scaled.asImageBitmap(), stats, stored)
                            }
                        }
                        if (loaded != null) {
                            pickedPreview = loaded.first
                            analysisResult = loaded.second
                            savedPhotoPath = loaded.third
                            selectedSourceLabel = "Vivo/Phone CameraX Capture"
                            photoStatus = "Captured wall photo (${loaded.second.width}×${loaded.second.height}). Classify what you actually saw below."
                        } else {
                            photoStatus = "Captured file could not be decoded."
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    tempFile.delete()
                    photoStatus = "Capture failed: ${exception.message}"
                }
            }
        )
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
                Text("Camera & Observation Lab", style = MaterialTheme.typography.titleLarge)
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
                                "Camera permission was denied. Enable it in Android App Settings, or import a wall photo via Photo Picker below."
                            } else {
                                "LUMEN needs camera access to preview real sensors, measure luminance, and capture wall observation photos."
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
                        .height(270.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    factory = { previewView }
                )
            }
            item {
                bindError?.let { Text(it, color = LumenError, style = MaterialTheme.typography.bodySmall) }
                Text(
                    "Live Y-plane luminance (relative, NOT lux): ${lastLuma?.let { "%.1f / 255".format(it) } ?: "Sampling..."}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { useRearCamera = !useRearCamera },
                        modifier = Modifier.testTag("camera_switch_lens_button")
                    ) {
                        Text(if (useRearCamera) "Front" else "Rear", color = LumenText)
                    }
                    Button(
                        onClick = { captureWallPhoto() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("camera_capture_wall_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                    ) {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Capture Photo")
                    }
                    OutlinedButton(
                        enabled = lastLuma != null,
                        modifier = Modifier.testTag("camera_log_reading_button"),
                        onClick = {
                            val luma = lastLuma ?: return@OutlinedButton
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
                                        physicalConstraintNote = "Relative CameraX Y-plane luminance only (not calibrated lux).",
                                        conclusion = "Recorded mean Y-plane luminance of ${"%.1f".format(luma)}.",
                                        architectureId = "path_c",
                                        outcomeStatus = ExperimentOutcome.SUCCESSFUL.name
                                    )
                                )
                                savedNote = "Saved camera reading to History."
                            }
                        }
                    ) { Text("Log", color = LumenText) }
                }
                savedNote?.let {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = LumenReady)
                }
            }
        }

        // Wall observation documentation card (works with both CameraX capture and Photo Picker)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Wall Observation Documentation", style = MaterialTheme.typography.titleSmall)
                    Text(
                        photoStatus ?: "Capture a wall photo above or pick one from another camera using Photo Picker. Photos never auto-claim projection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumenMuted
                    )
                    pickedPreview?.let { bitmap ->
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Wall observation photo",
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

                        Text("What actually appeared on the wall?", style = MaterialTheme.typography.labelMedium, color = LumenWarning)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                ObservationClass.BRIGHT_SPOT,
                                ObservationClass.FLASHLIGHT_BEAM,
                                ObservationClass.PROJECTED_LIGHT_PATTERN,
                                ObservationClass.RECOGNIZABLE_ENLARGED_IMAGE
                            ).forEach { obs ->
                                FilterChip(
                                    selected = selectedObsClass == obs,
                                    onClick = { selectedObsClass = obs },
                                    label = { Text(obs.label, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (obs.countsAsProjection) LumenReady.copy(alpha = 0.25f) else LumenWarning.copy(alpha = 0.25f)
                                    ),
                                    modifier = Modifier.testTag("obs_class_${obs.name}")
                                )
                            }
                        }

                        Text("Which architecture was tested?", style = MaterialTheme.typography.labelMedium, color = LumenMuted)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "path_a" to "A: Flash",
                                "path_b" to "B: Display",
                                "path_c" to "C: Camera",
                                "path_d" to "D: Other"
                            ).forEach { (id, label) ->
                                FilterChip(
                                    selected = selectedArchId == id,
                                    onClick = { selectedArchId = id },
                                    label = { Text(label, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LumenPurple.copy(alpha = 0.25f)
                                    ),
                                    modifier = Modifier.testTag("obs_arch_$id")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = observationNotes,
                            onValueChange = { observationNotes = it },
                            label = { Text("Observation notes (distance, room light, lens used)") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("camera_obs_notes_input"),
                            minLines = 2
                        )

                        Button(
                            onClick = {
                                scope.launch {
                                    val params = JSONObject()
                                        .put("width", stats.width)
                                        .put("height", stats.height)
                                        .put("source", selectedSourceLabel)
                                    val metrics = JSONObject()
                                        .put("meanLuminance", stats.meanLuminance)
                                        .put("contrastRatio", stats.contrastRatio)
                                        .put("sharpnessLaplacianVariance", stats.sharpnessLaplacianVariance)
                                    val outcome = if (selectedObsClass.countsAsProjection) {
                                        ExperimentOutcome.SUCCESSFUL
                                    } else {
                                        ExperimentOutcome.INCONCLUSIVE
                                    }
                                    repository.insert(
                                        ExperimentEntity(
                                            timestampMs = System.currentTimeMillis(),
                                            deviceManufacturer = Build.MANUFACTURER,
                                            deviceModel = Build.MODEL,
                                            androidVersion = "Android ${Build.VERSION.RELEASE}",
                                            module = "Wall Observation",
                                            title = "Observation: ${selectedObsClass.label}",
                                            opticalStage = if (selectedObsClass.countsAsProjection) OpticalStage.WALL_PROJECTION.name else OpticalStage.DIFFUSE_ILLUMINATION.name,
                                            dataSource = selectedSourceLabel,
                                            parametersJson = params.toString(),
                                            measurementsJson = metrics.toString(),
                                            physicalConstraintNote = "User-classified wall observation. Photos alone never prove projection without human verification.",
                                            conclusion = "Classified as '${selectedObsClass.label}'. ${observationNotes.trim().ifBlank { "No notes entered." }}",
                                            userObservations = observationNotes.trim(),
                                            outcomeStatus = outcome.name,
                                            observationClass = selectedObsClass.name,
                                            photoPath = savedPhotoPath,
                                            architectureId = selectedArchId
                                        )
                                    )
                                    photoSavedNote = "Saved wall observation & photo to History."
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("camera_save_photo_analysis_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Observation to History")
                        }
                        photoSavedNote?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = LumenReady)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("camera_analyze_photo_button")
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, tint = LumenText)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import Photo (Photo Picker)", color = LumenText)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

private fun decodeSampledFile(file: File, maxDimension: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / sample > maxDimension) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    } catch (_: Throwable) {
        null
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
