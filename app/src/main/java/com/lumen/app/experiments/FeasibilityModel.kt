package com.lumen.app.experiments

import kotlin.math.atan

enum class MeasurementProvenance(val label: String) {
    MEASURED("MEASURED"),
    ESTIMATED("ESTIMATED (MODEL)"),
    UNMEASURED("UNMEASURED")
}

enum class OpticalPathVerdict(val label: String) {
    SUPPORTED("Supported"),
    NOT_CAPABLE("Not capable (hardware)"),
    RECEIVE_ONLY("Receiver only"),
    LIMITED("Limited / Research only")
}

data class OpticalPathInvestigation(
    val id: String,
    val title: String,
    val hardwareComponent: String,
    val verdict: OpticalPathVerdict,
    val physicsSummary: String,
    val measuredFact: String,
    val missingRequirement: String,
    val safeTestIdea: String
)

data class ValidationStageItem(
    val number: Int,
    val title: String,
    val statusLabel: String,
    val provenance: MeasurementProvenance,
    val explanation: String
)

/**
 * Pure JVM optical feasibility calculations and scientific investigation models
 * (unit-testable without an Android device).
 */
object FeasibilityModel {

    fun calculateInverseSquareLux(candela: Double, distanceMeters: Double): Double {
        if (distanceMeters <= 0.0 || candela <= 0.0) return 0.0
        return candela / (distanceMeters * distanceMeters)
    }

    fun estimateUnfocusedDisplayLux(
        luminanceNits: Double,
        widthMeters: Double,
        heightMeters: Double,
        distanceMeters: Double
    ): Double {
        if (luminanceNits <= 0.0 || widthMeters <= 0.0 || heightMeters <= 0.0 || distanceMeters <= 0.0) {
            return 0.0
        }
        return (luminanceNits * widthMeters * heightMeters) / (distanceMeters * distanceMeters)
    }

    /**
     * Pinhole approximation for camera angular field of view from Camera2 physical metadata.
     * FOV = 2 * atan(sensorDimension / (2 * focalLength)) in degrees.
     */
    fun computeFovDegrees(sensorDimensionMm: Double, focalLengthMm: Double): Double {
        if (sensorDimensionMm <= 0.0 || focalLengthMm <= 0.0) return 0.0
        val radians = 2.0 * atan(sensorDimensionMm / (2.0 * focalLengthMm))
        return Math.toDegrees(radians)
    }

    fun buildValidationStages(hasFlash: Boolean, hasDisplay: Boolean): List<ValidationStageItem> = listOf(
        ValidationStageItem(
            number = 1,
            title = "Light emitted",
            statusLabel = if (hasFlash || hasDisplay) "Verified by hardware capability" else "No emitter detected",
            provenance = if (hasFlash || hasDisplay) MeasurementProvenance.MEASURED else MeasurementProvenance.UNMEASURED,
            explanation = "Rear LED torch emits diffuse white light; LCD/OLED panel emits modulated RGB light. Absolute lux output is UNMEASURED without an external lux meter."
        ),
        ValidationStageItem(
            number = 2,
            title = "Image displayed on screen",
            statusLabel = if (hasDisplay) "Supported (phone panel)" else "Unavailable",
            provenance = MeasurementProvenance.MEASURED,
            explanation = "LUMEN receives authenticated laptop screen frames and displays them at native phone resolution with aspect-ratio control."
        ),
        ValidationStageItem(
            number = 3,
            title = "Optical image formed outside phone",
            statusLabel = "Not achieved with stock hardware",
            provenance = MeasurementProvenance.UNMEASURED,
            explanation = "Forming a real focused image in free space requires a Spatial Light Modulator (SLM) or collimated imaging plane paired with a converging projection lens."
        ),
        ValidationStageItem(
            number = 4,
            title = "Enlarged image on a wall",
            statusLabel = "Not possible without external optics",
            provenance = MeasurementProvenance.ESTIMATED,
            explanation = "Without focusing optics, emitted light spreads according to the inverse-square law producing only an unfocused wash — no crisp pixels or readable text."
        ),
        ValidationStageItem(
            number = 5,
            title = "Image quality & usability",
            statusLabel = "Unmeasured (requires real wall setup)",
            provenance = MeasurementProvenance.UNMEASURED,
            explanation = "Contrast, chromatic aberration, keystone, and perceived brightness require a physical wall, dark room, and external lux meter or calibrated camera."
        )
    )

