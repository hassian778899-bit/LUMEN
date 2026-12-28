# LUMEN

> *Beyond the limits of light.*

Native Android optical and projection research application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **CameraX 1.5.0**, **Room 2.7.0 (KSP)**, and **Android native hardware APIs** (`minSdk = 27`, `targetSdk = 36`, `compileSdk = 36`).

## Features

- **Home**: Live device environment detection (`RuntimeEnvironment`), hardware readiness summary, quick test tiles (Torch, Camera, Display, Specs), and recent experiment logs.
- **Connect**: Wi-Fi TCP frame receiver (`port 8080`) with live FPS/latency telemetry, USB OTG host inspection with `adb reverse tcp:8080 tcp:8080` guidance, and Bluetooth control-only discovery (with runtime permissions for API 27–36).
- **Hardware Lab**:
  - **Flashlight Lab**: Timed rear LED pulses with battery temperature (`42°C`), battery level (`15%`), and pulse duration (`50–5000 ms`) safety cutoffs.
  - **Camera Lab**: Live CameraX preview, lens switching, real-time Y-plane luminance sampling, and zero-permission Photo Picker image analysis (mean luminance, contrast ratio, Laplacian sharpness variance).
  - **Display Lab**: Full-screen calibration patterns (Color Bars, ANSI checkerboard, White, Black, Alignment Grid) with signal level control, window brightness override, keep-screen-awake, and Room logging.
  - **Hardware Diagnostics**: Real Android system report covering display metrics, ABI, cameras, sensors, USB host, and Bluetooth availability.
  - **Optical Feasibility**: 4-stage projection reality check and interactive inverse-square illuminance model.
- **History**: Local Room SQLite experiment log with delete actions and optical stage classification.
- **Settings**: App metadata, runtime info, and safety/scientific policy thresholds.

## Build & Test

- Gradle 9.3.1 / AGP 9.1.1 / KSP 2.3.14 / Kotlin Compose 2.4.21
- Unit tests: `./gradlew :app:testDebugUnitTest`
- Debug APK: `./gradlew :app:assembleDebug` (`app/build/outputs/apk/debug/app-debug.apk`)
