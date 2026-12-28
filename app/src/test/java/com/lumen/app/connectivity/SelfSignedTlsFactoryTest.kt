package com.lumen.app.connectivity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class SelfSignedTlsFactoryTest {

    @Test
    fun generatesValidEcCertificateWithExpectedSans() {
        val bundle = SelfSignedTlsFactory.createSessionTlsContext(lanIpv4 = "192.168.1.42")
        val cert = bundle.certificate

        assertEquals(3, cert.version)
        cert.checkValidity()
        cert.verify(cert.publicKey)
        assertTrue(bundle.sha256Fingerprint.contains(":"))

        val sans = cert.subjectAlternativeNames.orEmpty()
        val dnsNames = sans.filter { it[0] == 2 }.map { it[1].toString() }
        val ips = sans.filter { it[0] == 7 }.map { it[1].toString() }

        assertTrue(dnsNames.contains("localhost"))
        assertTrue(ips.contains("127.0.0.1"))
        assertTrue(ips.contains("192.168.1.42"))
    }

    @Test
    fun performsRealLoopbackTlsHandshake() {
        val bundle = SelfSignedTlsFactory.createSessionTlsContext(lanIpv4 = "192.168.1.50")
        val server = bundle.sslContext.serverSocketFactory.createServerSocket(0, 4, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        val port = server.localPort
        val serverError = AtomicReference<Throwable?>(null)

        val serverThread = Thread {
            try {
                server.accept().use { sock ->
                    val input = sock.getInputStream()
                    val buf = ByteArray(16)
                    val n = input.read(buf)
                    val out = sock.getOutputStream()
                    out.write(buf, 0, n)
                    out.flush()
                }
            } catch (t: Throwable) {
                serverError.set(t)
            } finally {
                server.close()
            }
        }.apply { start() }

        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        val clientCtx = SSLContext.getInstance("TLS").apply { init(null, trustAll, SecureRandom()) }
        clientCtx.socketFactory.createSocket("127.0.0.1", port).use { sock ->
            val msg = "LUMEN-TLS".toByteArray()
            sock.getOutputStream().write(msg)
            sock.getOutputStream().flush()
            val echo = ByteArray(msg.size)
            val n = sock.getInputStream().read(echo)
            assertEquals(msg.size, n)
            assertEquals("LUMEN-TLS", String(echo))
        }

        serverThread.join(3000L)
        assertEquals(null, serverError.get())
    }
}
