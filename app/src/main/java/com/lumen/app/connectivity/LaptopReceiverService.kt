package com.lumen.app.connectivity

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.EOFException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException

data class ReceiverTelemetry(
    val isListening: Boolean = false,
    val isConnected: Boolean = false,
    val port: Int = 8080,
    val localIp: String? = null,
    val peerAddress: String? = null,
    val receivedFrames: Long = 0L,
    val measuredFps: Float = 0f,
    val lastInterFrameMs: Long = 0L,
    val avgFrameBytes: Long = 0L,
    val statusMessage: String = "Standby",
    val error: String? = null
)

class LaptopReceiverService(private val port: Int = 8080) {
    private val _telemetry = MutableStateFlow(
        ReceiverTelemetry(port = port, localIp = findLocalIpv4Address())
    )
    val telemetry: StateFlow<ReceiverTelemetry> = _telemetry.asStateFlow()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var clientSocket: Socket? = null

    @Volatile
    private var stopRequested: Boolean = false

    fun refreshLocalIp() {
        _telemetry.value = _telemetry.value.copy(localIp = findLocalIpv4Address())
    }

    suspend fun startListening(onFrameBytes: suspend (ByteArray) -> Unit) = withContext(Dispatchers.IO) {
        stopRequested = false
        val ip = findLocalIpv4Address()
        try {
            val socket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(port))
            }
            serverSocket = socket
            _telemetry.value = ReceiverTelemetry(
                isListening = true,
                port = port,
                localIp = ip,
                statusMessage = if (ip != null) "Listening at $ip:$port" else "Listening on port $port"
            )

            val client = socket.accept()
            clientSocket = client
            _telemetry.value = _telemetry.value.copy(
                isConnected = true,
                peerAddress = client.inetAddress?.hostAddress,
                statusMessage = "Connected · receiving frames"
            )

            val input = DataInputStream(client.getInputStream())
            var frames = 0L
            var totalBytes = 0L
            var lastTs = System.currentTimeMillis()
            var windowStart = lastTs
            var windowFrames = 0

            while (!stopRequested && !socket.isClosed && !client.isClosed) {
                val frameLength = input.readInt()
                if (frameLength <= 0 || frameLength > 8 * 1024 * 1024) {
                    throw IllegalStateException("Invalid frame header: $frameLength bytes")
                }
                val buffer = ByteArray(frameLength)
                input.readFully(buffer)

                val now = System.currentTimeMillis()
                val delta = (now - lastTs).coerceAtLeast(1L)
                lastTs = now
                frames++
                totalBytes += frameLength
                windowFrames++

                val windowElapsed = now - windowStart
                val fps = if (windowElapsed >= 500L) {
                    val computed = (windowFrames * 1000f) / windowElapsed
                    windowFrames = 0
                    windowStart = now
                    computed
                } else {
                    _telemetry.value.measuredFps
                }

                _telemetry.value = _telemetry.value.copy(
                    receivedFrames = frames,
                    measuredFps = fps,
                    lastInterFrameMs = delta,
                    avgFrameBytes = totalBytes / frames
                )
                onFrameBytes(buffer)
            }
        } catch (_: EOFException) {
            _telemetry.value = _telemetry.value.copy(
                isListening = false,
                isConnected = false,
                statusMessage = "Client disconnected",
                error = null
            )
        } catch (e: SocketException) {
            _telemetry.value = _telemetry.value.copy(
                isListening = false,
                isConnected = false,
                statusMessage = if (stopRequested) "Stopped" else "Connection closed",
                error = if (stopRequested) null else e.message
            )
        } catch (e: Exception) {
            _telemetry.value = _telemetry.value.copy(
                isListening = false,
                isConnected = false,
                statusMessage = "Stopped",
                error = if (stopRequested) null else (e.message ?: "Receiver socket error")
            )
        } finally {
            closeSocketsOnly()
            _telemetry.value = _telemetry.value.copy(isListening = false, isConnected = false)
        }
    }

    fun stop() {
        stopRequested = true
        closeSocketsOnly()
        _telemetry.value = _telemetry.value.copy(
            isListening = false,
            isConnected = false,
            statusMessage = "Stopped",
            error = null
        )
    }

    private fun closeSocketsOnly() {
        try { clientSocket?.close() } catch (_: Exception) {}
        clientSocket = null
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
    }

    companion object {
        fun findLocalIpv4Address(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
                while (interfaces.hasMoreElements()) {
                    val nif = interfaces.nextElement()
                    if (!nif.isUp || nif.isLoopback) continue
                    val addrs = nif.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            return@runCatching addr.hostAddress
                        }
                    }
                }
                null
            }.getOrNull()
        }
    }
}
