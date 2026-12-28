package com.lumen.app.core

import android.os.Build

data class RuntimeDeviceInfo(
    val isEmulator: Boolean,
    val environmentLabel: String,
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val primaryAbi: String
)

/**
 * Detects whether the same LUMEN APK is running on an Android Studio Emulator
 * or a physical handset (e.g. Vivo Y85) using real Build properties.
 */
object RuntimeEnvironment {
    fun detect(): RuntimeDeviceInfo {
        val isEmulator = isLikelyEmulator(
            fingerprint = Build.FINGERPRINT,
            model = Build.MODEL,
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            device = Build.DEVICE,
            product = Build.PRODUCT,
            hardware = Build.HARDWARE
        )
        return RuntimeDeviceInfo(
            isEmulator = isEmulator,
            environmentLabel = if (isEmulator) "Android Emulator" else "Physical Device",
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidRelease = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        )
    }

    internal fun isLikelyEmulator(
        fingerprint: String,
        model: String,
        manufacturer: String,
        brand: String,
        device: String,
        product: String,
        hardware: String
    ): Boolean {
        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            model.contains("google_sdk") ||
            model.contains("Emulator") ||
            model.contains("Android SDK built for") ||
            manufacturer.contains("Genymotion") ||
            (brand.startsWith("generic") && device.startsWith("generic")) ||
            product == "google_sdk" ||
            product.startsWith("sdk_gphone") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu")
    }
}
