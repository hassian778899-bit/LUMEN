package com.lumen.app.experiments

import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.data.db.ExperimentOutcome
import com.lumen.app.data.db.ObservationClass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure JVM formatter for exporting honest, structured LUMEN experiment reports
 * in both readable plain-text and JSON formats (zero Android/org.json dependency).
 */
object ReportFormatter {

    fun formatPlainText(exp: ExperimentEntity): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date(exp.timestampMs))
        val outcome = ExperimentOutcome.fromStored(exp.outcomeStatus)
        val obsClass = ObservationClass.fromStored(exp.observationClass)

        return buildString {
            appendLine("=== LUMEN OPTICAL EXPERIMENT REPORT ===")
            appendLine("Title: ${exp.title}")
            appendLine("Module: ${exp.module}")
            appendLine("Stage: ${exp.opticalStage.replace('_', ' ')}")
            appendLine("Outcome: ${outcome.label}")
            appendLine("Observation Classification: ${obsClass.label}${if (obsClass.countsAsProjection) " [VALID PROJECTION]" else " [NOT WALL PROJECTION]"}")
            appendLine("Timestamp: $dateStr")
            appendLine("Device: ${exp.deviceManufacturer} ${exp.deviceModel} (${exp.androidVersion})")
            appendLine("Data Source: ${exp.dataSource}")
            if (exp.architectureId.isNotBlank()) appendLine("Architecture: ${exp.architectureId}")
            if (exp.durationMs > 0L) appendLine("Duration: ${"%.1f".format(Locale.US, exp.durationMs / 1000.0)} s")
            if (exp.batteryStartPct >= 0 || exp.batteryEndPct >= 0) {
                appendLine("Battery: ${exp.batteryStartPct}% -> ${exp.batteryEndPct}%")
            }
            if (exp.tempStartC > 0f || exp.tempEndC > 0f) {
                appendLine("Battery Temp: ${"%.1f".format(Locale.US, exp.tempStartC)}°C -> ${"%.1f".format(Locale.US, exp.tempEndC)}°C")
            }
            appendLine()
            if (exp.objective.isNotBlank()) appendLine("Objective: ${exp.objective}")
            if (exp.hardwareRequired.isNotBlank()) appendLine("Hardware Required: ${exp.hardwareRequired}")
            if (exp.procedure.isNotBlank()) appendLine("Procedure: ${exp.procedure}")
            appendLine("Parameters: ${exp.parametersJson.ifBlank { "UNMEASURED" }}")
            appendLine("Measurements: ${exp.measurementsJson.ifBlank { "UNMEASURED" }}")
            if (exp.userObservations.isNotBlank()) appendLine("Observations: ${exp.userObservations}")
            if (exp.photoPath.isNotBlank()) appendLine("Saved Photo (app-private): ${exp.photoPath}")
            if (exp.errors.isNotBlank()) appendLine("Errors: ${exp.errors}")
            if (exp.limitations.isNotBlank()) appendLine("Limitations: ${exp.limitations}")
            if (exp.physicalConstraintNote.isNotBlank()) appendLine("Scientific Note: ${exp.physicalConstraintNote}")
            appendLine("Conclusion: ${exp.conclusion}")
            if (exp.nextRecommended.isNotBlank()) appendLine("Next Recommended: ${exp.nextRecommended}")
        }
    }

    fun formatJson(exp: ExperimentEntity): String {
        val obsClass = ObservationClass.fromStored(exp.observationClass)
        val outcome = ExperimentOutcome.fromStored(exp.outcomeStatus)
        return buildString {
            appendLine("{")
            appendLine("  \"id\": ${exp.id},")
            appendLine("  \"timestampMs\": ${exp.timestampMs},")
            appendLine("  \"deviceManufacturer\": \"${escapeJson(exp.deviceManufacturer)}\",")
            appendLine("  \"deviceModel\": \"${escapeJson(exp.deviceModel)}\",")
            appendLine("  \"androidVersion\": \"${escapeJson(exp.androidVersion)}\",")
            appendLine("  \"module\": \"${escapeJson(exp.module)}\",")
            appendLine("  \"title\": \"${escapeJson(exp.title)}\",")
            appendLine("  \"opticalStage\": \"${escapeJson(exp.opticalStage)}\",")
            appendLine("  \"dataSource\": \"${escapeJson(exp.dataSource)}\",")
            appendLine("  \"architectureId\": \"${escapeJson(exp.architectureId)}\",")
            appendLine("  \"outcomeStatus\": \"${escapeJson(outcome.name)}\",")
            appendLine("  \"outcomeLabel\": \"${escapeJson(outcome.label)}\",")
            appendLine("  \"observationClass\": \"${escapeJson(obsClass.name)}\",")
            appendLine("  \"observationClassLabel\": \"${escapeJson(obsClass.label)}\",")
            appendLine("  \"countsAsWallProjection\": ${obsClass.countsAsProjection},")
            appendLine("  \"durationMs\": ${exp.durationMs},")
            appendLine("  \"batteryStartPct\": ${exp.batteryStartPct},")
            appendLine("  \"batteryEndPct\": ${exp.batteryEndPct},")
            appendLine("  \"tempStartC\": ${"%.2f".format(Locale.US, exp.tempStartC)},")
            appendLine("  \"tempEndC\": ${"%.2f".format(Locale.US, exp.tempEndC)},")
            appendLine("  \"parametersJson\": \"${escapeJson(exp.parametersJson)}\",")
            appendLine("  \"measurementsJson\": \"${escapeJson(exp.measurementsJson)}\",")
            appendLine("  \"objective\": \"${escapeJson(exp.objective)}\",")
            appendLine("  \"hardwareRequired\": \"${escapeJson(exp.hardwareRequired)}\",")
            appendLine("  \"procedure\": \"${escapeJson(exp.procedure)}\",")
            appendLine("  \"userObservations\": \"${escapeJson(exp.userObservations)}\",")
            appendLine("  \"photoSaved\": ${exp.photoPath.isNotBlank()},")
            appendLine("  \"errors\": \"${escapeJson(exp.errors)}\",")
            appendLine("  \"limitations\": \"${escapeJson(exp.limitations)}\",")
            appendLine("  \"physicalConstraintNote\": \"${escapeJson(exp.physicalConstraintNote)}\",")
            appendLine("  \"conclusion\": \"${escapeJson(exp.conclusion)}\",")
            appendLine("  \"nextRecommended\": \"${escapeJson(exp.nextRecommended)}\"")
            append("}")
        }
    }

    fun sanitizeFilename(base: String): String {
        val cleaned = base.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_')
        return cleaned.take(40).ifBlank { "lumen_report" }
    }

    private fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
            }
        }
        return sb.toString()
    }
}
