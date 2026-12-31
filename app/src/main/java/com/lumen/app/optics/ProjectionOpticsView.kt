package com.lumen.app.optics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.min

/**
 * Hardware-accelerated Android View applying true 3x3 projective homography (Matrix.setPolyToPoly)
 * to either a live laptop JPEG frame or optical calibration test grids, plus matte spill masking,
 * contrast/gain color filtering, and radial inverse-vignetting center darkening.
 */
class ProjectionOpticsSurfaceView(context: Context) : View(context) {
    private var bitmap: Bitmap? = null
    private var config: OpticsTransformConfig = OpticsTransformConfig()

    private val contentPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val polyMatrix = Matrix()
    private val flipMatrix = Matrix()
    private val srcQuad = FloatArray(8)
    private val dstQuad = FloatArray(8)
    private val drawRect = RectF()

    fun update(newBitmap: Bitmap?, newConfig: OpticsTransformConfig) {
        val colorChanged = config.contrast != newConfig.contrast || config.gammaGain != newConfig.gammaGain
        bitmap = newBitmap
        config = newConfig
        if (colorChanged || contentPaint.colorFilter == null) {
            val matrix = ColorMatrix(OpticsColorMath.buildColorMatrix(config.contrast, config.gammaGain))
            contentPaint.colorFilter = ColorMatrixColorFilter(matrix)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 2f || h <= 2f) return

        // Pure black OLED/LCD surround to eliminate stray light spill around external lens baffles
        canvas.drawColor(Color.BLACK)

        // Compute normalized destination 4-corner keystone quad scaled to canvas dimensions
        val norm = config.toNormalizedQuad()
        for (i in 0 until 4) {
            dstQuad[i * 2] = norm[i * 2] * w
            dstQuad[i * 2 + 1] = norm[i * 2 + 1] * h
        }

        srcQuad[0] = 0f; srcQuad[1] = 0f
        srcQuad[2] = w;  srcQuad[3] = 0f
        srcQuad[4] = w;  srcQuad[5] = h
        srcQuad[6] = 0f; srcQuad[7] = h

        val ok = polyMatrix.setPolyToPoly(srcQuad, 0, dstQuad, 0, 4)

        canvas.save()
        if (ok) {
            canvas.concat(polyMatrix)
        }

        // Apply optical inversion (180° flip for converging convex lens + optional horizontal mirror)
        flipMatrix.reset()
        val sx = (if (config.flip180) -1f else 1f) * (if (config.mirrorHorizontal) -1f else 1f)
        val sy = if (config.flip180) -1f else 1f
        flipMatrix.setScale(sx, sy, w / 2f, h / 2f)
        canvas.concat(flipMatrix)

        when (config.pattern) {
            OpticsAlignmentPattern.NONE -> drawLiveFrame(canvas, w, h)
            OpticsAlignmentPattern.CROSSHAIR -> drawCrosshairPattern(canvas, w, h)
            OpticsAlignmentPattern.CHECKERBOARD -> drawCheckerboardPattern(canvas, w, h)
            OpticsAlignmentPattern.RGB_CONVERGENCE -> drawRgbConvergencePattern(canvas, w, h)
            OpticsAlignmentPattern.RESOLUTION_BARS -> drawResolutionBarsPattern(canvas, w, h)
        }

        canvas.restore()

        // Radial inverse-vignetting overlay: gently darkens center hotspot to flatten cos^4(theta) falloff
        val vig = config.inverseVignetteStrength.coerceIn(0f, 0.75f)
        if (vig > 0.01f) {
            val radius = (min(w, h) * 0.72f).coerceAtLeast(10f)
            val centerAlpha = (vig * 255f).toInt().coerceIn(0, 195)
            fillPaint.shader = RadialGradient(
                w / 2f,
                h / 2f,
                radius,
                Color.argb(centerAlpha, 0, 0, 0),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, fillPaint)
            fillPaint.shader = null
        }
    }

