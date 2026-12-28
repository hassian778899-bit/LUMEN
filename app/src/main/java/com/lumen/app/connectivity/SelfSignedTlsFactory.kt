package com.lumen.app.connectivity

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.Inet4Address
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

data class SelfSignedTlsBundle(
    val sslContext: SSLContext,
    val certificate: X509Certificate,
    val sha256Fingerprint: String,
    val sanHostnames: List<String>,
    val sanIpAddresses: List<String>
)

/**
 * Pure-Kotlin ASN.1 DER X.509 v3 self-signed EC P-256 certificate generator.
 * Enables local Wi-Fi HTTPS (required by Chrome/Edge for getDisplayMedia())
 * with zero external dependencies and unique per-session in-memory keys.
 */
object SelfSignedTlsFactory {

    private val OID_ECDSA_SHA256 = intArrayOf(1, 2, 840, 10045, 4, 3, 2)
    private val OID_COMMON_NAME = intArrayOf(2, 5, 4, 3)
    private val OID_ORGANIZATION = intArrayOf(2, 5, 4, 10)
    private val OID_BASIC_CONSTRAINTS = intArrayOf(2, 5, 29, 19)
    private val OID_KEY_USAGE = intArrayOf(2, 5, 29, 15)
    private val OID_EXT_KEY_USAGE = intArrayOf(2, 5, 29, 37)
    private val OID_SERVER_AUTH = intArrayOf(1, 3, 6, 1, 5, 5, 7, 3, 1)
    private val OID_SUBJECT_ALT_NAME = intArrayOf(2, 5, 29, 17)

