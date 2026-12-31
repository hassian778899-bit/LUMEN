package com.lumen.app.optics

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Optical calibration patterns rendered through the same 4-corner homography,
 * flip/mirror, matte mask, and inverse-vignetting pipeline as the live stream.
 */
enum class OpticsAlignmentPattern(val label: String, val subtitle: String) {
    NONE("Live Stream", "Laptop video feed from Wi-Fi / USB"),
    CROSSHAIR("Focus Crosshair", "Center reticle, concentric rings & corner fiducials"),
    CHECKERBOARD("ANSI Grid", "8x6 high-contrast grid for distortion & focus"),
    RGB_CONVERGENCE("RGB Lines", "Chromatic aberration & doublet lens alignment"),
    RESOLUTION_BARS("Sharpness Bars", "Horizontal & vertical line-pair focus sweeps")
}

/**
 * Immutable configuration for the Screen + External Lens optical prep pipeline.
 */
data class OpticsTransformConfig(
    val flip180: Boolean = true,
    val mirrorHorizontal: Boolean = false,
    val cropToFill: Boolean = false,
    val lockMaxBrightness: Boolean = true,
    val matteBorderFraction: Float = 0.06f,
    val keystoneTopInset: Float = 0f,
    val keystoneBottomInset: Float = 0f,
    val keystoneLeftTilt: Float = 0f,
    val keystoneRightTilt: Float = 0f,
    val contrast: Float = 1.15f,
    val gammaGain: Float = 1.0f,
    val inverseVignetteStrength: Float = 0.25f,
    val pattern: OpticsAlignmentPattern = OpticsAlignmentPattern.NONE
) {
    /**
     * Computes normalized [0..1] destination quad corners in order:
     * (TL.x, TL.y, TR.x, TR.y, BR.x, BR.y, BL.x, BL.y)
     * clamped so the polygon remains strictly convex and non-degenerate.
     */
    fun toNormalizedQuad(): FloatArray {
        val margin = matteBorderFraction.coerceIn(0f, 0.22f)
        val left = margin
        val right = 1f - margin
        val top = margin
        val bottom = 1f - margin
        val spanW = right - left
        val spanH = bottom - top

        val topInsetPx = (keystoneTopInset.coerceIn(-0.25f, 0.25f)) * spanW
        val bottomInsetPx = (keystoneBottomInset.coerceIn(-0.25f, 0.25f)) * spanW
        val leftTiltPx = (keystoneLeftTilt.coerceIn(-0.25f, 0.25f)) * spanH
        val rightTiltPx = (keystoneRightTilt.coerceIn(-0.25f, 0.25f)) * spanH

        var tlX = (left + topInsetPx).coerceIn(0.01f, 0.45f)
        var trX = (right - topInsetPx).coerceIn(0.55f, 0.99f)
        var brX = (right - bottomInsetPx).coerceIn(0.55f, 0.99f)
        var blX = (left + bottomInsetPx).coerceIn(0.01f, 0.45f)

        var tlY = (top + leftTiltPx).coerceIn(0.01f, 0.45f)
        var blY = (bottom - leftTiltPx).coerceIn(0.55f, 0.99f)
        var trY = (top + rightTiltPx).coerceIn(0.01f, 0.45f)
        var brY = (bottom - rightTiltPx).coerceIn(0.55f, 0.99f)

        // Ensure minimum separation
        if (trX - tlX < 0.1f) { tlX = 0.45f; trX = 0.55f }
        if (brX - blX < 0.1f) { blX = 0.45f; brX = 0.55f }
        if (blY - tlY < 0.1f) { tlY = 0.45f; blY = 0.55f }
        if (brY - trY < 0.1f) { trY = 0.45f; brY = 0.55f }

        return floatArrayOf(
            tlX, tlY,
            trX, trY,
            brX, brY,
            blX, blY
        )
    }

    fun hasKeystoneAdjustments(): Boolean =
        keystoneTopInset != 0f ||
            keystoneBottomInset != 0f ||
            keystoneLeftTilt != 0f ||
            keystoneRightTilt != 0f

    fun resetOpticalAdjustments(): OpticsTransformConfig = copy(
        keystoneTopInset = 0f,
        keystoneBottomInset = 0f,
        keystoneLeftTilt = 0f,
        keystoneRightTilt = 0f,
        matteBorderFraction = 0.06f,
        contrast = 1.15f,
        gammaGain = 1.0f,
        inverseVignetteStrength = 0.25f
    )
}

