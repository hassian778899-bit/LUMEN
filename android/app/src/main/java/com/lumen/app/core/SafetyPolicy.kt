package com.lumen.app.core

/**
 * Shared safety thresholds for rear LED flashlight experiments.
 */
object SafetyPolicy {
    const val MAX_SAFE_BATTERY_TEMP_C = 42.0f
    const val MIN_SAFE_BATTERY_PERCENT = 15
    const val MAX_SINGLE_PULSE_MS = 5000L
    const val MIN_SINGLE_PULSE_MS = 50L

    fun isBatteryTempSafe(tempCelsius: Float): Boolean = tempCelsius < MAX_SAFE_BATTERY_TEMP_C

    fun isBatteryPercentSafe(percent: Int): Boolean = percent < 0 || percent >= MIN_SAFE_BATTERY_PERCENT

    fun clampPulseMs(durationMs: Long): Long = durationMs.coerceIn(MIN_SINGLE_PULSE_MS, MAX_SINGLE_PULSE_MS)
}
