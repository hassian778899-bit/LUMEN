package com.lumen.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ExperimentOutcome(val label: String) {
    SUCCESSFUL("Successful"),
    PARTIALLY_SUCCESSFUL("Partially successful"),
    FAILED("Failed"),
    UNSUPPORTED("Unsupported"),
    INCONCLUSIVE("Inconclusive");

    companion object {
        fun fromStored(value: String): ExperimentOutcome {
            return entries.firstOrNull { it.name == value } ?: INCONCLUSIVE
        }
    }
}

enum class ObservationClass(val label: String, val countsAsProjection: Boolean) {
    NOT_APPLICABLE("Not applicable", false),
    BRIGHT_SPOT("Bright spot", false),
    FLASHLIGHT_BEAM("Flashlight beam", false),
    PROJECTED_LIGHT_PATTERN("Projected light pattern", false),
    RECOGNIZABLE_ENLARGED_IMAGE("Recognizable enlarged image", true);

    companion object {
        fun fromStored(value: String): ObservationClass {
            return entries.firstOrNull { it.name == value } ?: NOT_APPLICABLE
        }
    }
}

@Entity(tableName = "experiments")
data class ExperimentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val deviceManufacturer: String,
    val deviceModel: String,
    val androidVersion: String,
    val module: String,
    val title: String,
    val opticalStage: String, // VIDEO_RECEIVED | VIDEO_DISPLAYED | OPTICAL_IMAGE | WALL_PROJECTION | DIAGNOSTIC_BASELINE
    val dataSource: String,
    val parametersJson: String,
    val measurementsJson: String,
    val physicalConstraintNote: String,
    val conclusion: String,
    val objective: String = "",
    val hardwareRequired: String = "",
    val procedure: String = "",
    val userObservations: String = "",
    val outcomeStatus: String = ExperimentOutcome.INCONCLUSIVE.name,
    val errors: String = "",
    val limitations: String = "",
    val nextRecommended: String = "",
    val observationClass: String = ObservationClass.NOT_APPLICABLE.name,
    val photoPath: String = "",
    val architectureId: String = "",
    val durationMs: Long = 0L,
    val batteryStartPct: Int = -1,
    val batteryEndPct: Int = -1,
    val tempStartC: Float = 0f,
    val tempEndC: Float = 0f
)
