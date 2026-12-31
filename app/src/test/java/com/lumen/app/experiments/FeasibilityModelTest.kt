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

    @Test
    fun computeFovDegrees_matchesPinholeFormula() {
        // 5.6 mm sensor width / 4.0 mm focal length -> 2 * atan(0.7) ~= 69.98 deg
        val fov = FeasibilityModel.computeFovDegrees(sensorDimensionMm = 5.6, focalLengthMm = 4.0)
        assertEquals(69.98, fov, 0.2)
        assertEquals(0.0, FeasibilityModel.computeFovDegrees(0.0, 4.0), 0.001)
        assertEquals(0.0, FeasibilityModel.computeFovDegrees(5.6, -1.0), 0.001)
    }

    @Test
    fun validationStagesAndPaths_coverFiveStagesAndFourPaths() {
        val stages = FeasibilityModel.buildValidationStages(hasFlash = true, hasDisplay = true)
        assertEquals(5, stages.size)
        assertEquals(MeasurementProvenance.MEASURED, stages[0].provenance)
        assertEquals(MeasurementProvenance.UNMEASURED, stages[4].provenance)

        val paths = FeasibilityModel.buildPathInvestigations(
            hasRearFlash = true,
            supportsTorchStrength = false,
            screenWidthPx = 1080,
            screenHeightPx = 2280,
            rearFocalLengthMm = 3.8f,
            rearFovDeg = 67.5
        )
        assertEquals(4, paths.size)
        assertEquals("path_a", paths[0].id)
        assertEquals("path_d", paths[3].id)
        assertEquals(OpticalPathVerdict.NOT_CAPABLE, paths[0].verdict)
        assertEquals(OpticalPathVerdict.RECEIVE_ONLY, paths[2].verdict)
        assertTrue(paths[2].measuredFact.contains("67.5"))

        assertEquals(
            com.lumen.app.data.db.ExperimentOutcome.SUCCESSFUL,
            com.lumen.app.data.db.ExperimentOutcome.fromStored("SUCCESSFUL")
        )
        assertEquals(
            com.lumen.app.data.db.ExperimentOutcome.INCONCLUSIVE,
            com.lumen.app.data.db.ExperimentOutcome.fromStored("UNKNOWN_OLD_VALUE")
        )
    }

    @Test
    fun architectureEngine_enforcesHonestStatusesAnd30sSafetyCap() {
        assertEquals(30_000L, SafetyPolicy.clampContinuousTorchMs(120_000L))
        assertEquals(50L, SafetyPolicy.clampContinuousTorchMs(1L))

        val obsClasses = com.lumen.app.data.db.ObservationClass.entries
        assertEquals(1, obsClasses.count { it.countsAsProjection })
        assertTrue(com.lumen.app.data.db.ObservationClass.RECOGNIZABLE_ENLARGED_IMAGE.countsAsProjection)
        assertFalse(com.lumen.app.data.db.ObservationClass.PROJECTED_LIGHT_PATTERN.countsAsProjection)

        val archs = FeasibilityModel.buildArchitectureEvaluations(
            hasRearFlash = true,
            supportsTorchStrength = false,
            screenWidthPx = 1080,
            screenHeightPx = 2280,
            rearFocalLengthMm = 3.5f,
            rearAperture = 2.2f,
            rearFovDeg = 72.0,
            supportsUsbHost = true
        )
        assertEquals(4, archs.size)
        assertTrue(archs.none { it.status == FeasibilityStatus.EXPERIMENTALLY_DEMONSTRATED })
        assertEquals(FeasibilityStatus.PHYSICALLY_INFEASIBLE, archs[0].status) // Path A
        assertEquals(FeasibilityStatus.REQUIRES_ADDITIONAL_HARDWARE, archs[1].status) // Path B
        assertEquals(FeasibilityStatus.PHYSICALLY_INFEASIBLE, archs[2].status) // Path C
        assertEquals(FeasibilityStatus.REQUIRES_ADDITIONAL_HARDWARE, archs[3].status) // Path D
        assertTrue(archs.all { it.missingComponents.isNotBlank() && it.spatialModulation.isNotBlank() })

        val promoted = FeasibilityModel.buildArchitectureEvaluations(
            hasRearFlash = true,
            supportsTorchStrength = false,
            screenWidthPx = 1080,
            screenHeightPx = 2280,
            rearFocalLengthMm = 3.5f,
            rearAperture = 2.2f,
            rearFovDeg = 72.0,
            supportsUsbHost = true,
            demonstratedArchitectureIds = setOf("path_b")
        )
        assertEquals(FeasibilityStatus.EXPERIMENTALLY_DEMONSTRATED, promoted[1].status)
        assertEquals(FeasibilityStatus.PHYSICALLY_INFEASIBLE, promoted[0].status)
    }
}
