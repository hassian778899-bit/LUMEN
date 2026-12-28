package com.lumen.app.connectivity

import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin QR Code generator (Model 2, Byte Mode, ECC Level L, Versions 1..6).
 * Sufficient for local pairing URLs up to 134 UTF-8 bytes without external dependencies.
 */
object QrCodeMatrix {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataCodewordsPerBlock: Int,
        val eccCodewordsPerBlock: Int,
        val blocks: Int,
        val alignmentCoords: IntArray
    ) {
        val totalDataCodewords: Int get() = dataCodewordsPerBlock * blocks
        val maxBytePayload: Int get() = totalDataCodewords - 2 // 4-bit mode + 8-bit len + 4-bit term
    }

    private val VERSIONS = listOf(
        VersionSpec(1, 21, 19, 7, 1, intArrayOf()),
        VersionSpec(2, 25, 34, 10, 1, intArrayOf(6, 18)),
        VersionSpec(3, 29, 55, 15, 1, intArrayOf(6, 22)),
        VersionSpec(4, 33, 80, 20, 1, intArrayOf(6, 26)),
        VersionSpec(5, 37, 108, 26, 1, intArrayOf(6, 30)),
        VersionSpec(6, 41, 68, 18, 2, intArrayOf(6, 34))
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    fun encode(text: String): Array<BooleanArray> {
        val payload = text.toByteArray(StandardCharsets.UTF_8)
        val spec = VERSIONS.firstOrNull { payload.size <= it.maxBytePayload }
            ?: throw IllegalArgumentException("Payload too long for QR versions 1-6 (${payload.size} bytes, max 134)")

        val dataCodewords = buildDataCodewords(payload, spec.totalDataCodewords)
        val allCodewords = interleaveWithEcc(dataCodewords, spec)
        val bits = toBitList(allCodewords)

        var bestMatrix: Array<BooleanArray>? = null
        var bestPenalty = Int.MAX_VALUE

        for (mask in 0..7) {
            val matrix = Array(spec.size) { BooleanArray(spec.size) }
            val reserved = Array(spec.size) { BooleanArray(spec.size) }

            placeFunctionPatterns(matrix, reserved, spec)
            placeDataBits(matrix, reserved, bits, mask)
            placeFormatInfo(matrix, mask)

            val penalty = computePenalty(matrix)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMatrix = matrix
            }
        }
        return bestMatrix!!
    }

    private fun buildDataCodewords(payload: ByteArray, capacityBytes: Int): IntArray {
        val bits = mutableListOf<Int>()
        // Mode indicator: Byte = 0100
        appendBits(bits, 0b0100, 4)
        // Character count indicator (8 bits for versions 1..9 byte mode)
        appendBits(bits, payload.size, 8)
        for (b in payload) {
            appendBits(bits, b.toInt() and 0xFF, 8)
        }
        // Terminator (up to 4 zero bits)
        val maxBits = capacityBytes * 8
        val terminatorLen = minOf(4, maxBits - bits.size)
        repeat(terminatorLen) { bits.add(0) }
        // Pad to byte boundary
        while (bits.size % 8 != 0) bits.add(0)

        val codewords = IntArray(capacityBytes)
        var idx = 0
        var bitPos = 0
        while (bitPos < bits.size) {
            var value = 0
            for (i in 0 until 8) {
                value = (value shl 1) or bits[bitPos + i]
            }
            codewords[idx++] = value
            bitPos += 8
        }
        // Pad bytes: 0xEC, 0x11 alternating
        var padToggle = false
        while (idx < capacityBytes) {
            codewords[idx++] = if (padToggle) 0x11 else 0xEC
            padToggle = !padToggle
        }
        return codewords
    }

    private fun interleaveWithEcc(data: IntArray, spec: VersionSpec): IntArray {
        val dataBlocks = Array(spec.blocks) { b ->
            val start = b * spec.dataCodewordsPerBlock
            data.copyOfRange(start, start + spec.dataCodewordsPerBlock)
        }
        val eccBlocks = Array(spec.blocks) { b ->
            computeReedSolomonEcc(dataBlocks[b], spec.eccCodewordsPerBlock)
        }

        val out = IntArray(spec.blocks * (spec.dataCodewordsPerBlock + spec.eccCodewordsPerBlock))
        var pos = 0
        for (i in 0 until spec.dataCodewordsPerBlock) {
            for (b in 0 until spec.blocks) {
                out[pos++] = dataBlocks[b][i]
            }
        }
        for (i in 0 until spec.eccCodewordsPerBlock) {
            for (b in 0 until spec.blocks) {
                out[pos++] = eccBlocks[b][i]
            }
        }
        return out
    }

    private fun computeReedSolomonEcc(data: IntArray, eccCount: Int): IntArray {
        // Generator polynomial in GF(256)
        var gen = intArrayOf(1)
        for (i in 0 until eccCount) {
            val next = IntArray(gen.size + 1)
            val root = GF_EXP[i]
            for (j in gen.indices) {
                next[j] = next[j] xor gen[j]
                next[j + 1] = next[j + 1] xor gfMul(gen[j], root)
            }
            gen = next
        }
        val rem = IntArray(eccCount)
        for (d in data) {
            val factor = d xor rem[0]
            System.arraycopy(rem, 1, rem, 0, eccCount - 1)
            rem[eccCount - 1] = 0
            if (factor != 0) {
                for (j in 0 until eccCount) {
                    rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
                }
            }
        }
        return rem
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun toBitList(codewords: IntArray): IntArray {
        val bits = IntArray(codewords.size * 8)
        for (i in codewords.indices) {
            val v = codewords[i]
            for (b in 7 downTo 0) {
                bits[i * 8 + (7 - b)] = (v ushr b) and 1
            }
        }
        return bits
    }

    private fun appendBits(list: MutableList<Int>, value: Int, count: Int) {
        for (i in count - 1 downTo 0) {
            list.add((value ushr i) and 1)
        }
    }

    private fun placeFunctionPatterns(
        matrix: Array<BooleanArray>,
        reserved: Array<BooleanArray>,
        spec: VersionSpec
    ) {
        val n = spec.size
        // Finder patterns + separators
        drawFinder(matrix, reserved, 0, 0)
        drawFinder(matrix, reserved, n - 7, 0)
        drawFinder(matrix, reserved, 0, n - 7)

        // Timing patterns
        for (i in 8 until n - 8) {
            val dark = i % 2 == 0
            setReserved(matrix, reserved, 6, i, dark)
            setReserved(matrix, reserved, i, 6, dark)
        }

        // Alignment patterns
        val coords = spec.alignmentCoords
        for (r in coords) {
            for (c in coords) {
                if (reserved[r][c]) continue
                drawAlignment(matrix, reserved, r, c)
            }
        }

        // Dark module
        setReserved(matrix, reserved, n - 8, 8, true)

        // Reserve format info strips
        for (i in 0..8) {
            if (!reserved[8][i]) reserved[8][i] = true
            if (!reserved[i][8]) reserved[i][8] = true
        }
        for (i in 0..7) {
            reserved[8][n - 1 - i] = true
            reserved[n - 1 - i][8] = true
        }
    }

    private fun drawFinder(matrix: Array<BooleanArray>, reserved: Array<BooleanArray>, top: Int, left: Int) {
        val n = matrix.size
        for (dr in -1..7) {
            for (dc in -1..7) {
                val r = top + dr
                val c = left + dc
                if (r !in 0 until n || c !in 0 until n) continue
                val inOuter = dr in 0..6 && dc in 0..6
                val dark = inOuter && (
                    dr == 0 || dr == 6 || dc == 0 || dc == 6 ||
                        (dr in 2..4 && dc in 2..4)
                    )
                setReserved(matrix, reserved, r, c, dark)
            }
        }
    }

    private fun drawAlignment(matrix: Array<BooleanArray>, reserved: Array<BooleanArray>, centerR: Int, centerC: Int) {
        for (dr in -2..2) {
            for (dc in -2..2) {
                val dist = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
                setReserved(matrix, reserved, centerR + dr, centerC + dc, dist != 1)
            }
        }
    }

    private fun setReserved(matrix: Array<BooleanArray>, reserved: Array<BooleanArray>, r: Int, c: Int, dark: Boolean) {
        matrix[r][c] = dark
        reserved[r][c] = true
    }

    private fun placeDataBits(
        matrix: Array<BooleanArray>,
        reserved: Array<BooleanArray>,
        bits: IntArray,
        mask: Int
    ) {
        val n = matrix.size
        var bitIdx = 0
        var col = n - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col-- // skip vertical timing column
            val rowRange = if (upward) (n - 1 downTo 0) else (0 until n)
            for (r in rowRange) {
                for (dx in 0..1) {
                    val c = col - dx
                    if (reserved[r][c]) continue
                    val rawBit = if (bitIdx < bits.size) bits[bitIdx++] else 0
                    val dark = (rawBit == 1) xor isMasked(mask, r, c)
                    matrix[r][c] = dark
                }
            }
            upward = !upward
            col -= 2
        }
    }

    private fun isMasked(mask: Int, r: Int, c: Int): Boolean = when (mask) {
        0 -> (r + c) % 2 == 0
        1 -> r % 2 == 0
        2 -> c % 3 == 0
        3 -> (r + c) % 3 == 0
        4 -> ((r / 2) + (c / 3)) % 2 == 0
        5 -> ((r * c) % 2) + ((r * c) % 3) == 0
        6 -> (((r * c) % 2) + ((r * c) % 3)) % 2 == 0
        7 -> (((r + c) % 2) + ((r * c) % 3)) % 2 == 0
        else -> false
    }

    private fun placeFormatInfo(matrix: Array<BooleanArray>, mask: Int) {
        val n = matrix.size
        // ECC Level L = 01 (2 bits) + 3-bit mask
        val data = (0b01 shl 3) or mask
        val rem = bchFormatRemainder(data)
        val formatBits = ((data shl 10) or rem) xor 0x5412

        // Bit 0 is LSB placed at (8, n-1) / (0, 8) per ISO/IEC 18004
        for (i in 0..14) {
            val dark = ((formatBits ushr i) and 1) == 1
            // Vertical strip near top-left & bottom-left
            when {
                i < 6 -> matrix[i][8] = dark
                i < 8 -> matrix[i + 1][8] = dark
                else -> matrix[n - 15 + i][8] = dark
            }
            // Horizontal strip near top-right & top-left
            when {
                i < 8 -> matrix[8][n - 1 - i] = dark
                i < 9 -> matrix[8][15 - i] = dark
                else -> matrix[8][14 - i] = dark
            }
        }
    }

    private fun bchFormatRemainder(data5: Int): Int {
        var v = data5 shl 10
        val poly = 0x537
        for (i in 14 downTo 10) {
            if (((v ushr i) and 1) != 0) {
                v = v xor (poly shl (i - 10))
            }
        }
        return v and 0x3FF
    }

    private fun computePenalty(matrix: Array<BooleanArray>): Int {
        val n = matrix.size
        var penalty = 0

        // Rule 1: runs of >= 5 same-color modules
        for (r in 0 until n) {
            var runLen = 1
            for (c in 1 until n) {
                if (matrix[r][c] == matrix[r][c - 1]) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (c in 0 until n) {
            var runLen = 1
            for (r in 1 until n) {
                if (matrix[r][c] == matrix[r - 1][c]) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }

        // Rule 2: 2x2 blocks
        for (r in 0 until n - 1) {
            for (c in 0 until n - 1) {
                val color = matrix[r][c]
                if (matrix[r][c + 1] == color && matrix[r + 1][c] == color && matrix[r + 1][c + 1] == color) {
                    penalty += 3
                }
            }
        }

        // Rule 4: dark ratio balance
        var darkCount = 0
        for (row in matrix) for (cell in row) if (cell) darkCount++
        val total = n * n
        val percent = (darkCount * 100) / total
        val deviation = kotlin.math.abs(percent - 50) / 5
        penalty += deviation * 10

        return penalty
    }
}
