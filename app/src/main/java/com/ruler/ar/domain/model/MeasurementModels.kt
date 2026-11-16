package com.ruler.ar.domain.model

import java.util.UUID

/**
 * 3D world-space coordinate in meters (ARCore right-handed Y-up coordinate system).
 */
data class Point3D(
    val x: Float,
    val y: Float,
    val z: Float,
    val id: String = UUID.randomUUID().toString()
)

enum class MeasurementMode(val label: String) {
    TAPE("Tape"),
    AREA("Area"),
    HEIGHT("Height"),
    RECTANGLE("Rectangle"),
    LEVEL("AR Level")
}

enum class UnitSystem(val shortLabel: String) {
    METRIC("Metric"),
    IMPERIAL("Imperial")
}

enum class TrackingQuality(val label: String) {
    UNAVAILABLE("No AR"),
    INITIALIZING("Scanning..."),
    PLANE_ONLY("Plane Tracking"),
    DEPTH_SUPPORTED("Depth + Plane"),
    GOOD("High Precision")
}

enum class SnapMode(val label: String) {
    NONE("Free"),
    HORIZONTAL("Horizontal"),
    VERTICAL("Vertical"),
    RIGHT_ANGLE("90° Lock"),
    EDGE_CORNER("Auto Snap")
}

data class MeasurementSegment(
    val id: String = UUID.randomUUID().toString(),
    val start: Point3D,
    val end: Point3D,
    val lengthMeters: Float
)

data class MeasurementSession(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mode: MeasurementMode,
    val points: List<Point3D>,
    val segments: List<MeasurementSegment>,
    val totalLengthMeters: Float = 0f,
    val areaSqMeters: Float = 0f,
    val heightMeters: Float = 0f,
    val rectWidthMeters: Float = 0f,
    val rectHeightMeters: Float = 0f,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val snapshotPath: String? = null
)

data class LevelReading(
    val pitchDegrees: Float = 0f,
    val rollDegrees: Float = 0f,
    val cameraElevationDegrees: Float = 0f,
    val planeSlopeDegrees: Float? = null,
    val isLevel: Boolean = false,
    val isPlumb: Boolean = false
)

data class SnapResult(
    val point: Point3D,
    val snappedTo: SnapMode
)