    private fun drawLiveFrame(canvas: Canvas, w: Float, h: Float) {
        val bmp = bitmap
        if (bmp == null || bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) {
            // Clean dark optical standby frame when no laptop stream is connected yet
            drawCrosshairPattern(canvas, w, h, subtle = true)
            return
        }

        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val scale = if (config.cropToFill) {
            maxOf(w / bw, h / bh)
        } else {
            minOf(w / bw, h / bh)
        }
        val dw = bw * scale
        val dh = bh * scale
        drawRect.set((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f)

        if (config.cropToFill) {
            canvas.save()
            canvas.clipRect(0f, 0f, w, h)
            canvas.drawBitmap(bmp, null, drawRect, contentPaint)
            canvas.restore()
        } else {
            canvas.drawBitmap(bmp, null, drawRect, contentPaint)
        }
    }

    private fun drawCrosshairPattern(canvas: Canvas, w: Float, h: Float, subtle: Boolean = false) {
        val bg = Color.BLACK
        canvas.drawColor(bg)
        val mainColor = if (subtle) Color.rgb(120, 100, 160) else Color.WHITE
        val accentColor = Color.rgb(168, 85, 247)
        val stroke = (min(w, h) * 0.005f).coerceAtLeast(2f)

        // Outer boundary rectangle
        linePaint.color = mainColor
        linePaint.strokeWidth = stroke
        canvas.drawRect(stroke, stroke, w - stroke, h - stroke, linePaint)

        // Concentric focus rings
        val cx = w / 2f
        val cy = h / 2f
        val maxR = min(w, h) * 0.44f
        for (frac in listOf(0.22f, 0.46f, 0.72f, 1.0f)) {
            linePaint.color = if (frac == 0.46f) accentColor else mainColor
            linePaint.strokeWidth = if (frac == 1.0f) stroke * 1.4f else stroke
            canvas.drawCircle(cx, cy, maxR * frac, linePaint)
        }

        // Crosshair axes
        linePaint.color = mainColor
        linePaint.strokeWidth = stroke
        canvas.drawLine(0f, cy, w, cy, linePaint)
        canvas.drawLine(cx, 0f, cx, h, linePaint)

        // Diagonals
        linePaint.color = Color.argb(if (subtle) 70 else 130, 168, 85, 247)
        canvas.drawLine(0f, 0f, w, h, linePaint)
        canvas.drawLine(w, 0f, 0f, h, linePaint)

        // Corner fiducial L-ticks
        val tick = min(w, h) * 0.09f
        linePaint.color = Color.rgb(34, 197, 94)
        linePaint.strokeWidth = stroke * 1.8f
        val m = stroke * 2f
        // TL
        canvas.drawLine(m, m, m + tick, m, linePaint)
        canvas.drawLine(m, m, m, m + tick, linePaint)
        // TR
        canvas.drawLine(w - m, m, w - m - tick, m, linePaint)
        canvas.drawLine(w - m, m, w - m, m + tick, linePaint)
        // BL
        canvas.drawLine(m, h - m, m + tick, h - m, linePaint)
        canvas.drawLine(m, h - m, m, h - m - tick, linePaint)
        // BR
        canvas.drawLine(w - m, h - m, w - m - tick, h - m, linePaint)
        canvas.drawLine(w - m, h - m, w - m, h - m - tick, linePaint)

        if (!subtle) {
            fillPaint.shader = null
            fillPaint.color = Color.WHITE
            canvas.drawCircle(cx, cy, stroke * 2.5f, fillPaint)
        }
    }

    private fun drawCheckerboardPattern(canvas: Canvas, w: Float, h: Float) {
        val cols = 8
        val rows = 6
        val cw = w / cols
        val ch = h / rows
        fillPaint.shader = null
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                fillPaint.color = if ((r + c) % 2 == 0) Color.WHITE else Color.BLACK
                canvas.drawRect(c * cw, r * ch, (c + 1) * cw, (r + 1) * ch, fillPaint)
            }
        }
        linePaint.color = Color.rgb(168, 85, 247)
        linePaint.strokeWidth = (min(w, h) * 0.008f).coerceAtLeast(3f)
        canvas.drawRect(0f, 0f, w, h, linePaint)
    }

    private fun drawRgbConvergencePattern(canvas: Canvas, w: Float, h: Float) {
        canvas.drawColor(Color.BLACK)
        val stroke = (min(w, h) * 0.006f).coerceAtLeast(2f)
        val cols = 8
        val rows = 6
        linePaint.strokeWidth = stroke

        // Subtle white reference grid
        linePaint.color = Color.rgb(110, 110, 110)
        for (i in 0..cols) {
            val x = (w / cols) * i
            canvas.drawLine(x, 0f, x, h, linePaint)
        }
        for (j in 0..rows) {
            val y = (h / rows) * j
            canvas.drawLine(0f, y, w, y, linePaint)
        }

        // Separated R / G / B vertical and horizontal bars to spot lens chromatic aberration
        val bands = listOf(Color.RED, Color.GREEN, Color.BLUE)
        val offsets = listOf(-stroke * 2.4f, 0f, stroke * 2.4f)
        for (k in bands.indices) {
            linePaint.color = bands[k]
            val off = offsets[k]
            for (i in 1 until cols step 2) {
                val x = (w / cols) * i + off
                canvas.drawLine(x, 0f, x, h, linePaint)
            }
            for (j in 1 until rows step 2) {
                val y = (h / rows) * j + off
                canvas.drawLine(0f, y, w, y, linePaint)
            }
        }

        // Pure white center circle for axial color-fringe inspection
        linePaint.color = Color.WHITE
        linePaint.strokeWidth = stroke * 1.4f
        canvas.drawCircle(w / 2f, h / 2f, min(w, h) * 0.25f, linePaint)
    }

    private fun drawResolutionBarsPattern(canvas: Canvas, w: Float, h: Float) {
        canvas.drawColor(Color.BLACK)
        fillPaint.shader = null
        fillPaint.color = Color.WHITE

        // Four quadrants with decreasing bar widths to test MTF/sharpness from center to corner
        val halfW = w / 2f
        val halfH = h / 2f
        val pad = min(w, h) * 0.04f

        // TL: coarse vertical bars
        drawBarGroup(canvas, pad, pad, halfW - pad, halfH - pad, vertical = true, count = 12)
        // TR: fine vertical bars
        drawBarGroup(canvas, halfW + pad, pad, w - pad, halfH - pad, vertical = true, count = 24)
        // BL: coarse horizontal bars
        drawBarGroup(canvas, pad, halfH + pad, halfW - pad, h - pad, vertical = false, count = 10)
        // BR: fine horizontal bars
        drawBarGroup(canvas, halfW + pad, halfH + pad, w - pad, h - pad, vertical = false, count = 20)

        // Center border frame
        linePaint.color = Color.rgb(168, 85, 247)
        linePaint.strokeWidth = (min(w, h) * 0.006f).coerceAtLeast(2f)
        canvas.drawLine(halfW, 0f, halfW, h, linePaint)
        canvas.drawLine(0f, halfH, w, halfH, linePaint)
    }

    private fun drawBarGroup(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        vertical: Boolean,
        count: Int
    ) {
        val total = if (vertical) right - left else bottom - top
        val step = total / count
        for (i in 0 until count step 2) {
            if (vertical) {
                canvas.drawRect(left + i * step, top, left + (i + 1) * step, bottom, fillPaint)
            } else {
                canvas.drawRect(left, top + i * step, right, top + (i + 1) * step, fillPaint)
            }
        }
    }
}

@Composable
fun ProjectionOpticsCanvas(
    bitmap: ImageBitmap?,
    config: OpticsTransformConfig,
    modifier: Modifier = Modifier
) {
    val androidBmp = bitmap?.asAndroidBitmap()
    AndroidView(
        factory = { ctx -> ProjectionOpticsSurfaceView(ctx) },
        update = { view -> view.update(androidBmp, config) },
        modifier = modifier
    )
}
