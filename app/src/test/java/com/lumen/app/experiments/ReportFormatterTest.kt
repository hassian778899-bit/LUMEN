package com.lumen.app.experiments

import com.lumen.app.data.db.ExperimentEntity
import com.lumen.app.data.db.ExperimentOutcome
import com.lumen.app.data.db.ObservationClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportFormatterTest {

    private fun sampleEntity(obsClass: ObservationClass = ObservationClass.FLASHLIGHT_BEAM) = ExperimentEntity(
        id = 7L,
        timestampMs = 1_767_000_000_000L,
        deviceManufacturer = "vivo",
        deviceModel = "vivo 1726",
        androidVersion = "Android 8.1.0",
        module = "Flashlight",
        title = "Illumination \"Test\" #1",
        opticalStage = "DIFFUSE_ILLUMINATION",
        dataSource = "Physical Device API",
        parametersJson = """{"maxDurationMs":30000}""",
        measurementsJson = """{"elapsedMs":30000}""",
        physicalConstraintNote = "Diffuse light only\nNo SLM",
        conclusion = "Completed 30s safety run.",
        outcomeStatus = ExperimentOutcome.SUCCESSFUL.name,
        observationClass = obsClass.name,
        architectureId = "path_a",
        durationMs = 30_000L,
        batteryStartPct = 80,
        batteryEndPct = 79,
        tempStartC = 32.1f,
        tempEndC = 34.4f
    )

    @Test
    fun formatsPlainTextWithHonestNonProjectionLabel() {
        val text = ReportFormatter.formatPlainText(sampleEntity(ObservationClass.FLASHLIGHT_BEAM))
        assertTrue(text.contains("LUMEN OPTICAL EXPERIMENT REPORT"))
        assertTrue(text.contains("NOT WALL PROJECTION"))
        assertTrue(text.contains("80% -> 79%"))
        assertTrue(text.contains("32.1°C -> 34.4°C"))
        assertTrue(text.contains("30.0 s"))
    }

    @Test
    fun formatsValidEscapedJsonAndMarksProjectionFlagAccurately() {
        val json = ReportFormatter.formatJson(sampleEntity(ObservationClass.BRIGHT_SPOT))
        assertTrue(json.contains("\"title\": \"Illumination \\\"Test\\\" #1\""))
        assertTrue(json.contains("\"physicalConstraintNote\": \"Diffuse light only\\nNo SLM\""))
        assertTrue(json.contains("\"countsAsWallProjection\": false"))

        val validJson = ReportFormatter.formatJson(sampleEntity(ObservationClass.RECOGNIZABLE_ENLARGED_IMAGE))
        assertTrue(validJson.contains("\"countsAsWallProjection\": true"))
    }

    @Test
    fun sanitizeFilenameStripsSpecialChars() {
        assertEquals("illumination_test_1", ReportFormatter.sanitizeFilename("Illumination \"Test\" #1"))
        assertEquals("lumen_report", ReportFormatter.sanitizeFilename("!!!"))
        assertFalse(ReportFormatter.sanitizeFilename("A/B:C*D").contains("/"))
    }
}
