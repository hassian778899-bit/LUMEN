package com.lumen.app.experiments

import com.lumen.app.core.OpticalStage
import com.lumen.app.navigation.LumenRoute

data class ExperimentProtocol(
    val id: String,
    val title: String,
    val module: String,
    val opticalStage: OpticalStage,
    val objective: String,
    val hardwareRequired: String,
    val procedure: String,
    val scientificExplanation: String,
    val limitations: String,
    val nextRecommended: String,
    val linkedRoute: String,
    val linkedButtonLabel: String
)

object ExperimentCatalog {
    val protocols: List<ExperimentProtocol> = listOf(
        ExperimentProtocol(
            id = "exp_screen_share",
            title = "Laptop-to-Phone Screen-Share Benchmark",
            module = "Screen Share",
            opticalStage = OpticalStage.VIDEO_DISPLAYED,
            objective = "Verify authenticated local screen capture from laptop browser to phone screen over Wi-Fi HTTPS or USB ADB reverse.",
            hardwareRequired = "Phone + laptop on same Wi-Fi/hotspot (or USB cable with adb reverse) + Chrome/Edge browser.",
            procedure = "1. Open Connect and tap Start Receiver. 2. Open the HTTPS URL (or localhost:8080 via USB) on laptop. 3. Enter 6-digit PIN or scan QR. 4. Start Screen Share and record FPS, resolution, and RTT.",
            scientificExplanation = "Proves Stage 1 (video received) and Stage 2 (image displayed on phone panel). Uses local WebSocket MJPEG with 256-bit session token auth — zero third-party servers.",
            limitations = "JPEG over WebSocket is lighter and API 27+ compatible but uses higher bandwidth than hardware H.264/WebRTC. One-way latency depends on clock sync; RTT is directly measured.",
            nextRecommended = "Compare 720p@15fps Wi-Fi HTTPS vs USB localhost latency and save both reports.",
            linkedRoute = LumenRoute.Connect.route,
            linkedButtonLabel = "Open Connect Laptop"
        ),
        ExperimentProtocol(
            id = "exp_flashlight_diffuse",
            title = "Flashlight Diffuse Output Check",
            module = "Flashlight",
            opticalStage = OpticalStage.OPTICAL_IMAGE,
            objective = "Characterize rear LED torch behavior, hardware strength API support, and confirm diffuse-only light emission.",
            hardwareRequired = "Phone rear flash unit (optional external lux meter for absolute readings).",
            procedure = "1. Open Flashlight Lab. 2. Check battery/temperature safety indicators. 3. Trigger a short pulse or manual on/off (with safety limit). 4. Record whether wall illumination shows any pixel pattern.",
            scientificExplanation = "The rear LED has no Spatial Light Modulator (SLM) or projection lens, so emitted light produces a uniform diffuse patch obeying inverse-square falloff.",
            limitations = "Phones on Android < 13 (e.g., Vivo Y85) expose binary on/off control only. Absolute lux cannot be measured by the emitting phone itself.",
            nextRecommended = "Run Ambient Wall Observation using Camera Lab on a second device or lux meter.",
            linkedRoute = LumenRoute.Flashlight.route,
            linkedButtonLabel = "Open Flashlight Lab"
        ),
        ExperimentProtocol(
            id = "exp_display_target",
            title = "Display Optical Target & Uniformity",
            module = "Display",
            opticalStage = OpticalStage.VIDEO_DISPLAYED,
            objective = "Evaluate native display sharpness, ANSI contrast, color bars, and alignment grid clarity at controlled brightness.",
            hardwareRequired = "Built-in LCD/OLED display panel.",
            procedure = "1. Open Display Lab. 2. Select ANSI Contrast, Color Bars, and Alignment Grid. 3. Sweep signal brightness (10–100%). 4. Observe readability directly on glass vs unfocused wall reflection.",
            scientificExplanation = "The screen forms crisp high-resolution pixels directly on its surface, but wide Lambertian emission prevents forming a focused image outside the phone without external optics.",
            limitations = "Panel luminance in nits is not exposed by Android WindowManager APIs and remains UNMEASURED without a photometer.",
            nextRecommended = "Review Optical Path B in the Optical Projection Lab.",
            linkedRoute = LumenRoute.Display.route,
            linkedButtonLabel = "Open Display Lab"
        ),
        ExperimentProtocol(
            id = "exp_camera_optics",
            title = "Camera2 Optical Spec Audit",
            module = "Diagnostics",
            opticalStage = OpticalStage.DIAGNOSTIC_BASELINE,
            objective = "Record real Camera2 focal lengths, apertures, sensor physical dimensions, pixel array size, and derived angular FOV.",
            hardwareRequired = "Built-in device only (no emitter activated).",
            procedure = "1. Open Hardware Diagnostics. 2. Tap Refresh. 3. Record rear/front camera focal length, aperture, physical sensor size, and derived FOV.",
            scientificExplanation = "Verifies Path C hardware specifications safely. Because CMOS sensors only absorb photons, camera lenses cannot reverse-project images.",
            limitations = "Some Android 8.1/OEM HALs omit optional Camera2 keys; omitted values are honestly marked Unreported/Unmeasured.",
            nextRecommended = "Run the Optical Projection Lab to compare Paths A–D using this device's real specs.",
            linkedRoute = LumenRoute.Diagnostics.route,
            linkedButtonLabel = "Open Diagnostics"
        ),
        ExperimentProtocol(
            id = "exp_ambient_wall",
            title = "Ambient Wall Reflection Observation",
            module = "Camera",
            opticalStage = OpticalStage.WALL_PROJECTION,
            objective = "Measure relative luminance changes on a neutral wall using CameraX analyzer frames.",
            hardwareRequired = "Phone camera aimed at matte white wall in a dim room.",
            procedure = "1. Open Camera Lab. 2. Grant camera permission. 3. Point at a matte wall and record baseline average luminance. 4. Introduce an external light source or phone display facing the wall and log luma delta.",
            scientificExplanation = "Demonstrates real-time frame brightness analysis without claiming calibrated lux output. Auto-exposure shifts affect relative luma readings.",
            limitations = "CameraX preview luminance (0–255) is relative, NOT calibrated lux. Auto-exposure must be accounted for in conclusions.",
            nextRecommended = "Record observation notes and compare against the inverse-square model in Optical Projection Lab.",
            linkedRoute = LumenRoute.Camera.route,
            linkedButtonLabel = "Open Camera Lab"
        ),
        ExperimentProtocol(
            id = "exp_feasibility_review",
            title = "Optical Paths A–D Feasibility Review",
            module = "Optical Lab",
            opticalStage = OpticalStage.WALL_PROJECTION,
            objective = "Evaluate whether any built-in component (LED, display, camera, sensors/ports) can produce an enlarged wall image without extra optics.",
            hardwareRequired = "Device hardware metadata + Optical Projection Lab.",
            procedure = "1. Open Optical Projection Lab. 2. Inspect all 5 validation stages. 3. Expand Paths A, B, C, and D. 4. Confirm which stages are MEASURED vs ESTIMATED vs UNMEASURED.",
            scientificExplanation = "Establishes scientific honesty by separating laptop video reception (Stage 2, achievable) from free-space optical projection (Stages 3–4, blocked by physics without SLM/lens).",
            limitations = "Theoretical inverse-square curves assume generic 450-nit / 20 cd values and are explicitly tagged ESTIMATED (MODEL).",
            nextRecommended = "Document whether an external pico projector or DisplayPort Alt Mode device is needed for future wall projection tests.",
            linkedRoute = LumenRoute.Feasibility.route,
            linkedButtonLabel = "Open Optical Lab"
        )
    )
}
