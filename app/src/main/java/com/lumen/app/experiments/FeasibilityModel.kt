package com.lumen.app.experiments

import kotlin.math.atan

enum class MeasurementProvenance(val label: String) {
    MEASURED("MEASURED"),
    ESTIMATED("ESTIMATED (MODEL)"),
    UNMEASURED("UNMEASURED")
}

enum class FeasibilityStatus(val label: String) {
    PHYSICALLY_PLAUSIBLE("PHYSICALLY PLAUSIBLE — NEEDS EXPERIMENT"),
    EXPERIMENTALLY_DEMONSTRATED("EXPERIMENTALLY DEMONSTRATED"),
    PARTIALLY_POSSIBLE("PARTIALLY POSSIBLE"),
    REQUIRES_ADDITIONAL_HARDWARE("REQUIRES ADDITIONAL HARDWARE"),
    PHYSICALLY_INFEASIBLE("PHYSICALLY INFEASIBLE WITH CURRENT CONFIGURATION"),
    UNKNOWN("UNKNOWN — INSUFFICIENT EVIDENCE")
}

enum class OpticalPathVerdict(val label: String) {
    SUPPORTED("Supported"),
    NOT_CAPABLE("Not capable (hardware)"),
    RECEIVE_ONLY("Receiver only"),
    LIMITED("Limited / Research only")
}

