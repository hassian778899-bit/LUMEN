package com.lumen.app.connectivity

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLServerSocket

data class ReceivedVideoFrame(
    val sequence: Long,
    val jpegBytes: ByteArray,
    val senderEpochMs: Long,
    val receivedEpochMs: Long
)

data class StreamTelemetry(
    val isListening: Boolean = false,
    val httpActive: Boolean = false,
    val httpsActive: Boolean = false,
    val httpPort: Int = EmbeddedSenderServer.DEFAULT_HTTP_PORT,
    val httpsPort: Int = EmbeddedSenderServer.DEFAULT_HTTPS_PORT,
    val lanIpv4: String? = null,
    val tlsFingerprint: String? = null,
    val pairingPin: String = "",
    val lockedOutSeconds: Long = 0L,
    val isPeerConnected: Boolean = false,
    val isStreaming: Boolean = false,
    val isPaused: Boolean = false,
    val peerAddress: String? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val targetFps: Int = 0,
    val measuredFps: Float = 0f,
    val avgFrameKb: Float = 0f,
    val rttMs: Long? = null,
    val estOneWayLatencyMs: Long? = null,
    val totalFrames: Long = 0L,
    val totalBytes: Long = 0L,
    val statusMessage: String = "Receiver stopped",
    val lastError: String? = null
) {
    val usbLocalhostUrl: String get() = "http://localhost:$httpPort"
    val usbQrUrl: String get() = "http://localhost:$httpPort/#pin=$pairingPin"
    val wifiHttpsUrl: String? get() = lanIpv4?.let { "https://$it:$httpsPort" }
    val wifiQrUrl: String? get() = lanIpv4?.let { "https://$it:$httpsPort/#pin=$pairingPin" }
}

/**
 * Pure-Kotlin authenticated HTTP (localhost/USB) + HTTPS (self-signed Wi-Fi TLS)
 * + RFC 6455 WebSocket MJPEG receiver.
 *
 * Compatible with Android API 27+ (Vivo Y85) through Android 16 with zero external dependencies.
 */
