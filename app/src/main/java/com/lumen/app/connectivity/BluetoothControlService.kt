package com.lumen.app.connectivity

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DiscoveredBluetoothDevice(
    val name: String,
    val address: String,
    val bonded: Boolean
)

/**
 * Bluetooth discovery strictly for compatible control / telemetry channels.
 * NOT used for video streaming due to classic BT bandwidth limits (~1–2 Mbps).
 */
class BluetoothControlService(private val context: Context) {

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _devices = MutableStateFlow<List<DiscoveredBluetoothDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredBluetoothDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var receiverRegistered = false

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    device?.let { d ->
                        val address = runCatching { d.address }.getOrNull() ?: return@let
                        val entry = DiscoveredBluetoothDevice(
                            name = runCatching { d.name }.getOrNull().orEmpty().ifBlank { "Unnamed device" },
                            address = address,
                            bonded = runCatching { d.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
                        )
                        val existing = _devices.value.filterNot { it.address == entry.address }
                        _devices.value = existing + entry
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.value = false
                }
            }
        }
    }

    fun isSupported(): Boolean = adapter != null
    fun isEnabled(): Boolean = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasPermissions(): Boolean = requiredPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(): Result<Unit> {
        val bt = adapter ?: return Result.failure(IllegalStateException("Bluetooth adapter unavailable."))
        if (!isEnabled()) return Result.failure(IllegalStateException("Enable Bluetooth in Android Settings first."))
        if (!hasPermissions()) return Result.failure(SecurityException("Bluetooth discovery permission not granted."))

        return runCatching {
            val paired = bt.bondedDevices.orEmpty().mapNotNull { dev ->
                val addr = runCatching { dev.address }.getOrNull() ?: return@mapNotNull null
                DiscoveredBluetoothDevice(
                    name = runCatching { dev.name }.getOrNull().orEmpty().ifBlank { "Paired device" },
                    address = addr,
                    bonded = true
                )
            }
            _devices.value = paired

            if (!receiverRegistered) {
                val filter = IntentFilter().apply {
                    addAction(BluetoothDevice.ACTION_FOUND)
                    addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(discoveryReceiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    context.registerReceiver(discoveryReceiver, filter)
                }
                receiverRegistered = true
            }
            bt.cancelDiscovery()
            bt.startDiscovery()
            _isScanning.value = true
        }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        try {
            if (hasPermissions()) adapter?.cancelDiscovery()
        } catch (_: Exception) {}
        if (receiverRegistered) {
            try { context.unregisterReceiver(discoveryReceiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
        _isScanning.value = false
    }
}