data class OpticalArchitectureSpec(
    val id: String,
    val title: String,
    val imageSource: String,
    val illuminationSource: String,
    val spatialModulation: String,
    val opticalPath: String,
    val focusingMechanism: String,
    val requiredComponents: String,
    val availableComponents: String,
    val missingComponents: String,
    val expectedLimitations: String,
    val status: FeasibilityStatus,
    val measuredFact: String,
    val safeTestIdea: String
)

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
 * Pure JVM optical feasibility engine and scientific investigation models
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

    /**
     * Evaluates Optical Architectures A–D using the 6 standardized scientific statuses
     * and all 10 required optical engineering fields.
     *
     * A configuration is ONLY promoted to EXPERIMENTALLY_DEMONSTRATED if an actual
     * saved observation record explicitly classified as RECOGNIZABLE_ENLARGED_IMAGE exists.
     */
    fun buildArchitectureEvaluations(
        hasRearFlash: Boolean,
        supportsTorchStrength: Boolean,
        screenWidthPx: Int,
        screenHeightPx: Int,
        rearFocalLengthMm: Float?,
        rearAperture: Float?,
        rearFovDeg: Double?,
        supportsUsbHost: Boolean,
        demonstratedArchitectureIds: Set<String> = emptySet()
    ): List<OpticalArchitectureSpec> {
        fun resolveStatus(id: String, base: FeasibilityStatus): FeasibilityStatus {
            return if (id in demonstratedArchitectureIds) FeasibilityStatus.EXPERIMENTALLY_DEMONSTRATED else base
        }

        val flashFact = when {
            !hasRearFlash -> "MEASURED: No rear LED flash unit reported by Camera2."
            supportsTorchStrength -> "MEASURED: Rear LED flash detected with API 33+ variable torch strength."
            else -> "MEASURED: Rear LED flash detected (binary on/off only; fixed intensity on Android < 13 / hardware)."
        }
        val displayFact = if (screenWidthPx > 0 && screenHeightPx > 0) {
            "MEASURED: ${screenWidthPx}×${screenHeightPx} px direct-view emissive display."
        } else {
            "UNMEASURED: Display pixel dimensions unavailable."
        }
        val camFact = buildString {
            append(if (rearFocalLengthMm != null) "MEASURED: Focal ${"%.2f".format(rearFocalLengthMm)} mm" else "UNMEASURED: Focal length unreported")
            rearAperture?.let { append(" · f/${"%.2f".format(it)}") }
            rearFovDeg?.let { append(" · ~${"%.1f".format(it)}° HFOV") }
        }

        return listOf(
            OpticalArchitectureSpec(
                id = "path_a",
                title = "A. Flashlight-Based Projection",
                imageSource = "None inside LED path (incoming laptop frames cannot modulate a single LED)",
                illuminationSource = if (hasRearFlash) "Rear white phosphor LED flash" else "Unavailable",
                spatialModulation = "NONE — single broadband diffuser emits one uniform intensity",
                opticalPath = "LED die → fixed plastic diffuser → wide divergent free-space cone",
                focusingMechanism = "None (no condenser or projection lens in front of LED)",
                requiredComponents = "Spatial Light Modulator (DMD/LCOS/micro-LCD), condenser optics, converging projection lens",
                availableComponents = if (hasRearFlash) "Rear LED flash (diffuse illumination only)" else "None",
                missingComponents = "SLM pixel modulator, light-pipe/condenser, projection lens assembly",
                expectedLimitations = "Outputs an unfocused circular wash obeying inverse-square falloff; zero text or video capability; battery and thermal heat buildup after ~30 s.",
                status = resolveStatus("path_a", FeasibilityStatus.PHYSICALLY_INFEASIBLE),
                measuredFact = flashFact,
                safeTestIdea = "Run Experiment 1 (Illumination Mode, 30s safety cap) to log battery % delta, temperature rise, and wall diffuse spot."
            ),
            OpticalArchitectureSpec(
                id = "path_b",
                title = "B. Display-Based Optical Projection",
                imageSource = if (screenWidthPx > 0) "Front LCD/OLED pixel matrix (${screenWidthPx}×${screenHeightPx})" else "Front display panel",
                illuminationSource = "Display backlight (LCD) or self-emissive subpixels (OLED)",
                spatialModulation = "RGB subpixel matrix (direct-view image IS formed on glass)",
                opticalPath = "Front screen emits wide Lambertian hemisphere → unfocused wall wash (no lens coupling to rear optics)",
                focusingMechanism = "None built into stock phone (sealed rear camera lens faces opposite side and cannot couple to front screen)",
                requiredComponents = "Large-aperture converging lens (Fresnel/achromat), light-tight optical chamber, alignment mount, image inversion",
                availableComponents = "High-resolution direct-view RGB display panel",
                missingComponents = "External converging projection lens, dark housing/baffle, higher luminance (>1000+ lumens for lit rooms)",
                expectedLimitations = "Unfocused bare display delivers only a faint wash at ~1 m. Even with a DIY external lens box, images are inverted and dim in ambient light.",
                status = resolveStatus("path_b", FeasibilityStatus.REQUIRES_ADDITIONAL_HARDWARE),
                measuredFact = displayFact,
                safeTestIdea = "Run Experiment 2 (Display Lab RGB, White, Black, ANSI, Bars, Grid) to verify pixel contrast and direct panel brightness."
            ),
            OpticalArchitectureSpec(
                id = "path_c",
                title = "C. Camera-Based Projection",
                imageSource = "None (CMOS image sensors absorb photons; they cannot emit images)",
                illuminationSource = "None",
                spatialModulation = "None (Bayer photosite array is receive-only)",
                opticalPath = "Designed strictly one-way: external scene → multi-element lens → sealed CMOS sensor",
                focusingMechanism = "Autofocus VCM actuator tuned for sensor focal plane (incoming rays only)",
                requiredComponents = "Emissive micro-display replacing or optically split behind the rear camera lens",
                availableComponents = "Rear camera module (receive-only analyzer)",
                missingComponents = "Internal emissive micro-display, beam splitter, reverse projection path",
                expectedLimitations = "Reversing camera optics in software is impossible; light cannot travel outward through an active CMOS sensor to form a wall image.",
                status = resolveStatus("path_c", FeasibilityStatus.PHYSICALLY_INFEASIBLE),
                measuredFact = camFact,
                safeTestIdea = "Run Experiment 3 (Camera2 Spec Audit & Preview) to inspect real focal/sensor limits and use Camera Lab to document wall observations."
            ),
            OpticalArchitectureSpec(
                id = "path_d",
                title = "D. Other Built-In Optical / Port Paths",
                imageSource = "None for IR/ambient sensors; external video only if port supports DisplayPort Alt Mode",
                illuminationSource = "Low-power IR proximity LED (non-imaging) / no laser projector hardware",
                spatialModulation = "None in built-in sensors",
                opticalPath = "Micro-USB 2.0 (Vivo Y85) carries data/power only — no native HDMI/DisplayPort Alt Mode video output",
                focusingMechanism = "None built in",
                requiredComponents = "External pico projector accessory via Wi-Fi casting or USB-C DisplayPort Alt Mode (on supported flagship phones)",
                availableComponents = "Wi-Fi/USB receiver stream, Bluetooth control, USB Host OTG: ${if (supportsUsbHost) "Yes" else "No"}",
                missingComponents = "External projector optical engine or DisplayPort Alt Mode hardware",
                expectedLimitations = "Without external projection hardware, no built-in sensor or port on Vivo Y85 can form an enlarged optical image on a wall.",
                status = resolveStatus("path_d", FeasibilityStatus.REQUIRES_ADDITIONAL_HARDWARE),
                measuredFact = "MEASURED: USB Host OTG = ${if (supportsUsbHost) "Supported" else "Unavailable"} · Physical flash/camera/screen spacing is NOT exposed by Android APIs.",
                safeTestIdea = "Run Experiment 4 to confirm live Wi-Fi stream reception on phone screen and honestly classify any observed wall light."
            )
        )
    }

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
