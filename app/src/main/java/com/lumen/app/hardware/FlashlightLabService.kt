package com.lumen.app.hardware

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.lumen.app.core.SafetyPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TorchSafetyState(
    val isSupported: Boolean,
    val supportsStrengthControl: Boolean,
    val maxStrengthLevel: Int,
    val batteryPercent: Int,
    val batteryTempCelsius: Float,
    val isSafeToOperate: Boolean,
    val warningMessage: String?
)

data class IlluminationSessionState(
    val isActive: Boolean = false,
    val elapsedMs: Long = 0L,
    val remainingMs: Long = SafetyPolicy.MAX_CONTINUOUS_TORCH_MS,
    val maxDurationMs: Long = SafetyPolicy.MAX_CONTINUOUS_TORCH_MS,
    val batteryStartPct: Int = -1,
    val batteryCurrentPct: Int = -1,
    val tempStartC: Float = 0f,
    val tempCurrentC: Float = 0f,
    val lastStopReason: String? = null,
    val lastCompletedDurationMs: Long = 0L
)

class FlashlightLabService(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val rearFlashCameraId: String? = findRearFlashCameraId()
    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var sessionJob: Job? = null

    private val _isTorchActive = MutableStateFlow(false)
    val isTorchActive: StateFlow<Boolean> = _isTorchActive.asStateFlow()

    private val _sessionState = MutableStateFlow(IlluminationSessionState())
    val sessionState: StateFlow<IlluminationSessionState> = _sessionState.asStateFlow()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == rearFlashCameraId) {
                _isTorchActive.value = enabled
                if (!enabled && _sessionState.value.isActive && sessionJob?.isActive != true) {
                    _sessionState.value = _sessionState.value.copy(isActive = false)
                }
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == rearFlashCameraId) {
                _isTorchActive.value = false
                if (_sessionState.value.isActive) {
                    stopIlluminationSession("Torch unavailable (camera in use by another component or app)")
                }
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
            !SafetyPolicy.isBatteryPercentSafe(batteryPct) -> "Battery below ${SafetyPolicy.MIN_SAFE_BATTERY_PERCENT}%. Torch locked."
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

        return try {
            if (enabled && strengthLevel != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val chars = manager.getCameraCharacteristics(camId)
                val maxLevel = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                if (maxLevel > 1) {
                    manager.turnOnTorchWithStrengthLevel(camId, strengthLevel.coerceIn(1, maxLevel))
                    return Result.success(Unit)
                }
            }
            manager.setTorchMode(camId, enabled)
            Result.success(Unit)
        } catch (e: CameraAccessException) {
            val reason = when (e.reason) {
                CameraAccessException.CAMERA_IN_USE,
                CameraAccessException.MAX_CAMERAS_IN_USE -> "Rear camera is currently in use. Close Camera preview before activating Illumination Mode."
                CameraAccessException.CAMERA_DISABLED -> "Camera/torch disabled by device policy."
                else -> "Camera2 error (${e.reason}): ${e.message}"
            }
            Result.failure(IllegalStateException(reason, e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Starts an explicitly confirmed Illumination Mode session capped at 30 seconds
     * with live 1-second battery and thermal safety polling.
     */
    fun startIlluminationSession(
        maxDurationMs: Long = SafetyPolicy.MAX_CONTINUOUS_TORCH_MS,
        strengthLevel: Int? = null,
        onFinished: (IlluminationSessionState) -> Unit = {}
    ): Result<Unit> {
        val clampedMax = SafetyPolicy.clampContinuousTorchMs(maxDurationMs)
        val startSafety = inspectSafetyState()
        if (!startSafety.isSafeToOperate) {
            return Result.failure(IllegalStateException(startSafety.warningMessage ?: "Unsafe torch state."))
        }

        stopIlluminationSession("Restarted session")

        val onRes = setTorchEnabled(true, strengthLevel)
        if (onRes.isFailure) return onRes

        val startedAt = System.currentTimeMillis()
        _sessionState.value = IlluminationSessionState(
            isActive = true,
            elapsedMs = 0L,
            remainingMs = clampedMax,
            maxDurationMs = clampedMax,
            batteryStartPct = startSafety.batteryPercent,
            batteryCurrentPct = startSafety.batteryPercent,
            tempStartC = startSafety.batteryTempCelsius,
            tempCurrentC = startSafety.batteryTempCelsius,
            lastStopReason = null
        )

        sessionJob = sessionScope.launch {
            var stopReason = "Reached ${clampedMax / 1000L}s automatic safety cutoff"
            try {
                while (true) {
                    delay(SafetyPolicy.TORCH_POLL_INTERVAL_MS)
                    val elapsed = System.currentTimeMillis() - startedAt
                    val current = inspectSafetyState()
                    val remaining = (clampedMax - elapsed).coerceAtLeast(0L)
                    _sessionState.value = _sessionState.value.copy(
                        elapsedMs = elapsed,
                        remainingMs = remaining,
                        batteryCurrentPct = current.batteryPercent,
                        tempCurrentC = current.batteryTempCelsius
                    )
                    if (!current.isSafeToOperate) {
                        stopReason = current.warningMessage ?: "Safety cutoff triggered"
                        break
                    }
                    if (elapsed >= clampedMax) {
                        break
                    }
                }
            } catch (_: CancellationException) {
                stopReason = _sessionState.value.lastStopReason ?: "Stopped by user"
            } finally {
                setTorchEnabled(false)
                val endSafety = inspectSafetyState()
                val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
                val finalState = _sessionState.value.copy(
                    isActive = false,
                    elapsedMs = elapsed,
                    remainingMs = 0L,
                    batteryCurrentPct = endSafety.batteryPercent,
                    tempCurrentC = endSafety.batteryTempCelsius,
                    lastStopReason = stopReason,
                    lastCompletedDurationMs = elapsed
                )
                _sessionState.value = finalState
                onFinished(finalState)
            }
        }
        return Result.success(Unit)
    }

    fun stopIlluminationSession(reason: String = "Emergency OFF pressed") {
        _sessionState.value = _sessionState.value.copy(lastStopReason = reason)
        sessionJob?.cancel()
        sessionJob = null
        setTorchEnabled(false)
        if (_sessionState.value.isActive) {
            val endSafety = inspectSafetyState()
            _sessionState.value = _sessionState.value.copy(
                isActive = false,
                remainingMs = 0L,
                batteryCurrentPct = endSafety.batteryPercent,
                tempCurrentC = endSafety.batteryTempCelsius,
                lastStopReason = reason
            )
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
