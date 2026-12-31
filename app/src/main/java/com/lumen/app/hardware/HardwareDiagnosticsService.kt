package com.lumen.app.hardware

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import com.lumen.app.connectivity.LocalNetworkInspector
import com.lumen.app.connectivity.NetworkDiagnosticsInfo
import com.lumen.app.core.RuntimeEnvironment
import com.lumen.app.experiments.FeasibilityModel

data class CameraHardwareInfo(
    val cameraId: String,
    val lensFacing: String,
    val hasFlash: Boolean,
    val hardwareLevel: String,
    val supportsTorchStrength: Boolean,
    val maxTorchStrengthLevel: Int?,
    val focalLengthsMm: List<Float> = emptyList(),
    val apertures: List<Float> = emptyList(),
    val sensorPhysicalWidthMm: Float? = null,
    val sensorPhysicalHeightMm: Float? = null,
    val pixelArrayWidth: Int? = null,
    val pixelArrayHeight: Int? = null,
    val horizontalFovDeg: Double? = null,
    val verticalFovDeg: Double? = null,
    val aeFpsRanges: List<String> = emptyList(),
    val minFocusDistanceDiopters: Float? = null,
    val hyperfocalDistanceDiopters: Float? = null,
    val opticalStabilizationAvailable: Boolean = false
)

data class SensorHardwareInfo(
    val name: String,
    val vendor: String,
    val typeName: String,
    val maxRange: Float,
    val resolution: Float
)

data class DeviceDiagnosticsReport(
    val manufacturer: String,
    val model: String,
    val brand: String,
    val androidRelease: String,
    val sdkInt: Int,
    val isEmulator: Boolean,
    val environmentLabel: String,
    val primaryAbi: String,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val densityDpi: Int,
    val refreshRateHz: Float,
    val hasRearFlash: Boolean,
    val supportsUsbHost: Boolean,
    val hasBluetooth: Boolean,
    val cameras: List<CameraHardwareInfo>,
    val sensors: List<SensorHardwareInfo>,
    val networkInfo: NetworkDiagnosticsInfo? = null,
    val physicalPlacementNote: String = "Physical millimeter spacing between rear LED flash, rear camera lens, and front display is NOT exposed by Android Camera2/DisplayManager APIs.",
    val projectionRealityNote: String
)

