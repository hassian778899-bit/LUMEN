# LUMEN — Native Android Project (Milestone 1)

> *Beyond the limits of light.*

Genuine native Android application built with **Kotlin 2.0.21**, **Jetpack Compose (BOM 2024.10.01)**, **Material 3**, **CameraX 1.4.0**, **Room 2.6.1 (KSP)**, and **Android native APIs** (`minSdk = 27`, `targetSdk = 35`, `compileSdk = 35`).

## Dual-Device Compatibility

A single universal `debug` or `release` APK (no ABI filters) targets both:

- **Android Studio Emulator** (`x86_64` or `arm64-v8a`, API 27–35)
- **Physical Vivo Y85** (`arm64-v8a`, Android 8.1 Oreo / API 27) and newer Android handsets

`RuntimeEnvironment.detect()` reads real `android.os.Build` properties to distinguish **Android Emulator** vs **Physical Device** without changing behavior or fabricating hardware readings.

## Package Architecture (`com.lumen.app`)

```
android/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/wrapper/gradle-wrapper.properties  # Pins Gradle 8.9 (matching AGP 8.7.2)
└── app/
    ├── build.gradle.kts                      # minSdk 27, targetSdk 35, compileSdk 35
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/lumen/app/
        │   │   ├── app/                      # LumenApplication, MainActivity, AppContainer
        │   │   ├── core/                     # RuntimeEnvironment, OpticalStage, SafetyPolicy
        │   │   ├── hardware/                 # HardwareDiagnosticsService, FlashlightLabService
        │   │   ├── camera/                   # CameraFrameAnalyzer, CameraScreen
        │   │   ├── display/                  # DisplayPattern, DisplayScreen
        │   │   ├── connectivity/             # LaptopReceiverService, BluetoothControlService, UsbDiagnosticsService, ConnectScreen
        │   │   ├── experiments/              # FeasibilityModel, FeasibilityScreen, FlashlightScreen, DiagnosticsScreen, HistoryScreen
        │   │   ├── data/                     # ExperimentRepository + db/{ExperimentEntity, ExperimentDao, LumenDatabase}
        │   │   ├── navigation/               # LumenNav (4-tab bottom bar: Home, Connect, Lab, History)
        │   │   └── ui/                       # theme/Theme, components/LumenLogo, screens/{HomeScreen, LabHubScreen, SettingsScreen}
        │   └── res/                          # strings, themes, adaptive launcher icon XML
        └── test/java/com/lumen/app/
            └── experiments/FeasibilityModelTest.kt
```

## Build Validation Note

This cloud preview container does **not** include a JDK, Gradle binary, Android SDK, `kotlinc`, or `adb`. Therefore:

- The Gradle wrapper JAR (`gradle/wrapper/gradle-wrapper.jar`) and `gradlew` scripts are **not** pre-generated here; Android Studio generates/syncs Gradle 8.9 automatically on import (or run `gradle wrapper --gradle-version 8.9` locally).
- **APK compilation and device execution have not yet been executed in this container** and must be verified on your workstation in Android Studio.

## Android Studio Handoff & Dual-Device Setup

### 1. Export the native Android project
Download/export this repository (via GitHub sync or project export) and locate the `android/` directory.

### 2. Open in Android Studio
Launch **Android Studio Ladybug (2024.2.1)+**, select **Open**, and choose the **`android/`** folder (not the web root).

### 3. Synchronize Gradle
Wait for **Gradle Sync** to download Gradle 8.9, Android Gradle Plugin 8.7.2, SDK Platform 35, and dependencies. Verify JDK 17 is selected under **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK**.

If you want CLI `./gradlew` scripts locally:
```bash
cd android
gradle wrapper --gradle-version 8.9
./gradlew testDebugUnitTest assembleDebug
```
Expected APK output:
`android/app/build/outputs/apk/debug/app-debug.apk`

### 4. Create an Android Emulator
1. Open **Tools → Device Manager → Create Virtual Device**.
2. Select a portrait phone (e.g. **Pixel 7** or a custom **720×1520** profile matching Vivo Y85).
3. Choose an **API 27 (Android 8.1)** system image for parity testing (and optionally a newer **API 34/35** image).
4. Finish and boot the emulator.

### 5. Connect Vivo Y85 via USB Debugging
1. On the Vivo Y85, open **Settings → More settings → About phone → Software version** and tap **7 times** to unlock Developer Options.
2. Open **Settings → More settings → Developer options** and enable **USB debugging**.
3. Connect with a data-capable Micro-USB cable and tap **Allow** on the RSA debugging prompt.
4. Verify detection:
```bash
adb devices
```

### 6. Install the exact same APK on both devices
In Android Studio, use **Run → Select Multiple Devices** to deploy to both the emulator and Vivo Y85 simultaneously, or via CLI:
```bash
adb -s <EMULATOR_SERIAL> install -r app/build/outputs/apk/debug/app-debug.apk
adb -s <VIVO_Y85_SERIAL> install -r app/build/outputs/apk/debug/app-debug.apk
```

### 7. Run, Debug & Forward Local Receiver Port
Open **Logcat** in Android Studio and filter by `package:com.lumen.app`. For USB-tunneled laptop frame testing:
```bash
adb -s <DEVICE_SERIAL> reverse tcp:8080 tcp:8080
```
