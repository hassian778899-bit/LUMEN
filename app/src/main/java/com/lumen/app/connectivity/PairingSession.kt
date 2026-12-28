package com.lumen.app.connectivity

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

sealed class PairResult {
    data class Success(val token: String) : PairResult()
    data class InvalidPin(val attemptsRemaining: Int) : PairResult()
    data class LockedOut(val retryAfterSeconds: Long) : PairResult()
}

data class PairingSnapshot(
    val pin: String,
    val hasActiveToken: Boolean,
    val failedAttempts: Int,
    val lockedOutSecondsRemaining: Long
)

/**
 * Cryptographic local pairing session manager for laptop-to-phone streaming.
 * Uses constant-time comparisons, a 256-bit session token, and brute-force lockout.
 */
class PairingSession(
    private val maxFailedAttempts: Int = 5,
    private val lockoutDurationMs: Long = 30_000L,
    private val random: SecureRandom = SecureRandom(),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private var currentPin: String = generatePin()
    private var activeToken: String? = null
    private var failedAttempts: Int = 0
    private var lockedUntilMs: Long = 0L

    @Synchronized
    fun snapshot(): PairingSnapshot {
        val now = clockMs()
        val remainingSec = if (lockedUntilMs > now) {
            ((lockedUntilMs - now) + 999L) / 1000L
        } else {
            0L
        }
        return PairingSnapshot(
            pin = currentPin,
            hasActiveToken = activeToken != null,
            failedAttempts = failedAttempts,
            lockedOutSecondsRemaining = remainingSec
        )
    }

    @Synchronized
    fun currentPin(): String = currentPin

    @Synchronized
    fun rotatePin(): String {
        currentPin = generatePin()
        activeToken = null
        failedAttempts = 0
        lockedUntilMs = 0L
        return currentPin
    }

    @Synchronized
    fun invalidateSession() {
        activeToken = null
    }

    @Synchronized
    fun authenticate(submittedPin: String): PairResult {
        val now = clockMs()
        if (lockedUntilMs > now) {
            val retryAfter = ((lockedUntilMs - now) + 999L) / 1000L
            return PairResult.LockedOut(retryAfter)
        }
        if (lockedUntilMs != 0L && now >= lockedUntilMs) {
            lockedUntilMs = 0L
            failedAttempts = 0
        }

        val cleaned = submittedPin.trim()
        val matches = cleaned.length == PIN_LENGTH &&
            constantTimeEquals(cleaned, currentPin)

        if (!matches) {
            failedAttempts += 1
            return if (failedAttempts >= maxFailedAttempts) {
                lockedUntilMs = now + lockoutDurationMs
                PairResult.LockedOut((lockoutDurationMs + 999L) / 1000L)
            } else {
                PairResult.InvalidPin(maxFailedAttempts - failedAttempts)
            }
        }

        failedAttempts = 0
        lockedUntilMs = 0L
        val token = generateTokenHex()
        activeToken = token
        return PairResult.Success(token)
    }

    @Synchronized
    fun isTokenValid(token: String?): Boolean {
        val expected = activeToken ?: return false
        if (token.isNullOrBlank()) return false
        return constantTimeEquals(token.trim(), expected)
    }

    private fun generatePin(): String {
        val num = random.nextInt(1_000_000)
        return num.toString().padStart(PIN_LENGTH, '0')
    }

    private fun generateTokenHex(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(HEX[v ushr 4])
            sb.append(HEX[v and 0x0F])
        }
        return sb.toString()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        val bytesA = a.toByteArray(StandardCharsets.UTF_8)
        val bytesB = b.toByteArray(StandardCharsets.UTF_8)
        return MessageDigest.isEqual(bytesA, bytesB)
    }

    companion object {
        private const val PIN_LENGTH = 6
        private const val HEX = "0123456789abcdef"
    }
}
