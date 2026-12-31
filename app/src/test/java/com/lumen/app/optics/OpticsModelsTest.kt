package com.lumen.app.optics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpticsModelsTest {

    @Test
    fun thinLens_computesAccurateObjectDistanceAndMagnification() {
        // f = 100 mm, di = 1500 mm (150 cm) => 1/do = 1/100 - 1/1500 = 14/1500 => do = 107.14 mm
        val res = ThinLensCalculator.calculate(
            focalLengthMm = 100f,
            wallDistanceCm = 150f,
            lensDiameterMm = 50f,
            displayWidthMm = 68f,
            displayHeightMm = 142f
        )
        assertTrue(res.isValid)
        assertEquals(107.14f, res.objectDistanceMm, 0.2f)
        assertEquals(14.0f, res.magnification, 0.1f)
        assertEquals(2.0f, res.fNumber, 0.01f)
        assertTrue(res.projectedDiagonalInches > 70f)
        assertTrue(res.cornerRelativeLightPct in 1f..100f)
    }

    @Test
    fun thinLens_rejectsWallDistanceAtOrBelowFocalLength() {
        val res = ThinLensCalculator.calculate(
            focalLengthMm = 150f,
            wallDistanceCm = 15f,
            lensDiameterMm = 50f,
            displayWidthMm = 68f,
            displayHeightMm = 142f
        )
        assertFalse(res.isValid)
        assertEquals(0f, res.objectDistanceMm, 0.001f)
    }

    @Test
    fun keystoneQuad_staysBoundedAndConvexUnderExtremeInputs() {
        val extreme = OpticsTransformConfig(
            matteBorderFraction = 0.9f,
            keystoneTopInset = 1.0f,
            keystoneBottomInset = -1.0f,
            keystoneLeftTilt = 1.0f,
            keystoneRightTilt = -1.0f
        )
        val q = extreme.toNormalizedQuad()
        assertEquals(8, q.size)
        // TL.x < TR.x, BL.x < BR.x, TL.y < BL.y, TR.y < BR.y
        assertTrue(q[0] < q[2])
        assertTrue(q[6] < q[4])
        assertTrue(q[1] < q[7])
        assertTrue(q[3] < q[5])
        assertTrue(q.all { it in 0f..1f })
    }

    @Test
    fun resetOpticalAdjustments_preservesOrientationAndPattern() {
        val modified = OpticsTransformConfig(
            flip180 = false,
            mirrorHorizontal = true,
            keystoneTopInset = 0.15f,
            contrast = 1.8f,
            pattern = OpticsAlignmentPattern.RGB_CONVERGENCE
        )
        val reset = modified.resetOpticalAdjustments()
        assertFalse(reset.hasKeystoneAdjustments())
        assertEquals(false, reset.flip180)
        assertEquals(true, reset.mirrorHorizontal)
        assertEquals(OpticsAlignmentPattern.RGB_CONVERGENCE, reset.pattern)
    }

    @Test
    fun colorMatrix_returns20ElementsAndNeutralIdentity() {
        val m = OpticsColorMath.buildColorMatrix(contrast = 1f, gammaGain = 1f)
        assertEquals(20, m.size)
        assertEquals(1f, m[0], 0.001f)
        assertEquals(1f, m[6], 0.001f)
        assertEquals(1f, m[12], 0.001f)
        assertEquals(0f, m[4], 0.001f)
        assertEquals(1f, m[18], 0.001f)
    }
}
