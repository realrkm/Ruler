package com.ruler.ar.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "measurement_sessions")
data class MeasurementEntity(
    @PrimaryKey val id: String,
    val name: String,
    val modeName: String,
    val pointsJson: String,
    val totalLengthMeters: Float,
    val areaSqMeters: Float,
    val heightMeters: Float,
    val rectWidthMeters: Float,
    val rectHeightMeters: Float,
    val createdAtMillis: Long,
    val snapshotPath: String?
)