class EmbeddedSenderServer(
    private val senderHtmlProvider: () -> String,
    private val localIpProvider: () -> String?,
    val httpPort: Int = DEFAULT_HTTP_PORT,
    val httpsPort: Int = DEFAULT_HTTPS_PORT,
    private val pairingSession: PairingSession = PairingSession(),
    private val bindAddress: String = "0.0.0.0"
) {
    private val running = AtomicBoolean(false)
    private val frameSeq = AtomicLong(0L)

    @Volatile private var httpSocket: ServerSocket? = null
    @Volatile private var httpsSocket: SSLServerSocket? = null
    @Volatile private var activeWsSocket: Socket? = null
    @Volatile private var activeWsOutput: OutputStream? = null
    private val wsWriteLock = Any()

    @Volatile private var workerPool: ExecutorService? = null
    @Volatile private var acceptThreadHttp: Thread? = null
    @Volatile private var acceptThreadHttps: Thread? = null
    @Volatile private var pingThread: Thread? = null
    @Volatile private var lastPingSentNano: Long = 0L

    private val _telemetry = MutableStateFlow(
        StreamTelemetry(
            httpPort = httpPort,
            httpsPort = httpsPort,
            pairingPin = pairingSession.currentPin()
        )
    )
    val telemetry: StateFlow<StreamTelemetry> = _telemetry.asStateFlow()

    private val _latestFrame = MutableStateFlow<ReceivedVideoFrame?>(null)
    val latestFrame: StateFlow<ReceivedVideoFrame?> = _latestFrame.asStateFlow()

    @Volatile private var actualHttpPort: Int = httpPort
    @Volatile private var actualHttpsPort: Int = httpsPort
    @Volatile private var cachedSenderHtml: String = ""

    fun start() {
        if (!running.compareAndSet(false, true)) return

        val lanIp = localIpProvider()
        val pin = pairingSession.currentPin()
        cachedSenderHtml = runCatching { senderHtmlProvider() }
            .getOrElse { "<html><body><h1>LUMEN Sender Error</h1><p>sender.html missing</p></body></html>" }

        val pool = Executors.newCachedThreadPool()
        workerPool = pool

        var httpOk = false
        var httpsOk = false
        var tlsFp: String? = null
        var startupError: String? = null

        try {
            val server = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(InetAddress.getByName(bindAddress), httpPort), 16)
            }
            actualHttpPort = server.localPort
            httpSocket = server
            httpOk = true
            acceptThreadHttp = Thread({ acceptLoop(server, pool, "HTTP") }, "lumen-http-accept").apply {
                isDaemon = true
                start()
            }
        } catch (e: Exception) {
            startupError = "HTTP port $httpPort bind failed: ${e.message}"
        }

        try {
            val tlsBundle = SelfSignedTlsFactory.createSessionTlsContext(lanIp)
            val sslFactory = tlsBundle.sslContext.serverSocketFactory
            val sslServer = (sslFactory.createServerSocket() as SSLServerSocket).apply {
                reuseAddress = true
                bind(InetSocketAddress(InetAddress.getByName(bindAddress), httpsPort), 16)
            }
            actualHttpsPort = sslServer.localPort
            httpsSocket = sslServer
            httpsOk = true
            tlsFp = tlsBundle.sha256Fingerprint
            acceptThreadHttps = Thread({ acceptLoop(sslServer, pool, "HTTPS") }, "lumen-https-accept").apply {
                isDaemon = true
                start()
            }
        } catch (e: Exception) {
            val err = "HTTPS port $httpsPort TLS setup failed: ${e.message}"
            startupError = if (startupError == null) err else "$startupError; $err"
        }

        if (!httpOk && !httpsOk) {
            running.set(false)
            pool.shutdownNow()
            workerPool = null
            _telemetry.value = StreamTelemetry(
                isListening = false,
                httpPort = httpPort,
                httpsPort = httpsPort,
                lanIpv4 = lanIp,
                pairingPin = pin,
                statusMessage = "Failed to start receiver",
                lastError = startupError
            )
            return
        }

        startPingLoop()

        _telemetry.value = StreamTelemetry(
            isListening = true,
            httpActive = httpOk,
            httpsActive = httpsOk,
            httpPort = actualHttpPort,
            httpsPort = actualHttpsPort,
            lanIpv4 = lanIp,
            tlsFingerprint = tlsFp,
            pairingPin = pin,
            statusMessage = "Waiting for laptop pairing",
            lastError = startupError
        )
    }

    fun rotatePin(): String {
        val newPin = pairingSession.rotatePin()
        closeActiveWebSocket(sendDisconnect = true)
        _latestFrame.value = null
        val cur = _telemetry.value
        _telemetry.value = cur.copy(
            pairingPin = newPin,
            lockedOutSeconds = 0L,
            isPeerConnected = false,
            isStreaming = false,
            isPaused = false,
            peerAddress = null,
            measuredFps = 0f,
            rttMs = null,
            estOneWayLatencyMs = null,
            statusMessage = if (cur.isListening) "PIN rotated — waiting for laptop pairing" else "Receiver stopped"
        )
        return newPin
    }

    fun refreshNetworkIp() {
        val lanIp = localIpProvider()
        _telemetry.value = _telemetry.value.copy(lanIpv4 = lanIp)
    }

    fun setRemotePaused(paused: Boolean) {
        val type = if (paused) "pause" else "resume"
        sendWsText("""{"type":"$type"}""")
        _telemetry.value = _telemetry.value.copy(
            isPaused = paused,
            statusMessage = if (paused) "Paused" else if (_telemetry.value.isStreaming) "Streaming live" else _telemetry.value.statusMessage
        )
    }

    fun disconnectPeer() {
        pairingSession.invalidateSession()
        closeActiveWebSocket(sendDisconnect = true)
        _latestFrame.value = null
        val cur = _telemetry.value
        _telemetry.value = cur.copy(
            isPeerConnected = false,
            isStreaming = false,
            isPaused = false,
            peerAddress = null,
            measuredFps = 0f,
            rttMs = null,
            estOneWayLatencyMs = null,
            statusMessage = if (cur.isListening) "Peer disconnected — waiting for pairing" else "Receiver stopped"
        )
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        pairingSession.invalidateSession()
        closeActiveWebSocket(sendDisconnect = true)
        runCatching { httpSocket?.close() }
        runCatching { httpsSocket?.close() }
        httpSocket = null
        httpsSocket = null
        pingThread?.interrupt()
        pingThread = null
        workerPool?.shutdownNow()
        workerPool = null
        _latestFrame.value = null
        _telemetry.value = StreamTelemetry(
            isListening = false,
            httpPort = actualHttpPort,
            httpsPort = actualHttpsPort,
            lanIpv4 = _telemetry.value.lanIpv4,
            pairingPin = pairingSession.currentPin(),
            statusMessage = "Receiver stopped"
        )
    }

    private fun acceptLoop(server: ServerSocket, pool: ExecutorService, label: String) {
        while (running.get()) {
            try {
                val client = server.accept()
                pool.execute { handleClient(client, label) }
            } catch (_: IOException) {
                if (!running.get()) break
            } catch (e: Exception) {
                if (running.get()) {
                    _telemetry.value = _telemetry.value.copy(lastError = "$label accept error: ${e.message}")
                }
            }
        }
    }

    private fun handleClient(socket: Socket, label: String) {
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 10_000
            val input = BufferedInputStream(socket.getInputStream(), 16 * 1024)
            val output = socket.getOutputStream()

            val requestLine = readAsciiLine(input, MAX_HEADER_LINE) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                sendHttpJson(output, 400, "Bad Request", """{"error":"Malformed request"}""")
                return
            }
            val method = parts[0].uppercase()
            val rawTarget = parts[1]
            val path = rawTarget.substringBefore('?')
            val query = rawTarget.substringAfter('?', "")

            val headers = readHeaders(input) ?: run {
                sendHttpJson(output, 400, "Bad Request", """{"error":"Invalid headers"}""")
                return
            }

            when {
                method == "GET" && (path == "/" || path == "/sender" || path == "/index.html") -> {
                    sendHttpHtml(output, cachedSenderHtml)
                }
                method == "GET" && path == "/api/status" -> {
                    val cur = _telemetry.value
                    sendHttpJson(
                        output,
                        200,
                        "OK",
                        """{"ok":true,"app":"LUMEN","paired":${cur.isPeerConnected},"streaming":${cur.isStreaming}}"""
                    )
                }
                method == "POST" && path == "/api/pair" -> {
                    handlePairRequest(input, output, headers)
                }
                method == "GET" && path == "/ws/stream" -> {
                    handleWebSocketUpgrade(socket, input, output, query, headers)
                }
                else -> {
                    sendHttpJson(output, 404, "Not Found", """{"error":"Not found"}""")
                }
            }
        } catch (_: SocketTimeoutException) {
            // Normal idle browser connection timeout
        } catch (_: EOFException) {
            // Normal disconnect
        } catch (e: Exception) {
            if (running.get()) {
                _telemetry.value = _telemetry.value.copy(lastError = "$label client error: ${e.message}")
            }
        } finally {
            if (socket !== activeWsSocket) {
                runCatching { socket.close() }
            }
        }
    }

    private fun handlePairRequest(
        input: InputStream,
        output: OutputStream,
        headers: Map<String, String>
    ) {
        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLength !in 0..MAX_PAIR_BODY) {
            sendHttpJson(output, 413, "Payload Too Large", """{"error":"Body too large"}""")
            return
        }
        val bodyBytes = readExactly(input, contentLength)
        val body = String(bodyBytes, StandardCharsets.UTF_8)
        val pin = extractJsonString(body, "pin").orEmpty()

        when (val res = pairingSession.authenticate(pin)) {
            is PairResult.Success -> {
                _telemetry.value = _telemetry.value.copy(
                    lockedOutSeconds = 0L,
                    lastError = null,
                    statusMessage = "Laptop paired — awaiting video stream"
                )
                sendHttpJson(output, 200, "OK", """{"token":"${res.token}","wsPath":"/ws/stream"}""")
            }
            is PairResult.InvalidPin -> {
                _telemetry.value = _telemetry.value.copy(
                    lockedOutSeconds = 0L,
                    lastError = "Rejected invalid pairing PIN (${res.attemptsRemaining} attempts left)"
                )
                sendHttpJson(
                    output,
                    401,
                    "Unauthorized",
                    """{"error":"Invalid PIN. ${res.attemptsRemaining} attempts remaining."}"""
                )
            }
            is PairResult.LockedOut -> {
                _telemetry.value = _telemetry.value.copy(
                    lockedOutSeconds = res.retryAfterSeconds,
                    lastError = "Pairing locked out for ${res.retryAfterSeconds}s after repeated bad PINs"
                )
                sendHttpJson(
                    output,
                    429,
                    "Too Many Requests",
                    """{"error":"Too many failed attempts. Try again in ${res.retryAfterSeconds}s."}"""
                )
            }
        }
    }

    private fun handleWebSocketUpgrade(
        socket: Socket,
        input: InputStream,
        output: OutputStream,
        query: String,
        headers: Map<String, String>
    ) {
        val token = parseQueryParam(query, "token")
        if (!pairingSession.isTokenValid(token)) {
            sendHttpJson(output, 401, "Unauthorized", """{"error":"Missing or invalid session token"}""")
            return
        }

        val upgrade = headers["upgrade"]?.lowercase()
        val wsKey = headers["sec-websocket-key"]
        if (upgrade != "websocket" || wsKey.isNullOrBlank()) {
            sendHttpJson(output, 400, "Bad Request", """{"error":"Expected WebSocket upgrade"}""")
            return
        }

        val acceptKey = computeWebSocketAccept(wsKey.trim())
        val response = buildString {
            append("HTTP/1.1 101 Switching Protocols\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Accept: $acceptKey\r\n")
            append("\r\n")
        }
        output.write(response.toByteArray(StandardCharsets.US_ASCII))
        output.flush()

        // Replace any previous active peer cleanly
        closeActiveWebSocket(sendDisconnect = true)
        socket.soTimeout = 0 // persistent stream
        activeWsSocket = socket
        activeWsOutput = output

        val peerIp = socket.inetAddress?.hostAddress ?: "laptop"
        _telemetry.value = _telemetry.value.copy(
            isPeerConnected = true,
            isStreaming = false,
            isPaused = false,
            peerAddress = peerIp,
            measuredFps = 0f,
            statusMessage = "Connected to $peerIp",
            lastError = null
        )

        runWebSocketLoop(socket, input, output)
    }

    private fun runWebSocketLoop(socket: Socket, input: InputStream, output: OutputStream) {
        var framesWindow = 0
        var bytesWindow = 0L
        var totalFrames = 0L
        var totalBytes = 0L
        var windowStartNano = System.nanoTime()

        var fragOpcode = -1
        val fragBuffer = ByteArrayOutputStream()

        try {
            while (running.get() && activeWsSocket === socket && !socket.isClosed) {
                val b0 = input.read()
                if (b0 == -1) break
                val b1 = input.read()
                if (b1 == -1) break

                val fin = (b0 and 0x80) != 0
                val opcode = b0 and 0x0F
                val masked = (b1 and 0x80) != 0
                if (!masked) {
                    // RFC 6455 requires client-to-server frames to be masked
                    sendWsCloseFrame(output, 1002)
                    break
                }

                var payloadLen = (b1 and 0x7F).toLong()
                when (payloadLen) {
                    126L -> {
                        val ext = readExactly(input, 2)
                        payloadLen = (((ext[0].toInt() and 0xFF) shl 8) or (ext[1].toInt() and 0xFF)).toLong()
                    }
                    127L -> {
                        val ext = readExactly(input, 8)
                        var len = 0L
                        for (i in 0 until 8) {
                            len = (len shl 8) or (ext[i].toLong() and 0xFFL)
                        }
                        payloadLen = len
                    }
                }

                if (payloadLen < 0 || payloadLen > MAX_WS_FRAME_BYTES) {
                    sendWsCloseFrame(output, 1009)
                    break
                }

                val maskKey = readExactly(input, 4)
                val payload = readExactly(input, payloadLen.toInt())
                for (i in payload.indices) {
                    payload[i] = (payload[i].toInt() xor maskKey[i and 3].toInt()).toByte()
                }

                when (opcode) {
                    OP_CLOSE -> {
                        sendWsCloseFrame(output, 1000)
                        break
                    }
                    OP_PING -> {
                        sendWsFrame(output, OP_PONG, payload)
                    }
                    OP_PONG -> {
                        val sent = lastPingSentNano
                        if (sent > 0L) {
                            val rtt = ((System.nanoTime() - sent) / 1_000_000L).coerceAtLeast(0L)
                            _telemetry.value = _telemetry.value.copy(rttMs = rtt)
                        }
                    }
                    OP_CONTINUATION -> {
                        if (fragOpcode == -1) continue
                        if (fragBuffer.size() + payload.size > MAX_WS_FRAME_BYTES) {
                            sendWsCloseFrame(output, 1009)
                            break
                        }
                        fragBuffer.write(payload)
                        if (fin) {
                            val full = fragBuffer.toByteArray()
                            val op = fragOpcode
                            fragOpcode = -1
                            fragBuffer.reset()
                            if (op == OP_TEXT) {
                                handleTextMessage(String(full, StandardCharsets.UTF_8))
                            } else if (op == OP_BINARY) {
                                val res = handleBinaryFrame(full)
                                if (res) {
                                    framesWindow++
                                    totalFrames++
                                    bytesWindow += full.size
                                    totalBytes += full.size
                                }
                            }
                        }
                    }
                    OP_TEXT -> {
                        if (fin) {
                            handleTextMessage(String(payload, StandardCharsets.UTF_8))
                        } else {
                            fragOpcode = OP_TEXT
                            fragBuffer.reset()
                            fragBuffer.write(payload)
                        }
                    }
                    OP_BINARY -> {
                        if (fin) {
                            if (handleBinaryFrame(payload)) {
                                framesWindow++
                                totalFrames++
                                bytesWindow += payload.size
                                totalBytes += payload.size
                            }
                        } else {
                            fragOpcode = OP_BINARY
                            fragBuffer.reset()
                            fragBuffer.write(payload)
                        }
                    }
                }

                val nowNano = System.nanoTime()
                val elapsedSec = (nowNano - windowStartNano) / 1_000_000_000.0
                if (elapsedSec >= 0.75 && framesWindow > 0) {
                    val fps = (framesWindow / elapsedSec).toFloat()
                    val avgKb = (bytesWindow.toFloat() / framesWindow) / 1024f
                    _telemetry.value = _telemetry.value.copy(
                        isStreaming = true,
                        measuredFps = fps,
                        avgFrameKb = avgKb,
                        totalFrames = totalFrames,
                        totalBytes = totalBytes,
                        statusMessage = if (_telemetry.value.isPaused) "Paused" else "Streaming live"
                    )
                    framesWindow = 0
                    bytesWindow = 0L
                    windowStartNano = nowNano
                }
            }
        } catch (_: EOFException) {
            // Clean peer close
        } catch (e: IOException) {
            if (running.get() && activeWsSocket === socket) {
                _telemetry.value = _telemetry.value.copy(lastError = "Stream disconnected: ${e.message}")
            }
        } finally {
            if (activeWsSocket === socket) {
                activeWsSocket = null
                activeWsOutput = null
                val cur = _telemetry.value
                _telemetry.value = cur.copy(
                    isPeerConnected = false,
                    isStreaming = false,
                    isPaused = false,
                    peerAddress = null,
                    measuredFps = 0f,
                    statusMessage = if (running.get()) "Waiting for laptop pairing" else "Receiver stopped"
                )
            }
            runCatching { socket.close() }
        }
    }

    private fun handleBinaryFrame(payload: ByteArray): Boolean {
        if (payload.size <= 8) return false
        var senderTs = 0L
        for (i in 0 until 8) {
            senderTs = (senderTs shl 8) or (payload[i].toLong() and 0xFFL)
        }
        val jpegBytes = payload.copyOfRange(8, payload.size)
        val receivedTs = System.currentTimeMillis()
        val seq = frameSeq.incrementAndGet()
        _latestFrame.value = ReceivedVideoFrame(
            sequence = seq,
            jpegBytes = jpegBytes,
            senderEpochMs = senderTs,
            receivedEpochMs = receivedTs
        )

        val estOneWay = if (senderTs > 0L) {
            (receivedTs - senderTs).takeIf { it in 0L..60_000L }
        } else {
            null
        }
        val cur = _telemetry.value
        if (!cur.isStreaming || estOneWay != cur.estOneWayLatencyMs) {
            _telemetry.value = cur.copy(
                isStreaming = true,
                estOneWayLatencyMs = estOneWay,
                statusMessage = if (cur.isPaused) "Paused" else "Streaming live"
            )
        }
        return true
    }

    private fun handleTextMessage(text: String) {
        val type = extractJsonString(text, "type") ?: return
        when (type) {
            "ping" -> {
                val t = extractJsonLong(text, "t") ?: 0L
                sendWsText("""{"type":"pong","t":$t}""")
            }
            "hello" -> {
                val w = extractJsonLong(text, "width")?.toInt() ?: _telemetry.value.frameWidth
                val h = extractJsonLong(text, "height")?.toInt() ?: _telemetry.value.frameHeight
                val fps = extractJsonLong(text, "targetFps")?.toInt() ?: _telemetry.value.targetFps
                _telemetry.value = _telemetry.value.copy(
                    frameWidth = w,
                    frameHeight = h,
                    targetFps = fps
                )
            }
            "pause" -> {
                _telemetry.value = _telemetry.value.copy(isPaused = true, statusMessage = "Paused by laptop")
            }
            "resume" -> {
                _telemetry.value = _telemetry.value.copy(isPaused = false, statusMessage = "Streaming live")
            }
            "bye" -> {
                _telemetry.value = _telemetry.value.copy(
                    isStreaming = false,
                    isPaused = false,
                    measuredFps = 0f,
                    statusMessage = "Connected (share stopped)"
                )
            }
        }
    }

    private fun startPingLoop() {
        pingThread?.interrupt()
        pingThread = Thread({
            while (running.get()) {
                try {
                    Thread.sleep(2500L)
                    val out = activeWsOutput ?: continue
                    lastPingSentNano = System.nanoTime()
                    sendWsFrame(out, OP_PING, byteArrayOf(0x4C, 0x55))
                } catch (_: InterruptedException) {
                    break
                } catch (_: Exception) {
                    // Socket may be closing
                }
            }
        }, "lumen-ws-ping").apply {
            isDaemon = true
            start()
        }
    }

    private fun closeActiveWebSocket(sendDisconnect: Boolean) {
        val sock = activeWsSocket
        val out = activeWsOutput
        activeWsSocket = null
        activeWsOutput = null
        if (sendDisconnect && out != null) {
            runCatching { sendWsTextDirect(out, """{"type":"disconnect"}""") }
            runCatching { sendWsCloseFrame(out, 1000) }
        }
        runCatching { sock?.close() }
    }

    private fun sendWsText(json: String) {
        val out = activeWsOutput ?: return
        runCatching { sendWsTextDirect(out, json) }
    }

    private fun sendWsTextDirect(out: OutputStream, json: String) {
        sendWsFrame(out, OP_TEXT, json.toByteArray(StandardCharsets.UTF_8))
    }

    private fun sendWsCloseFrame(out: OutputStream, code: Int) {
        val payload = byteArrayOf(((code ushr 8) and 0xFF).toByte(), (code and 0xFF).toByte())
        runCatching { sendWsFrame(out, OP_CLOSE, payload) }
    }

    private fun sendWsFrame(out: OutputStream, opcode: Int, payload: ByteArray) {
        synchronized(wsWriteLock) {
            out.write(0x80 or (opcode and 0x0F))
            val len = payload.size
            when {
                len <= 125 -> out.write(len)
                len <= 65535 -> {
                    out.write(126)
                    out.write((len ushr 8) and 0xFF)
                    out.write(len and 0xFF)
                }
                else -> {
                    out.write(127)
                    val l = len.toLong()
                    for (shift in 56 downTo 0 step 8) {
                        out.write(((l ushr shift) and 0xFFL).toInt())
                    }
                }
            }
            out.write(payload)
            out.flush()
        }
    }

    private fun sendHttpHtml(output: OutputStream, html: String) {
        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun sendHttpJson(output: OutputStream, code: Int, reason: String, json: String) {
        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun readAsciiLine(input: InputStream, maxLen: Int): String? {
        val out = ByteArrayOutputStream()
        while (out.size() < maxLen) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString("US-ASCII")
            if (b == '\n'.code) {
                val raw = out.toByteArray()
                val end = if (raw.isNotEmpty() && raw.last() == '\r'.code.toByte()) raw.size - 1 else raw.size
                return String(raw, 0, end, StandardCharsets.US_ASCII)
            }
            out.write(b)
        }
        return null
    }

    private fun readHeaders(input: InputStream): Map<String, String>? {
        val headers = LinkedHashMap<String, String>()
        var count = 0
        while (count++ < MAX_HEADER_COUNT) {
            val line = readAsciiLine(input, MAX_HEADER_LINE) ?: return null
            if (line.isEmpty()) return headers
            val colon = line.indexOf(':')
            if (colon <= 0) return null
            val key = line.substring(0, colon).trim().lowercase()
            val value = line.substring(colon + 1).trim()
            headers[key] = value
        }
        return null
    }

    private fun readExactly(input: InputStream, length: Int): ByteArray {
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buf, offset, length - offset)
            if (read == -1) throw EOFException("Unexpected EOF after $offset/$length bytes")
            offset += read
        }
        return buf
    }

    companion object {
        const val DEFAULT_HTTP_PORT = 8080
        const val DEFAULT_HTTPS_PORT = 8443

        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        private const val MAX_HEADER_LINE = 4096
        private const val MAX_HEADER_COUNT = 64
        private const val MAX_PAIR_BODY = 1024
        private const val MAX_WS_FRAME_BYTES = 8 * 1024 * 1024

        private const val OP_CONTINUATION = 0x0
        private const val OP_TEXT = 0x1
        private const val OP_BINARY = 0x2
        private const val OP_CLOSE = 0x8
        private const val OP_PING = 0x9
        private const val OP_PONG = 0xA

        fun computeWebSocketAccept(secWebSocketKey: String): String {
            val digest = MessageDigest.getInstance("SHA-1")
                .digest((secWebSocketKey + WS_GUID).toByteArray(StandardCharsets.US_ASCII))
            return Base64.getEncoder().encodeToString(digest)
        }

        fun parseQueryParam(query: String, name: String): String? {
            if (query.isBlank()) return null
            return query.split('&')
                .mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) null
                    else pair.substring(0, idx) to pair.substring(idx + 1)
                }
                .firstOrNull { it.first == name }
                ?.second
                ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
        }

        private val JSON_STRING_CACHE = mutableMapOf<String, Regex>()
        private val JSON_LONG_CACHE = mutableMapOf<String, Regex>()

        fun extractJsonString(json: String, key: String): String? {
            val regex = synchronized(JSON_STRING_CACHE) {
                JSON_STRING_CACHE.getOrPut(key) {
                    Regex(""""${Regex.escape(key)}"\s*:\s*"([^"\\]*)"""")
                }
            }
            return regex.find(json)?.groupValues?.getOrNull(1)
        }

        fun extractJsonLong(json: String, key: String): Long? {
            val regex = synchronized(JSON_LONG_CACHE) {
                JSON_LONG_CACHE.getOrPut(key) {
                    Regex(""""${Regex.escape(key)}"\s*:\s*(-?\d+)""")
                }
            }
            return regex.find(json)?.groupValues?.getOrNull(1)?.toLongOrNull()
        }
    }
}