/**
 * Pure JVM helper generating a 4x5 Android ColorMatrix array for contrast & exposure gain.
 * Row-major 20-element float array compatible with android.graphics.ColorMatrix(floatArray).
 */
object OpticsColorMath {
    fun buildColorMatrix(contrast: Float, gammaGain: Float): FloatArray {
        val c = contrast.coerceIn(0.5f, 2.2f)
        val g = gammaGain.coerceIn(0.5f, 2.2f)
        val scale = c * g
        val translate = (-0.5f * c + 0.5f) * 255f
        return floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    }
}

/**
 * Result of the Gaussian thin-lens calculation: 1/f = 1/do + 1/di
 */
data class ThinLensResult(
    val isValid: Boolean,
    val focalLengthMm: Float,
    val wallDistanceCm: Float,
    val lensDiameterMm: Float,
    val objectDistanceMm: Float,
    val magnification: Float,
    val projectedWidthCm: Float,
    val projectedHeightCm: Float,
    val projectedDiagonalInches: Float,
    val throwRatio: Float,
    val fNumber: Float,
    val halfFieldAngleDeg: Float,
    val cornerRelativeLightPct: Float,
    val note: String
)

object ThinLensCalculator {
    fun calculate(
        focalLengthMm: Float,
        wallDistanceCm: Float,
        lensDiameterMm: Float,
        displayWidthMm: Float,
        displayHeightMm: Float
    ): ThinLensResult {
        val f = focalLengthMm.coerceAtLeast(10f)
        val diMm = (wallDistanceCm * 10f).coerceAtLeast(10f)
        val d = lensDiameterMm.coerceAtLeast(5f)
        val wMm = displayWidthMm.coerceAtLeast(10f)
        val hMm = displayHeightMm.coerceAtLeast(10f)
        val fNum = f / d

        if (diMm <= f + 1f) {
            return ThinLensResult(
                isValid = false,
                focalLengthMm = f,
                wallDistanceCm = wallDistanceCm,
                lensDiameterMm = d,
                objectDistanceMm = 0f,
                magnification = 0f,
                projectedWidthCm = 0f,
                projectedHeightCm = 0f,
                projectedDiagonalInches = 0f,
                throwRatio = 0f,
                fNumber = fNum,
                halfFieldAngleDeg = 0f,
                cornerRelativeLightPct = 0f,
                note = "Wall distance must exceed the lens focal length (${(f / 10f).toInt()} cm+) to form a real image."
            )
        }

        // 1/do = 1/f - 1/di
        val doMm = 1f / ((1f / f) - (1f / diMm))
        val mag = diMm / doMm
        val projWCm = (wMm * mag) / 10f
        val projHCm = (hMm * mag) / 10f
        val diagCm = sqrt(projWCm * projWCm + projHCm * projHCm)
        val diagInches = diagCm / 2.54f
        val throwRatio = if (projWCm > 0f) wallDistanceCm / projWCm else 0f

        // Natural cos^4(theta) corner illumination falloff across the display half-diagonal
        val halfDiagMm = sqrt(wMm * wMm + hMm * hMm) / 2f
        val thetaRad = atan(halfDiagMm / doMm)
        val thetaDeg = (thetaRad * 180.0 / PI).toFloat()
        val cos4 = cos(thetaRad.toDouble()).pow(4.0).toFloat()
        val cornerPct = (cos4 * 100f).coerceIn(1f, 100f)

        val focusHint = when {
            doMm < 70f -> "Very tight enclosure; expect noticeable edge blur with a single lens."
            fNum <= 2.2f -> "Bright f/${"%.1f".format(fNum)} lens, shallow focus depth—use a fine sliding rail."
            fNum >= 4.0f -> "Dim f/${"%.1f".format(fNum)} lens; pitch-black room strongly recommended."
            else -> "Balanced f/${"%.1f".format(fNum)} setup. Start near ${"%.1f".format(doMm / 10f)} cm and slide slowly to focus."
        }

        return ThinLensResult(
            isValid = true,
            focalLengthMm = f,
            wallDistanceCm = wallDistanceCm,
            lensDiameterMm = d,
            objectDistanceMm = doMm,
            magnification = mag,
            projectedWidthCm = projWCm,
            projectedHeightCm = projHCm,
            projectedDiagonalInches = diagInches,
            throwRatio = throwRatio,
            fNumber = fNum,
            halfFieldAngleDeg = thetaDeg,
            cornerRelativeLightPct = cornerPct,
            note = "$focusHint Image will be inverted 180° — keep Flip 180° enabled."
        )
    }
}
