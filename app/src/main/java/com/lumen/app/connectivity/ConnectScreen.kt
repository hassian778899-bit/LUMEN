package com.lumen.app.connectivity

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenError
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import com.lumen.app.ui.theme.LumenWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ConnectScreen(
    bluetoothService: BluetoothControlService,
    usbService: UsbDiagnosticsService
) {
    val receiver = remember { LaptopReceiverService(port = 8080) }
    val telemetry by receiver.telemetry.collectAsState()
    val btDevices by bluetoothService.devices.collectAsState()
    val btScanning by bluetoothService.isScanning.collectAsState()
    var btStatus by remember { mutableStateOf("Ready for control-channel discovery.") }
    var usbDevices by remember { mutableStateOf(usbService.listAttachedDevices()) }
    var latestFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    val scope = rememberCoroutineScope()

    val btPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            bluetoothService.startDiscovery()
                .onSuccess { btStatus = "Scanning nearby Bluetooth control devices..." }
                .onFailure { btStatus = it.message ?: "Bluetooth scan failed." }
        } else {
            btStatus = "Bluetooth permission is required to discover nearby control devices."
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current

    DisposableEffect(context) {
        val usbReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context?, intent: android.content.Intent?) {
                if (intent?.action == UsbDiagnosticsService.ACTION_USB_PERMISSION) {
                    usbDevices = usbService.listAttachedDevices()
                }
            }
        }
        val filter = android.content.IntentFilter(UsbDiagnosticsService.ACTION_USB_PERMISSION)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(usbReceiver, filter)
        }
        onDispose {
            try { context.unregisterReceiver(usbReceiver) } catch (_: Exception) {}
            receiver.stop()
            bluetoothService.stopDiscovery()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Connect", style = MaterialTheme.typography.titleLarge)
            Text("Link your laptop to send frames to this phone screen.", style = MaterialTheme.typography.bodySmall)
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Wi-Fi Receiver (Recommended)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Stage: ${if (telemetry.isConnected) "VIDEO RECEIVED" else "STANDBY"} · Port ${telemetry.port}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Peer: ${telemetry.peerAddress ?: "none"} · ${telemetry.receivedFrames} frames · ${"%.1f".format(telemetry.measuredFps)} fps · ${telemetry.lastInterFrameMs} ms",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = com.lumen.app.ui.theme.JetBrainsMono)
                    )
                    telemetry.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LumenError) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !telemetry.isListening,
                            onClick = {
                                scope.launch {
                                    receiver.startListening { bytes ->
                                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                        if (bmp != null) {
                                            val img = bmp.asImageBitmap()
                                            withContext(Dispatchers.Main) { latestFrame = img }
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                        ) { Text("Start Wi-Fi Link") }
                        OutlinedButton(onClick = { receiver.stop() }) {
                            Text("Stop", color = LumenText)
                        }
                    }
                    latestFrame?.let { frame ->
                        Image(
                            bitmap = frame,
                            contentDescription = "Received laptop frame",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                        )
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("USB Connection", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Micro-USB 2.0 devices such as Vivo Y85 have no DisplayPort Alt Mode. Use ADB reverse tunneling:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    androidx.compose.material3.Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = com.lumen.app.ui.theme.LumenBlack,
                        border = BorderStroke(1.dp, LumenBorder)
                    ) {
                        Text(
                            text = "adb reverse tcp:8080 tcp:8080",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = com.lumen.app.ui.theme.JetBrainsMono,
                                color = androidx.compose.ui.graphics.Color(0xFFE9D5FF)
                            )
                        )
                    }
                    Text("Attached USB host devices: ${usbDevices.size}", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { usbDevices = usbService.listAttachedDevices() }) {
                        Text("Refresh USB Devices", color = LumenText)
                    }
                    usbDevices.forEach { dev ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Text("${dev.productName} (${dev.vendorId}:${dev.productId})", style = MaterialTheme.typography.bodySmall)
                            if (!dev.hasPermission) {
                                androidx.compose.material3.TextButton(
                                    onClick = { usbService.requestPermission(dev.deviceName) }
                                ) {
                                    Text("Request access", color = LumenPurple, style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                Text("Granted", color = LumenMuted, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bluetooth (Control & Data Only)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Bluetooth is not recommended for high-quality video streaming due to bandwidth limits. Use Wi-Fi or USB for video frames.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumenWarning
                    )
                    Text(btStatus, style = MaterialTheme.typography.bodySmall, color = LumenMuted)
                    Button(
                        enabled = bluetoothService.isSupported() && !btScanning,
                        onClick = {
                            if (bluetoothService.hasPermissions()) {
                                bluetoothService.startDiscovery()
                                    .onSuccess { btStatus = "Scanning nearby Bluetooth devices..." }
                                    .onFailure { btStatus = it.message ?: "Scan unavailable." }
                            } else {
                                btPermLauncher.launch(bluetoothService.requiredPermissions())
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                    ) { Text(if (btScanning) "Scanning..." else "Discover Devices") }

                    btDevices.forEach { dev ->
                        Text("${dev.name} · ${dev.address}${if (dev.bonded) " (paired)" else ""}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
