package com.lumen.app.experiments

import com.lumen.app.core.OpticalStage
import com.lumen.app.core.RuntimeEnvironment
import com.lumen.app.core.SafetyPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeasibilityModelTest {

    @Test
    fun inverseSquareLux_decaysQuadratically() {
        val luxAt1m = FeasibilityModel.calculateInverseSquareLux(candela = 20.0, distanceMeters = 1.0)
        val luxAt2m = FeasibilityModel.calculateInverseSquareLux(candela = 20.0, distanceMeters = 2.0)
        assertEquals(20.0, luxAt1m, 0.001)
        assertEquals(5.0, luxAt2m, 0.001)
    }

    @Test
    fun unfocusedDisplayLux_isVeryLowAtOneMeter() {
        val lux = FeasibilityModel.estimateUnfocusedDisplayLux(
            luminanceNits = 450.0,
            widthMeters = 0.068,
            heightMeters = 0.144,
            distanceMeters = 1.0
        )
        assertTrue(lux > 4.0 && lux < 5.0)
    }

    @Test
    fun safetyPolicy_enforcesLimits() {
        assertTrue(SafetyPolicy.isBatteryTempSafe(35.0f))
        assertFalse(SafetyPolicy.isBatteryTempSafe(42.0f))
        assertTrue(SafetyPolicy.isBatteryPercentSafe(15))
        assertFalse(SafetyPolicy.isBatteryPercentSafe(14))
        assertEquals(5000L, SafetyPolicy.clampPulseMs(12000L))
        assertEquals(50L, SafetyPolicy.clampPulseMs(10L))
    }

    @Test
    fun runtimeEnvironment_distinguishesEmulatorFromPhysicalVivo() {
        val emulator = RuntimeEnvironment.isLikelyEmulator(
            fingerprint = "google/sdk_gphone64_x86_64/emu64xa:15/...",
            model = "sdk_gphone64_x86_64",
            manufacturer = "Google",
            brand = "google",
            device = "emu64xa",
            product = "sdk_gphone64_x86_64",
            hardware = "ranchu"
        )
        val vivo = RuntimeEnvironment.isLikelyEmulator(
            fingerprint = "vivo/1726/1726:8.1.0/O11019/...",
            model = "vivo 1726",
            manufacturer = "vivo",
            brand = "vivo",
            device = "1726",
            product = "1726",
            hardware = "qcom"
        )
        assertTrue(emulator)
        assertFalse(vivo)
        assertEquals("DIFFUSE_ILLUMINATION", OpticalStage.DIFFUSE_ILLUMINATION.name)
    }
}
