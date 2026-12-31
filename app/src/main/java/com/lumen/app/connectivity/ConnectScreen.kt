package com.lumen.app.connectivity

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBlack
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenError
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import com.lumen.app.ui.theme.LumenWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

@Composable
fun ConnectScreen(
    senderServer: EmbeddedSenderServer,
    bluetoothService: BluetoothControlService,
    usbService: UsbDiagnosticsService,
    onOpenOptics: () -> Unit = {}
) {
    val telemetry by senderServer.telemetry.collectAsStateWithLifecycle()
    val rawFrame by senderServer.latestFrame.collectAsStateWithLifecycle()
    val btDevices by bluetoothService.devices.collectAsStateWithLifecycle()
    val btScanning by bluetoothService.isScanning.collectAsStateWithLifecycle()

    var btStatus by remember { mutableStateOf("Ready for control-channel discovery.") }
    var usbDevices by remember { mutableStateOf(usbService.listAttachedDevices()) }
    var latestBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var showFullscreen by remember { mutableStateOf(false) }
    var cropToFill by remember { mutableStateOf(false) }
    var qrModeWifi by remember { mutableStateOf(true) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    // Decode incoming JPEG frames off the main thread with OOM-safe downsampling
    LaunchedEffect(rawFrame?.sequence) {
        val frame = rawFrame ?: return@LaunchedEffect
        val decoded = withContext(Dispatchers.Default) {
            decodeBoundedBitmap(frame.jpegBytes, maxDimension = 1280)
        }
        if (decoded != null) {
            latestBitmap = decoded
        }
    }

    LaunchedEffect(telemetry.isListening) {
        if (!telemetry.isListening) {
            latestBitmap = null
            showFullscreen = false
        }
    }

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

    DisposableEffect(context) {
        val usbReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == UsbDiagnosticsService.ACTION_USB_PERMISSION) {
                    usbDevices = usbService.listAttachedDevices()
                }
            }
        }
        val filter = IntentFilter(UsbDiagnosticsService.ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(usbReceiver, filter)
        }
        onDispose {
            try { context.unregisterReceiver(usbReceiver) } catch (_: Exception) {}
            bluetoothService.stopDiscovery()
        }
    }

    fun copyText(label: String, value: String) {
        clipboard.setText(AnnotatedString(value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Connect Laptop", style = MaterialTheme.typography.titleLarge)
            Text(
                "Authenticated local Wi-Fi HTTPS or USB WebSocket screen sharing. No cloud server.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        // Primary receiver + pairing card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, if (telemetry.isStreaming) LumenReady.copy(alpha = 0.6f) else LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            telemetry.isStreaming && !telemetry.isPaused -> LumenReady
                                            telemetry.isPeerConnected -> Color(0xFF22D3EE)
                                            telemetry.isListening -> LumenWarning
                                            else -> LumenMuted
                                        }
                                    )
                            )
                            Text("Local Screen Receiver", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = when {
                                telemetry.isStreaming && telemetry.isPaused -> "PAUSED"
                                telemetry.isStreaming -> "LIVE"
                                telemetry.isPeerConnected -> "PAIRED"
                                telemetry.isListening -> "WAITING"
                                else -> "STOPPED"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = when {
                                telemetry.isStreaming && !telemetry.isPaused -> LumenReady
                                telemetry.isPeerConnected -> Color(0xFF22D3EE)
                                telemetry.isListening -> LumenWarning
                                else -> LumenMuted
                            }
                        )
                    }

                    Text(
                        telemetry.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = LumenMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !telemetry.isListening,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("connect_start_receiver_button"),
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    senderServer.start()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                        ) {
                            Text("Start Receiver")
                        }
                        OutlinedButton(
                            enabled = telemetry.isListening,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("connect_stop_receiver_button"),
                            onClick = {
                                latestBitmap = null
                                scope.launch(Dispatchers.IO) {
                                    senderServer.stop()
                                }
                            }
                        ) {
                            Text("Stop", color = LumenText)
                        }
                    }

                    telemetry.lastError?.let { err ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = LumenError.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, LumenError.copy(alpha = 0.4f))
                        ) {
                            Text(
                                err,
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFECACA)
                            )
                        }
                    }

                    if (telemetry.isListening) {
                        // Pairing PIN + Rotate
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = LumenBlack,
                            border = BorderStroke(1.dp, LumenBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        "PAIRING PIN",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LumenMuted
                                    )
                                    Text(
                                        telemetry.pairingPin.chunked(3).joinToString(" "),
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 3.sp
                                        ),
                                        color = Color(0xFFE9D5FF),
                                        modifier = Modifier.testTag("connect_pairing_pin_text")
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            senderServer.rotatePin()
                                        }
                                    },
                                    modifier = Modifier.testTag("connect_rotate_pin_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Rotate pairing PIN",
                                        tint = LumenPurple
                                    )
                                }
                            }
                        }

                        // QR Code selector & canvas
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = qrModeWifi,
                                onClick = { qrModeWifi = true },
                                label = { Text("Wi-Fi HTTPS") },
                                enabled = telemetry.wifiHttpsUrl != null,
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LumenPurple.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("connect_qr_wifi_chip")
                            )
                            FilterChip(
                                selected = !qrModeWifi,
                                onClick = { qrModeWifi = false },
                                label = { Text("USB localhost") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LumenPurple.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("connect_qr_usb_chip")
                            )
                        }

                        val activeQrUrl = if (qrModeWifi && telemetry.wifiQrUrl != null) {
                            telemetry.wifiQrUrl!!
                        } else {
                            telemetry.usbQrUrl
                        }
                        val qrMatrix = remember(activeQrUrl) {
                            runCatching { QrCodeMatrix.encode(activeQrUrl) }.getOrNull()
                        }

                        if (qrMatrix != null) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QrCodeCanvas(
                                    matrix = qrMatrix,
                                    modifier = Modifier
                                        .size(188.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White)
                                        .padding(12.dp)
                                )
                                Text(
                                    "Scan with phone/laptop camera or copy URL below",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LumenMuted
                                )
                            }
                        }

                        // Endpoint pills
                        telemetry.wifiHttpsUrl?.let { httpsUrl ->
                            EndpointCopyRow(
                                label = "Wi-Fi HTTPS (Secure)",
                                value = httpsUrl,
                                onCopy = { copyText("HTTPS URL", httpsUrl) },
                                tag = "connect_copy_https_button"
                            )
                        } ?: Text(
                            "No Wi-Fi IPv4 detected. Connect both devices to the same Wi-Fi/hotspot or use USB below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LumenWarning
                        )

                        EndpointCopyRow(
                            label = "USB Sender (after adb reverse)",
                            value = telemetry.usbLocalhostUrl,
                            onCopy = { copyText("USB URL", telemetry.usbLocalhostUrl) },
                            tag = "connect_copy_usb_button"
                        )

                        // Self-signed TLS trust note
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = LumenBlack,
                            border = BorderStroke(1.dp, LumenBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Rounded.Security,
                                    contentDescription = "Local TLS security",
                                    tint = LumenWarning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "One-time browser cert notice (Wi-Fi HTTPS)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LumenWarning
                                    )
                                    Text(
                                        "Because this certificate is generated locally per session, Chrome/Edge will show a warning once. Click Advanced → Proceed. No data leaves your LAN.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LumenMuted
                                    )
                                    telemetry.tlsFingerprint?.let { fp ->
                                        Text(
                                            "SHA-256: $fp",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = Color(0xFF94A3B8)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live stream preview + stats
        if (telemetry.isPeerConnected || latestBitmap != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = LumenSurface),
                    border = BorderStroke(1.dp, LumenBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Live Stream Viewer", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Peer: ${telemetry.peerAddress ?: "none"}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = LumenMuted
                            )
                        }

                        // Compact stats strip
                        val resLabel = if (telemetry.frameWidth > 0 && telemetry.frameHeight > 0) {
                            "${telemetry.frameWidth}x${telemetry.frameHeight}"
                        } else "--"
                        val rttLabel = telemetry.rttMs?.let { "$it ms" } ?: "--"
                        val oneWayLabel = telemetry.estOneWayLatencyMs?.let { "$it ms est." } ?: "--"
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = LumenBlack,
                            border = BorderStroke(1.dp, LumenBorder)
                        ) {
                            Text(
                                "FPS: ${"%.1f".format(telemetry.measuredFps)}  ·  Res: $resLabel  ·  Avg: ${"%.0f".format(telemetry.avgFrameKb)} KB\nRTT: $rttLabel  ·  One-way: $oneWayLabel  ·  Frames: ${telemetry.totalFrames}",
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = Color(0xFFE2E8F0)
                            )
                        }

                        latestBitmap?.let { bmp ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black)
                                    .clickable { showFullscreen = true }
                                    .testTag("connect_stream_preview")
                            ) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "Live laptop screen preview",
                                    contentScale = if (cropToFill) ContentScale.Crop else ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = LumenBlack.copy(alpha = 0.78f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.Fullscreen, contentDescription = null, tint = LumenText, modifier = Modifier.size(16.dp))
                                        Text("Tap for full screen", style = MaterialTheme.typography.labelSmall, color = LumenText)
                                    }
                                }
                            }
                        } ?: Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(LumenBlack),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Waiting for laptop to click Start Screen Share…",
                                style = MaterialTheme.typography.bodySmall,
                                color = LumenMuted
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { showFullscreen = true },
                                    enabled = latestBitmap != null,
                                    colors = ButtonDefaults.buttonColors(containerColor = LumenPurple),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("connect_fullscreen_button")
                                ) {
                                    Icon(Icons.Rounded.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Full Screen", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onOpenOptics,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("connect_open_optics_button")
                                ) {
                                    Text("Optics Mode", color = LumenPurple, maxLines = 1)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            senderServer.setRemotePaused(!telemetry.isPaused)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("connect_pause_button")
                                ) {
                                    Text(if (telemetry.isPaused) "Resume" else "Pause", color = LumenText, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            senderServer.disconnectPeer()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("connect_disconnect_peer_button")
                                ) {
                                    Text("Kick", color = LumenError, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // USB reverse instructions + USB Host devices
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("USB Connection (ADB Reverse)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Micro-USB 2.0 phones like Vivo Y85 lack DisplayPort Alt Mode. Connect via USB debugging and run:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    EndpointCopyRow(
                        label = "Run on laptop terminal",
                        value = "adb reverse tcp:${telemetry.httpPort} tcp:${telemetry.httpPort}",
                        onCopy = { copyText("ADB command", "adb reverse tcp:${telemetry.httpPort} tcp:${telemetry.httpPort}") },
                        tag = "connect_copy_adb_button"
                    )
                    Text("Then open http://localhost:${telemetry.httpPort} in Chrome/Edge.", style = MaterialTheme.typography.bodySmall, color = LumenMuted)
                    Text("Attached USB host devices: ${usbDevices.size}", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = { usbDevices = usbService.listAttachedDevices() },
                        modifier = Modifier.testTag("connect_refresh_usb_button")
                    ) {
                        Text("Refresh USB Devices", color = LumenText)
                    }
                    usbDevices.forEach { dev ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${dev.productName} (${dev.vendorId}:${dev.productId})",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (!dev.hasPermission) {
                                TextButton(onClick = { usbService.requestPermission(dev.deviceName) }) {
                                    Text("Request access", color = LumenPurple, style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                Text("Granted", color = LumenReady, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Bluetooth control discovery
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
                        "Bluetooth lacks bandwidth for smooth video streaming. Use Wi-Fi HTTPS or USB for video frames.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumenWarning
                    )
                    Text(btStatus, style = MaterialTheme.typography.bodySmall, color = LumenMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = bluetoothService.isSupported() && !btScanning,
                            modifier = Modifier.testTag("connect_bt_discover_button"),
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
                        if (btScanning) {
                            OutlinedButton(
                                onClick = {
                                    bluetoothService.stopDiscovery()
                                    btStatus = "Scan stopped."
                                }
                            ) {
                                Text("Stop Scan", color = LumenText)
                            }
                        }
                    }
                    btDevices.forEach { dev ->
                        Text(
                            "${dev.name} · ${dev.address}${if (dev.bonded) " (paired)" else ""}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showFullscreen && latestBitmap != null) {
        FullscreenStreamDialog(
            bitmap = latestBitmap!!,
            telemetry = telemetry,
            cropToFill = cropToFill,
            onToggleCrop = { cropToFill = !cropToFill },
            onTogglePause = {
                scope.launch(Dispatchers.IO) { senderServer.setRemotePaused(!telemetry.isPaused) }
            },
            onDisconnect = {
                showFullscreen = false
                scope.launch(Dispatchers.IO) { senderServer.disconnectPeer() }
            },
            onDismiss = { showFullscreen = false }
        )
    }
}

@Composable
private fun EndpointCopyRow(
    label: String,
    value: String,
    onCopy: () -> Unit,
    tag: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = LumenBlack,
        border = BorderStroke(1.dp, LumenBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = LumenMuted)
                Text(
                    value,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                    color = Color(0xFFE9D5FF)
                )
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier.testTag(tag)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $label", tint = LumenText, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun QrCodeCanvas(
    matrix: Array<BooleanArray>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val count = matrix.size
        if (count == 0) return@Canvas
        val cellW = size.width / count
        val cellH = size.height / count
        for (r in 0 until count) {
            val row = matrix[r]
            for (c in 0 until count) {
                if (row[c]) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(c * cellW, r * cellH),
                        size = Size(cellW + 0.5f, cellH + 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FullscreenStreamDialog(
    bitmap: ImageBitmap,
    telemetry: StreamTelemetry,
    cropToFill: Boolean,
    onToggleCrop: () -> Unit,
    onTogglePause: () -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = "Full-screen laptop stream",
                contentScale = if (cropToFill) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            // Top HUD telemetry pill
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xCC050A10)
            ) {
                val resText = if (telemetry.frameWidth > 0 && telemetry.frameHeight > 0) {
                    "${telemetry.frameWidth}x${telemetry.frameHeight}"
                } else "--"
                val rtt = telemetry.rttMs?.let { "${it}ms RTT" } ?: "RTT --"
                Text(
                    "${"%.1f".format(telemetry.measuredFps)} fps · $resText · $rtt",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = LumenReady
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .testTag("fullscreen_close_button")
            ) {
                Surface(shape = CircleShape, color = Color(0xCC050A10)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close full screen",
                        tint = Color.White,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            // Bottom controls bar
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(20.dp),
                shape = RoundedCornerShape(999.dp),
                color = Color(0xD90F1622),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleCrop, modifier = Modifier.testTag("fullscreen_crop_toggle")) {
                        Icon(
                            if (cropToFill) Icons.Rounded.FitScreen else Icons.Rounded.Crop,
                            contentDescription = if (cropToFill) "Switch to fit" else "Switch to crop",
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = onTogglePause, modifier = Modifier.testTag("fullscreen_pause_toggle")) {
                        Icon(
                            if (telemetry.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (telemetry.isPaused) "Resume stream" else "Pause stream",
                            tint = if (telemetry.isPaused) LumenWarning else Color.White
                        )
                    }
                    IconButton(onClick = onDisconnect, modifier = Modifier.testTag("fullscreen_disconnect_button")) {
                        Icon(
                            Icons.Rounded.LinkOff,
                            contentDescription = "Disconnect peer",
                            tint = LumenError
                        )
                    }
                }
            }
        }
    }
}

private fun decodeBoundedBitmap(bytes: ByteArray, maxDimension: Int): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / sample > maxDimension) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    } catch (_: Throwable) {
        null
    }
}
