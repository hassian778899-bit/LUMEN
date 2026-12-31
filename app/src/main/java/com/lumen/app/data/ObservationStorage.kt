package com.lumen.app.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.experiments.ReportFormatter
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Stores wall observation photos strictly in app-private storage (zero broad storage permissions)
 * and exports readable plain-text or JSON experiment reports via FileProvider.
 */
object ObservationStorage {

    private fun observationsDir(context: Context): File {
        return File(context.filesDir, "observations").apply { if (!exists()) mkdirs() }
    }

    private fun reportsDir(context: Context): File {
        return File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
    }

    fun saveObservationBitmap(context: Context, bitmap: Bitmap, prefix: String = "obs"): String? {
        return runCatching {
            val file = File(observationsDir(context), "${prefix}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            file.absolutePath
        }.getOrNull()
    }

    fun loadBoundedImage(path: String, maxDimension: Int = 640): ImageBitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val longest = max(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return null
            var sample = 1
            while (longest / sample > maxDimension) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
        }.getOrNull()
    }

    fun shareTextReport(context: Context, exp: ExperimentEntity) {
        val text = ReportFormatter.formatPlainText(exp)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "LUMEN Report: ${exp.title}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Export Text Report"))
    }

    fun shareJsonReport(context: Context, exp: ExperimentEntity): Result<Unit> = runCatching {
        val json = ReportFormatter.formatJson(exp)
        val fileName = "${ReportFormatter.sanitizeFilename(exp.title)}_${exp.id}.json"
        val file = File(reportsDir(context), fileName)
        file.writeText(json, Charsets.UTF_8)

        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "LUMEN JSON Report: ${exp.title}")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export JSON Report"))
    }
}
