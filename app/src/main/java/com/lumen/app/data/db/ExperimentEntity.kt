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
    val nextRecommended: String = ""
)
