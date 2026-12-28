package com.lumen.app.camera

import android.graphics.Bitmap
import android.graphics.Color
import java.nio.ByteBuffer
import kotlin.math.sqrt

data class FrameAnalysisResult(
    val width: Int,
    val height: Int,
    val meanLuminance: Double,
    val minLuminance: Int,
    val maxLuminance: Int,
    val contrastRatio: Double,
    val sharpnessLaplacianVariance: Double,
    val histogram16Bins: IntArray
)

object CameraFrameAnalyzer {
    fun sampleYPlaneLuminance(buffer: ByteBuffer, stride: Int = 16): Double? {
        val size = buffer.remaining()
        if (size <= 0) return null
        val step = stride.coerceAtLeast(1)
        var sum = 0L
        var count = 0
        var idx = buffer.position()
        val limit = buffer.limit()
        while (idx < limit) {
            sum += (buffer.get(idx).toInt() and 0xFF)
            count++
            idx += step
        }
        return if (count > 0) sum.toDouble() / count else null
    }

    fun analyzeBitmap(bitmap: Bitmap, step: Int = 2): FrameAnalysisResult {
        val w = bitmap.width
        val h = bitmap.height
        val bins = IntArray(16)
        var sum = 0.0
        var count = 0
        var minL = 255
        var maxL = 0

        val sampleW = (w / step).coerceAtLeast(1)
        val sampleH = (h / step).coerceAtLeast(1)
        val lumaGrid = IntArray(sampleW * sampleH)

        for (sy in 0 until sampleH) {
            val y = (sy * step).coerceAtMost(h - 1)
            for (sx in 0 until sampleW) {
                val x = (sx * step).coerceAtMost(w - 1)
                val px = bitmap.getPixel(x, y)
                val luma = (0.2126 * Color.red(px) + 0.7152 * Color.green(px) + 0.0722 * Color.blue(px))
                    .toInt()
                    .coerceIn(0, 255)
                lumaGrid[sy * sampleW + sx] = luma
                sum += luma
                if (luma < minL) minL = luma
                if (luma > maxL) maxL = luma
                bins[(luma / 16).coerceIn(0, 15)]++
                count++
            }
        }

        var lapSum = 0.0
        var lapSqSum = 0.0
        var lapCount = 0
        for (y in 1 until sampleH - 1) {
            for (x in 1 until sampleW - 1) {
                val idx = y * sampleW + x
                val lap = (lumaGrid[idx - 1] + lumaGrid[idx + 1] + lumaGrid[idx - sampleW] + lumaGrid[idx + sampleW] - 4 * lumaGrid[idx]).toDouble()
                lapSum += lap
                lapSqSum += lap * lap
                lapCount++
            }
        }
        val lapMean = if (lapCount > 0) lapSum / lapCount else 0.0
        val lapVar = if (lapCount > 0) (lapSqSum / lapCount) - (lapMean * lapMean) else 0.0

        return FrameAnalysisResult(
            width = w,
            height = h,
            meanLuminance = if (count > 0) sum / count else 0.0,
            minLuminance = minL,
            maxLuminance = maxL,
            contrastRatio = maxL.toDouble() / minL.coerceAtLeast(1).toDouble(),
            sharpnessLaplacianVariance = lapVar.coerceAtLeast(0.0),
            histogram16Bins = bins
        )
    }

    fun stdDev(variance: Double): Double = sqrt(variance.coerceAtLeast(0.0))
}
