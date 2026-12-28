package com.lumen.app.connectivity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

class EmbeddedSenderServerTest {

    @Test
    fun networkSelectorPrefersPrivateWifiOverCellularAndVpn() {
        val candidates = listOf(
            NetworkInterfaceCandidate("rmnet_data0", "10.50.1.2", isLoopback = false, isUp = true),
            NetworkInterfaceCandidate("tun0", "10.8.0.6", isLoopback = false, isUp = true),
            NetworkInterfaceCandidate("lo", "127.0.0.1", isLoopback = true, isUp = true),
            NetworkInterfaceCandidate("wlan0", "192.168.1.44", isLoopback = false, isUp = true)
        )
        assertEquals("192.168.1.44", LocalNetworkSelector.pickPreferredIpv4(candidates))
    }

    @Test
    fun servesHtmlRejectsUnauthWsAndAcceptsAuthenticatedMaskedBinaryFrame() {
        val pairing = PairingSession()
        val pin = pairing.currentPin()
        val server = EmbeddedSenderServer(
            senderHtmlProvider = { "<html><title>LUMEN Test</title></html>" },
            localIpProvider = { "127.0.0.1" },
            httpPort = 0,
            httpsPort = 0,
            pairingSession = pairing,
            bindAddress = "127.0.0.1"
        )
        server.start()
        try {
            val port = server.telemetry.value.httpPort
            assertTrue(server.telemetry.value.isListening)
            assertTrue(port > 0)

            // 1. Serves embedded sender HTML
            val htmlResp = sendRawHttp(port, "GET / HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n")
            assertTrue(htmlResp.startsWith("HTTP/1.1 200 OK"))
            assertTrue(htmlResp.contains("LUMEN Test"))

            // 2. Rejects unauthenticated WebSocket upgrade with 401
            val unauthWs = sendRawHttp(
                port,
                "GET /ws/stream?token=invalid HTTP/1.1\r\n" +
                    "Host: localhost\r\n" +
                    "Upgrade: websocket\r\n" +
                    "Connection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n" +
                    "Sec-WebSocket-Version: 13\r\n\r\n"
            )
            assertTrue(unauthWs.startsWith("HTTP/1.1 401"))

            // 3. Rejects invalid PIN
            val badPairBody = """{"pin":"${if (pin == "000000") "999999" else "000000"}"}"""
            val badPair = sendRawHttp(
                port,
                "POST /api/pair HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\nContent-Length: ${badPairBody.length}\r\nConnection: close\r\n\r\n$badPairBody"
            )
            assertTrue(badPair.startsWith("HTTP/1.1 401"))

            // 4. Accepts valid PIN and returns session token
            val goodPairBody = """{"pin":"$pin"}"""
            val goodPair = sendRawHttp(
                port,
                "POST /api/pair HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\nContent-Length: ${goodPairBody.length}\r\nConnection: close\r\n\r\n$goodPairBody"
            )
            assertTrue(goodPair.startsWith("HTTP/1.1 200 OK"))
            val bodyJson = goodPair.substringAfter("\r\n\r\n")
            val token = EmbeddedSenderServer.extractJsonString(bodyJson, "token")
            assertNotNull(token)

            // 5. Upgrade authenticated WebSocket and send hello + binary frame
            val expectedAccept = EmbeddedSenderServer.computeWebSocketAccept("dGhlIHNhbXBsZSBub25jZQ==")
            assertEquals("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=", expectedAccept) // RFC 6455 test vector

            Socket("127.0.0.1", port).use { sock ->
                sock.soTimeout = 3000
                val out = sock.getOutputStream()
                val input = BufferedInputStream(sock.getInputStream())

                val req = "GET /ws/stream?token=$token HTTP/1.1\r\n" +
                    "Host: localhost\r\n" +
                    "Upgrade: websocket\r\n" +
                    "Connection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n" +
                    "Sec-WebSocket-Version: 13\r\n\r\n"
                out.write(req.toByteArray(StandardCharsets.US_ASCII))
                out.flush()

                val respBuf = ByteArray(1024)
                val n = input.read(respBuf)
                val upgradeResp = String(respBuf, 0, n, StandardCharsets.US_ASCII)
                assertTrue(upgradeResp.startsWith("HTTP/1.1 101 Switching Protocols"))
                assertTrue(upgradeResp.contains(expectedAccept))

                // Send masked hello text frame
                val hello = """{"type":"hello","width":640,"height":360,"targetFps":15}""".toByteArray(StandardCharsets.UTF_8)
                writeMaskedWsFrame(out, 0x1, hello)

                // Send masked binary frame with 8-byte epoch timestamp + fake JPEG header bytes
                val ts = System.currentTimeMillis()
                val frame = ByteBuffer.allocate(8 + 6)
                    .putLong(ts)
                    .put(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0xFF.toByte(), 0xD9.toByte()))
                    .array()
                writeMaskedWsFrame(out, 0x2, frame)

                // Wait briefly for server loop to publish frame
                val deadline = System.currentTimeMillis() + 2000L
                while (server.latestFrame.value == null && System.currentTimeMillis() < deadline) {
                    Thread.sleep(25L)
                }

                val received = server.latestFrame.value
                assertNotNull(received)
                assertEquals(6, received!!.jpegBytes.size)
                assertEquals(ts, received.senderEpochMs)
                assertEquals(640, server.telemetry.value.frameWidth)
                assertEquals(360, server.telemetry.value.frameHeight)
                assertTrue(server.telemetry.value.isStreaming)
            }
        } finally {
            server.stop()
        }
        assertEquals(false, server.telemetry.value.isListening)
    }

    private fun sendRawHttp(port: Int, raw: String): String {
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3000
            sock.getOutputStream().write(raw.toByteArray(StandardCharsets.US_ASCII))
            sock.getOutputStream().flush()
            return sock.getInputStream().bufferedReader(StandardCharsets.UTF_8).readText()
        }
    }

    private fun writeMaskedWsFrame(out: OutputStream, opcode: Int, payload: ByteArray) {
        val mask = byteArrayOf(0x12, 0x34, 0x56, 0x78)
        out.write(0x80 or opcode)
        if (payload.size <= 125) {
            out.write(0x80 or payload.size)
        } else {
            out.write(0x80 or 126)
            out.write((payload.size ushr 8) and 0xFF)
            out.write(payload.size and 0xFF)
        }
        out.write(mask)
        val masked = ByteArray(payload.size)
        for (i in payload.indices) {
            masked[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
        }
        out.write(masked)
        out.flush()
    }
}