    fun buildPathInvestigations(
        hasRearFlash: Boolean,
        supportsTorchStrength: Boolean,
        screenWidthPx: Int,
        screenHeightPx: Int,
        rearFocalLengthMm: Float?,
        rearFovDeg: Double?
    ): List<OpticalPathInvestigation> {
        val flashFact = when {
            !hasRearFlash -> "MEASURED: No rear flash unit reported by Camera2."
            supportsTorchStrength -> "MEASURED: Rear LED flash present with API 33+ variable torch strength control."
            else -> "MEASURED: Rear LED flash present (binary on/off; fixed intensity on this hardware/OS)."
        }
        val displayFact = if (screenWidthPx > 0 && screenHeightPx > 0) {
            "MEASURED: ${screenWidthPx}×${screenHeightPx} px emissive display panel."
        } else {
            "UNMEASURED: Display dimensions unavailable."
        }
        val camFact = if (rearFocalLengthMm != null && rearFovDeg != null) {
            "MEASURED: Rear lens focal length ${"%.2f".format(rearFocalLengthMm)} mm · derived ~${"%.1f".format(rearFovDeg)}° HFOV."
        } else {
            "UNMEASURED: Rear lens physical focal length/sensor metadata not exposed by HAL."
        }

        return listOf(
            OpticalPathInvestigation(
                id = "path_a",
                title = "Path A — Rear Flashlight (LED)",
                hardwareComponent = "White phosphor LED + fixed diffuser",
                verdict = OpticalPathVerdict.NOT_CAPABLE,
                physicsSummary = "A phone flashlight is a single broadband incoherent source behind a wide-angle diffuser. It can vary overall brightness/timing but has zero spatial pixel control.",
                measuredFact = flashFact,
                missingRequirement = "Spatial Light Modulator (DMD/LCOS/micro-LCD) + condenser + projection lens.",
                safeTestIdea = "Use Flashlight Lab to test thermal/battery limits and measure diffuse falloff with a separate lux meter."
            ),
            OpticalPathInvestigation(
                id = "path_b",
                title = "Path B — Display Panel",
                hardwareComponent = "Direct-view LCD / OLED screen",
                verdict = OpticalPathVerdict.LIMITED,
                physicsSummary = "The display contains real RGB pixels, so it CAN form a high-resolution image directly on glass. However, each pixel emits across a wide Lambertian hemisphere with no focusing lens.",
                measuredFact = displayFact,
                missingRequirement = "External converging lens (e.g., Fresnel/achromat) in a light-tight box, plus much higher luminance to beat ambient room light.",
                safeTestIdea = "Use Display Lab ANSI contrast and alignment grid patterns to inspect panel sharpness and brightness uniformity."
            ),
            OpticalPathInvestigation(
                id = "path_c",
                title = "Path C — Camera Module",
                hardwareComponent = "CMOS image sensor + multi-element lens",
                verdict = OpticalPathVerdict.RECEIVE_ONLY,
                physicsSummary = "A CMOS camera sensor converts incoming photons into electrical charge — it cannot emit light. Its multi-element lens is fixed inside an opaque barrel aimed onto the sensor.",
                measuredFact = camFact,
                missingRequirement = "Emissive micro-display behind the lens (impossible inside a sealed phone camera module).",
                safeTestIdea = "Use Camera Lab to analyze ambient wall brightness, contrast, and reflection uniformity during experiments."
            ),
            OpticalPathInvestigation(
                id = "path_d",
                title = "Path D — Other Built-In Components",
                hardwareComponent = "Proximity IR, ambient light sensor, USB port",
                verdict = OpticalPathVerdict.SUPPORTED,
                physicsSummary = "IR proximity emitters operate at low power without imaging pixels. USB Type-C with DisplayPort Alt Mode (on newer flagship phones only) can drive an external pico projector, whereas Micro-USB 2.0 (Vivo Y85) cannot.",
                measuredFact = "Hardware capability inspected in Diagnostics (USB Host / OTG, Bluetooth, Sensors).",
                missingRequirement = "An external dedicated projector accessory (HDMI/DP Alt Mode or Wi-Fi casting receiver).",
                safeTestIdea = "Check Hardware Diagnostics for USB Host and Camera2 specs, then benchmark Wi-Fi/USB laptop-to-phone streaming in Connect."
            )
        )
    }
}