class HardwareDiagnosticsService(
    private val context: Context,
    private val networkInspector: LocalNetworkInspector = LocalNetworkInspector(context)
) {

    fun collectRealDiagnostics(): DeviceDiagnosticsReport {
        val runtime = RuntimeEnvironment.detect()
        val (widthPx, heightPx, densityDpi, refreshRate) = readDisplayMetrics()
        val cameras = inspectCameras()
        val sensors = inspectSensors()
        val network = runCatching { networkInspector.collectNetworkInfo() }.getOrNull()
        val pm = context.packageManager

        return DeviceDiagnosticsReport(
            manufacturer = runtime.manufacturer,
            model = runtime.model,
            brand = Build.BRAND,
            androidRelease = runtime.androidRelease,
            sdkInt = runtime.sdkInt,
            isEmulator = runtime.isEmulator,
            environmentLabel = runtime.environmentLabel,
            primaryAbi = runtime.primaryAbi,
            screenWidthPx = widthPx,
            screenHeightPx = heightPx,
            densityDpi = densityDpi,
            refreshRateHz = refreshRate,
            hasRearFlash = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) || cameras.any { it.hasFlash },
            supportsUsbHost = pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST),
            hasBluetooth = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH),
            cameras = cameras,
            sensors = sensors,
            networkInfo = network,
            projectionRealityNote = "A smartphone rear LED flashlight lacks a Spatial Light Modulator (SLM) and projection optics. It outputs diffuse light only and cannot project full-color video through software alone."
        )
    }

    private data class DisplayInfo(
        val widthPx: Int,
        val heightPx: Int,
        val densityDpi: Int,
        val refreshRateHz: Float
    )

    private fun readDisplayMetrics(): DisplayInfo {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return DisplayInfo(0, 0, context.resources.displayMetrics.densityDpi, 60f)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            val density = context.resources.displayMetrics.densityDpi
            val refresh = runCatching { context.display.refreshRate }.getOrNull() ?: 60f
            DisplayInfo(bounds.width(), bounds.height(), density, refresh)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            val display = windowManager.defaultDisplay
            @Suppress("DEPRECATION")
            display?.getRealMetrics(metrics)
            DisplayInfo(
                widthPx = metrics.widthPixels,
                heightPx = metrics.heightPixels,
                densityDpi = metrics.densityDpi,
                refreshRateHz = display?.refreshRate ?: 60f
            )
        }
    }

    /**
     * Reads Camera2 static metadata only — never opens the camera or activates the flashlight.
     */
    private fun inspectCameras(): List<CameraHardwareInfo> {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return emptyList()
        val ids = try {
            manager.cameraIdList
        } catch (_: Exception) {
            return emptyList()
        }
        return ids.mapNotNull { id ->
            try {
                val chars = manager.getCameraCharacteristics(id)
                val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
                    CameraCharacteristics.LENS_FACING_BACK -> "Rear"
                    CameraCharacteristics.LENS_FACING_FRONT -> "Front"
                    CameraCharacteristics.LENS_FACING_EXTERNAL -> "External"
                    else -> "Unknown"
                }
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val level = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                    else -> "UNKNOWN"
                }
                val maxLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL)
                } else {
                    null
                }
                val supportsStrength = (maxLevel ?: 1) > 1

                val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList().orEmpty()
                val apertures = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.toList().orEmpty()
                val physSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                val primaryFocal = focalLengths.firstOrNull()?.toDouble()
                val hFov = if (physSize != null && primaryFocal != null && primaryFocal > 0.0) {
                    FeasibilityModel.computeFovDegrees(physSize.width.toDouble(), primaryFocal)
                } else null
                val vFov = if (physSize != null && primaryFocal != null && primaryFocal > 0.0) {
                    FeasibilityModel.computeFovDegrees(physSize.height.toDouble(), primaryFocal)
                } else null
                val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                    ?.map { "[${it.lower},${it.upper}]" }
                    .orEmpty()
                val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
                val hyperfocal = chars.get(CameraCharacteristics.LENS_INFO_HYPERFOCAL_DISTANCE)
                val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
                val hasOis = oisModes?.any { it == CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON } == true

                CameraHardwareInfo(
                    cameraId = id,
                    lensFacing = facing,
                    hasFlash = hasFlash,
                    hardwareLevel = level,
                    supportsTorchStrength = supportsStrength,
                    maxTorchStrengthLevel = maxLevel,
                    focalLengthsMm = focalLengths,
                    apertures = apertures,
                    sensorPhysicalWidthMm = physSize?.width,
                    sensorPhysicalHeightMm = physSize?.height,
                    pixelArrayWidth = pixelArray?.width,
                    pixelArrayHeight = pixelArray?.height,
                    horizontalFovDeg = hFov,
                    verticalFovDeg = vFov,
                    aeFpsRanges = fpsRanges,
                    minFocusDistanceDiopters = minFocus,
                    hyperfocalDistanceDiopters = hyperfocal,
                    opticalStabilizationAvailable = hasOis
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun inspectSensors(): List<SensorHardwareInfo> {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return emptyList()
        return sensorManager.getSensorList(Sensor.TYPE_ALL).map { sensor ->
            SensorHardwareInfo(
                name = sensor.name,
                vendor = sensor.vendor,
                typeName = sensor.stringType.ifBlank { "type_${sensor.type}" },
                maxRange = sensor.maximumRange,
                resolution = sensor.resolution
            )
        }
    }
}
