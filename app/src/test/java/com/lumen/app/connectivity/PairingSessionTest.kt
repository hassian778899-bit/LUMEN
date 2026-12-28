package com.lumen.app.connectivity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingSessionTest {

    @Test
    fun pinIsSixDigitsAndAuthenticatesCorrectly() {
        val session = PairingSession()
        val pin = session.currentPin()
        assertEquals(6, pin.length)
        assertTrue(pin.all { it.isDigit() })

        val bad = session.authenticate(if (pin == "000000") "111111" else "000000")
        assertTrue(bad is PairResult.InvalidPin)
        assertEquals(4, (bad as PairResult.InvalidPin).attemptsRemaining)

        val good = session.authenticate(pin)
        assertTrue(good is PairResult.Success)
        val token = (good as PairResult.Success).token
        assertEquals(64, token.length) // 256-bit hex
        assertTrue(session.isTokenValid(token))
        assertFalse(session.isTokenValid("deadbeef"))
    }

    @Test
    fun bruteForceTriggersLockoutAndExpiresAfterCooldown() {
        var now = 1_000L
        val session = PairingSession(
            maxFailedAttempts = 3,
            lockoutDurationMs = 30_000L,
            clockMs = { now }
        )
        val wrong = if (session.currentPin() == "123456") "654321" else "123456"

        assertTrue(session.authenticate(wrong) is PairResult.InvalidPin)
        assertTrue(session.authenticate(wrong) is PairResult.InvalidPin)
        val locked = session.authenticate(wrong)
        assertTrue(locked is PairResult.LockedOut)
        assertEquals(30L, (locked as PairResult.LockedOut).retryAfterSeconds)

        // Even the real PIN is rejected while locked out
        val duringLockout = session.authenticate(session.currentPin())
        assertTrue(duringLockout is PairResult.LockedOut)

        // After 31 seconds lockout expires
        now += 31_000L
        assertTrue(session.authenticate(session.currentPin()) is PairResult.Success)
    }

    @Test
    fun rotatePinInvalidatesPreviousToken() {
        val session = PairingSession()
        val oldPin = session.currentPin()
        val token = (session.authenticate(oldPin) as PairResult.Success).token
        assertTrue(session.isTokenValid(token))

        val newPin = session.rotatePin()
        assertEquals(6, newPin.length)
        assertFalse(session.isTokenValid(token))
        if (newPin != oldPin) {
            assertTrue(session.authenticate(oldPin) is PairResult.InvalidPin)
        }
        assertNotEquals("", session.currentPin())
    }
}
