package com.lumen.app.core

/**
 * Shared safety thresholds for rear LED flashlight experiments.
 */
object SafetyPolicy {
    const val MAX_SAFE_BATTERY_TEMP_C = 42.0f
    const val MIN_SAFE_BATTERY_PERCENT = 15
    const val MAX_SINGLE_PULSE_MS = 5000L
    const val MIN_SINGLE_PULSE_MS = 50L
    const val MAX_CONTINUOUS_TORCH_MS = 30_000L
    const val TORCH_POLL_INTERVAL_MS = 1_000L

    fun isBatteryTempSafe(tempCelsius: Float): Boolean = tempCelsius < MAX_SAFE_BATTERY_TEMP_C

    fun isBatteryPercentSafe(percent: Int): Boolean = percent < 0 || percent >= MIN_SAFE_BATTERY_PERCENT

    fun clampPulseMs(durationMs: Long): Long = durationMs.coerceIn(MIN_SINGLE_PULSE_MS, MAX_SINGLE_PULSE_MS)

    fun clampContinuousTorchMs(durationMs: Long): Long =
        durationMs.coerceIn(MIN_SINGLE_PULSE_MS, MAX_CONTINUOUS_TORCH_MS)
}
