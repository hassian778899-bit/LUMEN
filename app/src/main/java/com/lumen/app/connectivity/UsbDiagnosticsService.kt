package com.lumen.app.connectivity

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build

data class UsbDeviceSummary(
    val deviceName: String,
    val productName: String,
    val vendorId: Int,
    val productId: Int,
    val hasPermission: Boolean
)

class UsbDiagnosticsService(private val context: Context) {
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager

    companion object {
        const val ACTION_USB_PERMISSION = "com.lumen.app.USB_PERMISSION"
    }

    fun listAttachedDevices(): List<UsbDeviceSummary> {
        val manager = usbManager ?: return emptyList()
        return manager.deviceList.values.map { device ->
            UsbDeviceSummary(
                deviceName = device.deviceName,
                productName = device.productName ?: "USB Device",
                vendorId = device.vendorId,
                productId = device.productId,
                hasPermission = manager.hasPermission(device)
            )
        }
    }

    fun requestPermission(deviceName: String): Result<Unit> {
        val manager = usbManager ?: return Result.failure(IllegalStateException("USB host API unavailable."))
        val device: UsbDevice = manager.deviceList.values.firstOrNull { it.deviceName == deviceName }
            ?: return Result.failure(IllegalArgumentException("Attached USB device not found."))

        return runCatching {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val explicitIntent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
            val intent = PendingIntent.getBroadcast(context, 0, explicitIntent, flags)
            manager.requestPermission(device, intent)
        }
    }
}
