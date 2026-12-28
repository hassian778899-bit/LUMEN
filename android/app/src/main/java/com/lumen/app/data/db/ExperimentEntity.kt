package com.lumen.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "experiments")
data class ExperimentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val deviceManufacturer: String,
    val deviceModel: String,
    val androidVersion: String,
    val module: String,
    val title: String,
    val opticalStage: String, // VIDEO_RECEIVED | VIDEO_DISPLAYED | OPTICAL_IMAGE | WALL_PROJECTION
    val dataSource: String,
    val parametersJson: String,
    val measurementsJson: String,
    val physicalConstraintNote: String,
    val conclusion: String
)
