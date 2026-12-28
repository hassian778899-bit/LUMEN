package com.lumen.app.hardware

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.lumen.app.core.SafetyPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TorchSafetyState(
    val isSupported: Boolean,
    val supportsStrengthControl: Boolean,
    val maxStrengthLevel: Int,
    val batteryPercent: Int,
    val batteryTempCelsius: Float,
    val isSafeToOperate: Boolean,
    val warningMessage: String?
)

class FlashlightLabService(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val rearFlashCameraId: String? = findRearFlashCameraId()

    private val _isTorchActive = MutableStateFlow(false)
    val isTorchActive: StateFlow<Boolean> = _isTorchActive.asStateFlow()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == rearFlashCameraId) {
                _isTorchActive.value = enabled
            }
        }
    }

    init {
        try {
            cameraManager?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
        }
    }

    private fun findRearFlashCameraId(): String? {
        val manager = cameraManager ?: return null
        return try {
            manager.cameraIdList.firstOrNull { id ->
                val chars = manager.getCameraCharacteristics(id)
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                isBack && hasFlash
            }
        } catch (_: Exception) {
            null
        }
    }

    fun inspectSafetyState(): TorchSafetyState {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10f

        val manager = cameraManager
        val camId = rearFlashCameraId
        var maxStrength = 1
        var supportsStrength = false
        if (manager != null && camId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val chars = manager.getCameraCharacteristics(camId)
                maxStrength = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                supportsStrength = maxStrength > 1
            } catch (_: Exception) {
                maxStrength = 1
                supportsStrength = false
            }
        }

        val warning = when {
            manager == null || camId == null -> "No rear LED flash detected on this handset or emulator."
            !SafetyPolicy.isBatteryPercentSafe(batteryPct) -> "Battery below ${SafetyPolicy.MIN_SAFE_BATTERY_PERCENT}%. Pulse locked."
            !SafetyPolicy.isBatteryTempSafe(tempC) -> "Battery temp ${tempC}°C exceeds ${SafetyPolicy.MAX_SAFE_BATTERY_TEMP_C}°C limit."
            else -> null
        }

        return TorchSafetyState(
            isSupported = manager != null && camId != null,
            supportsStrengthControl = supportsStrength,
            maxStrengthLevel = maxStrength,
            batteryPercent = batteryPct,
            batteryTempCelsius = tempC,
            isSafeToOperate = warning == null,
            warningMessage = warning
        )
    }

    fun setTorchEnabled(enabled: Boolean, strengthLevel: Int? = null): Result<Unit> {
        val manager = cameraManager
            ?: return Result.failure(IllegalStateException("Camera service unavailable."))
        val camId = rearFlashCameraId
            ?: return Result.failure(IllegalStateException("Rear LED flashlight unavailable."))

        if (enabled) {
            val safety = inspectSafetyState()
            if (!safety.isSafeToOperate) {
                return Result.failure(IllegalStateException(safety.warningMessage ?: "Unsafe torch state."))
            }
        }

        return runCatching {
            if (enabled && strengthLevel != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val chars = manager.getCameraCharacteristics(camId)
                val maxLevel = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                if (maxLevel > 1) {
                    manager.turnOnTorchWithStrengthLevel(camId, strengthLevel.coerceIn(1, maxLevel))
                    return@runCatching
                }
            }
            manager.setTorchMode(camId, enabled)
        }
    }

    suspend fun runTimedPulse(durationMs: Long, strengthLevel: Int? = null): Result<Long> {
        val clampedDuration = SafetyPolicy.clampPulseMs(durationMs)
        val started = System.currentTimeMillis()
        val onResult = setTorchEnabled(true, strengthLevel)
        if (onResult.isFailure) return Result.failure(onResult.exceptionOrNull()!!)

        return try {
            delay(clampedDuration)
            Result.success(System.currentTimeMillis() - started)
        } finally {
            setTorchEnabled(false)
        }
    }
}
