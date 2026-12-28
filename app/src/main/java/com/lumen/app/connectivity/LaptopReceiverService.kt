package com.lumen.app.connectivity

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException

data class ReceiverTelemetry(
    val isListening: Boolean = false,
    val isConnected: Boolean = false,
    val port: Int = 8080,
    val peerAddress: String? = null,
    val receivedFrames: Long = 0L,
    val measuredFps: Float = 0f,
    val lastInterFrameMs: Long = 0L,
    val avgFrameBytes: Long = 0L,
    val error: String? = null
)

class LaptopReceiverService(private val port: Int = 8080) {
    private val _telemetry = MutableStateFlow(ReceiverTelemetry(port = port))
    val telemetry: StateFlow<ReceiverTelemetry> = _telemetry.asStateFlow()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var clientSocket: Socket? = null

    suspend fun startListening(onFrameBytes: suspend (ByteArray) -> Unit) = withContext(Dispatchers.IO) {
        try {
            val socket = ServerSocket(port)
            serverSocket = socket
            _telemetry.value = ReceiverTelemetry(isListening = true, port = port)

            val client = socket.accept()
            clientSocket = client
            _telemetry.value = _telemetry.value.copy(
                isConnected = true,
                peerAddress = client.inetAddress.hostAddress
            )

            val input = DataInputStream(client.getInputStream())
            var frames = 0L
            var totalBytes = 0L
            var lastTs = System.currentTimeMillis()
            var windowStart = lastTs
            var windowFrames = 0

            while (!socket.isClosed && !client.isClosed) {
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
        } catch (_: SocketException) {
            _telemetry.value = _telemetry.value.copy(isListening = false, isConnected = false)
        } catch (e: Exception) {
            _telemetry.value = _telemetry.value.copy(
                isListening = false,
                isConnected = false,
                error = e.message ?: "Receiver socket error"
            )
        }
    }

    fun stop() {
        try { clientSocket?.close() } catch (_: Exception) {}
        clientSocket = null
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        _telemetry.value = _telemetry.value.copy(isListening = false, isConnected = false)
    }
}
