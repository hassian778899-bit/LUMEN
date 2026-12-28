package com.lumen.app.connectivity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeMatrixTest {

    @Test
    fun encodesPairingUrlIntoValidVersion3MatrixWithFinders() {
        val url = "https://192.168.1.42:8443/#pin=123456"
        val matrix = QrCodeMatrix.encode(url)
        val n = matrix.size
        assertEquals(29, n) // Version 3 for 39 bytes
        assertTrue(matrix.all { it.size == n })

        // Verify all three 7x7 finder corners have dark centers and outer borders
        assertFinderPattern(matrix, 0, 0)
        assertFinderPattern(matrix, n - 7, 0)
        assertFinderPattern(matrix, 0, n - 7)

        // Verify dark module at (n - 8, 8)
        assertTrue(matrix[n - 8][8])

        // Timing pattern alternates starting dark at index 8
        assertTrue(matrix[6][8])
        assertFalse(matrix[6][9])
        assertTrue(matrix[8][6])
        assertFalse(matrix[9][6])

        // Deterministic output
        val matrix2 = QrCodeMatrix.encode(url)
        for (r in 0 until n) {
            assertTrue(matrix[r].contentEquals(matrix2[r]))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPayloadExceedingVersion6Capacity() {
        QrCodeMatrix.encode("A".repeat(200))
    }

    private fun assertFinderPattern(matrix: Array<BooleanArray>, top: Int, left: Int) {
        for (r in 0..6) {
            for (c in 0..6) {
                val expected = r == 0 || r == 6 || c == 0 || c == 6 || (r in 2..4 && c in 2..4)
                assertEquals("Finder mismatch at ($r,$c)", expected, matrix[top + r][left + c])
            }
        }
    }
}