    fun createSessionTlsContext(lanIpv4: String? = null): SelfSignedTlsBundle {
        val random = SecureRandom()
        val keyPairGen = KeyPairGenerator.getInstance("EC")
        keyPairGen.initialize(ECGenParameterSpec("secp256r1"), random)
        val keyPair = keyPairGen.generateKeyPair()

        val dnsNames = listOf("localhost")
        val ipAddresses = buildList {
            add("127.0.0.1")
            if (!lanIpv4.isNullOrBlank() && lanIpv4 != "127.0.0.1" && LocalNetworkSelector.isPrivateLanIpv4(lanIpv4)) {
                add(lanIpv4)
            }
        }.distinct()

        val nowMs = System.currentTimeMillis()
        val notBefore = Date(nowMs - 24L * 60L * 60L * 1000L) // tolerate minor clock skew
        val notAfter = Date(nowMs + 30L * 24L * 60L * 60L * 1000L)

        val serialBytes = ByteArray(8)
        random.nextBytes(serialBytes)
        serialBytes[0] = (serialBytes[0].toInt() and 0x7F).toByte()
        if (serialBytes.all { it.toInt() == 0 }) serialBytes[7] = 1
        val serial = BigInteger(1, serialBytes)

        val sigAlgSeq = derSequence(derOid(OID_ECDSA_SHA256))
        val nameSeq = buildDistinguishedName(commonName = "LUMEN Local Receiver", org = "LUMEN")
        val validitySeq = derSequence(derUtcTime(notBefore), derUtcTime(notAfter))
        val spki = keyPair.public.encoded
        val extensions = buildExtensions(dnsNames, ipAddresses)

        val tbsCert = derSequence(
            derContextExplicit(0, derInteger(BigInteger.valueOf(2))), // v3
            derInteger(serial),
            sigAlgSeq,
            nameSeq, // issuer
            validitySeq,
            nameSeq, // subject
            spki,
            derContextExplicit(3, extensions)
        )

        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(keyPair.private, random)
        signer.update(tbsCert)
        val sigBytes = signer.sign()

        val certDer = derSequence(
            tbsCert,
            sigAlgSeq,
            derBitString(sigBytes)
        )

        val certFactory = CertificateFactory.getInstance("X.509")
        val certificate = certFactory.generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate

        val keyStorePassword = ByteArray(16).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }.toCharArray()
        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType())
        keyStore.load(null, null)
        keyStore.setKeyEntry("lumen-local", keyPair.private, keyStorePassword, arrayOf(certificate))

        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(keyStore, keyStorePassword)

        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(kmf.keyManagers, null, random)

        return SelfSignedTlsBundle(
            sslContext = sslContext,
            certificate = certificate,
            sha256Fingerprint = computeSha256Fingerprint(certificate.encoded),
            sanHostnames = dnsNames,
            sanIpAddresses = ipAddresses
        )
    }

    private fun buildDistinguishedName(commonName: String, org: String): ByteArray {
        val cnRdn = derSet(derSequence(derOid(OID_COMMON_NAME), derUtf8String(commonName)))
        val orgRdn = derSet(derSequence(derOid(OID_ORGANIZATION), derUtf8String(org)))
        return derSequence(orgRdn, cnRdn)
    }

    private fun buildExtensions(dnsNames: List<String>, ipAddresses: List<String>): ByteArray {
        // BasicConstraints: CA = FALSE (critical)
        val basicConstraints = derExtension(OID_BASIC_CONSTRAINTS, critical = true, value = derSequence())

        // KeyUsage: digitalSignature (bit 0) (critical)
        val keyUsage = derExtension(OID_KEY_USAGE, critical = true, value = derBitString(byteArrayOf(0x80.toByte()), unusedBits = 7))

        // ExtendedKeyUsage: id-kp-serverAuth
        val extKeyUsage = derExtension(OID_EXT_KEY_USAGE, critical = false, value = derSequence(derOid(OID_SERVER_AUTH)))

        // SubjectAltName: DNS and IPv4 GeneralNames
        val generalNames = mutableListOf<ByteArray>()
        for (dns in dnsNames) {
            generalNames.add(derTlv(0x82, dns.toByteArray(StandardCharsets.US_ASCII)))
        }
        for (ip in ipAddresses) {
            val addr = Inet4Address.getByName(ip).address
            generalNames.add(derTlv(0x87, addr))
        }
        val san = derExtension(OID_SUBJECT_ALT_NAME, critical = false, value = derSequence(*generalNames.toTypedArray()))

        return derSequence(basicConstraints, keyUsage, extKeyUsage, san)
    }

    private fun derExtension(oid: IntArray, critical: Boolean, value: ByteArray): ByteArray {
        return if (critical) {
            derSequence(derOid(oid), derBoolean(true), derOctetString(value))
        } else {
            derSequence(derOid(oid), derOctetString(value))
        }
    }

    private fun computeSha256Fingerprint(encoded: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(encoded)
        return digest.take(12).joinToString(":") { "%02X".format(it) }
    }

    private fun derSequence(vararg elements: ByteArray): ByteArray = derTlv(0x30, concat(*elements))
    private fun derSet(vararg elements: ByteArray): ByteArray = derTlv(0x31, concat(*elements))
    private fun derContextExplicit(tagNum: Int, content: ByteArray): ByteArray = derTlv(0xA0 or tagNum, content)
    private fun derOctetString(content: ByteArray): ByteArray = derTlv(0x04, content)
    private fun derUtf8String(text: String): ByteArray = derTlv(0x0C, text.toByteArray(StandardCharsets.UTF_8))
    private fun derBoolean(value: Boolean): ByteArray = derTlv(0x01, byteArrayOf(if (value) 0xFF.toByte() else 0x00))

    private fun derInteger(value: BigInteger): ByteArray = derTlv(0x02, value.toByteArray())

    private fun derBitString(content: ByteArray, unusedBits: Int = 0): ByteArray {
        val out = ByteArray(content.size + 1)
        out[0] = unusedBits.toByte()
        System.arraycopy(content, 0, out, 1, content.size)
        return derTlv(0x03, out)
    }

    private fun derUtcTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return derTlv(0x17, fmt.format(date).toByteArray(StandardCharsets.US_ASCII))
    }

    private fun derOid(arcs: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            writeBase128(out, arcs[i])
        }
        return derTlv(0x06, out.toByteArray())
    }

    private fun writeBase128(out: ByteArrayOutputStream, value: Int) {
        if (value == 0) {
            out.write(0)
            return
        }
        val buf = IntArray(5)
        var n = value
        var idx = 0
        while (n > 0) {
            buf[idx++] = n and 0x7F
            n = n ushr 7
        }
        for (i in idx - 1 downTo 0) {
            val b = buf[i]
            out.write(if (i > 0) b or 0x80 else b)
        }
    }

    private fun derTlv(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        writeDerLength(out, content.size)
        out.write(content)
        return out.toByteArray()
    }

    private fun writeDerLength(out: ByteArrayOutputStream, length: Int) {
        if (length < 128) {
            out.write(length)
            return
        }
        val bytes = mutableListOf<Int>()
        var n = length
        while (n > 0) {
            bytes.add(n and 0xFF)
            n = n ushr 8
        }
        out.write(0x80 or bytes.size)
        for (i in bytes.size - 1 downTo 0) {
            out.write(bytes[i])
        }
    }

    private fun concat(vararg arrays: ByteArray): ByteArray {
        var total = 0
        for (a in arrays) total += a.size
        val result = ByteArray(total)
        var offset = 0
        for (a in arrays) {
            System.arraycopy(a, 0, result, offset, a.size)
            offset += a.size
        }
        return result
    }
}
