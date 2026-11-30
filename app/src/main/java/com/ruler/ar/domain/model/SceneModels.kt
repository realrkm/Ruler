package com.ruler.ar.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * 3D world-space coordinate in meters (ARCore right-handed Y-up coordinate system).
 * For 2D calibrated scenes (Photo Ruler), x and y store calibrated meters and z = 0f.
 */
@Serializable
data class Point3D(
    val x: Float,
    val y: Float,
    val z: Float,
    val id: String = UUID.randomUUID().toString()
)

@Serializable
data class Vector3D(
    val x: Float,
    val y: Float,
    val z: Float
) {
    companion object {
        val UP = Vector3D(0f, 1f, 0f)
    }
}

@Serializable
data class QuaternionData(
    val x: Float,
    val y: Float,
    val z: Float,
    val w: Float
)

/**
 * Normalized 2D coordinate [0..1] on an image for Photo Ruler rendering.
 */
@Serializable
data class NormalizedPoint2D(
    val u: Float,
    val v: Float,
    val id: String = UUID.randomUUID().toString()
)

@Serializable
data class NormalizedRect2D(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

enum class DetectedShapeKind(val label: String) {
    BOX_3D("3D Box"),
    CYLINDER_3D("3D Cylinder"),
    WALL_RECTANGLE("Wall / Frame"),
    SURFACE_POLYGON("Surface Plane")
}

data class LiveAutoDetectedObject(
    val trackingKey: String,
    val shapeKind: DetectedShapeKind,
    val categoryLabel: String,
    val confidence: Float,
    val previewItem: SceneItem,
    val screenBoundsNorm: NormalizedRect2D,
    val steadyFrames: Int = 1
)

data class AutoScannedWall(
    val id: String,
    val corners3D: List<Point3D>, // 4 world corners of detected vertical wall
    val normal: Vector3D,
    val widthMeters: Float,
    val heightMeters: Float
)

enum class ArToolCategory(val label: String) {
    AUTO_AI("Point & Measure (Zero-Tap)"),
    LINEAR("Linear & Smooth"),
    SHAPES_2D("2D Shapes"),
    VOLUMES_3D("3D Volumes"),
    ROOM_PLAN("Walls & Room Plan")
}

/**
 * Full 15-tool AR measurement suite including Zero-Tap Auto Object Detection & Smooth Freehand tools.
 */
enum class ArTool(
    val label: String,
    val shortLabel: String,
    val category: ArToolCategory,
    val guidance: String
) {
    AUTO_OBJECT(
        "Auto Object 3D",
        "Auto 3D",
        ArToolCategory.AUTO_AI,
        "Point at any object for instant zero-tap dimensions (tap + to pin)"
    ),

    LINE("Line & Height", "Line", ArToolCategory.LINEAR, "Aim at start point and tap +"),
    POLYLINE("Polyline", "Polyline", ArToolCategory.LINEAR, "Tap + along path, then tap ✓ to finish"),
    POLYLINE_SMOOTH("Polyline Smooth", "Smooth Line", ArToolCategory.LINEAR, "Hold/move phone to trace smooth curved path; tap ✓"),
    RANGEFINDER("Distance", "Distance", ArToolCategory.LINEAR, "Live distance from camera to surface (tap + to pin)"),
    HEIGHT("Height", "Height", ArToolCategory.LINEAR, "Tap + at base, then tilt up to top and tap +"),
    ANGLE("Angle", "Angle", ArToolCategory.LINEAR, "Tap first arm, corner vertex, then second arm"),

    RECTANGLE("Rectangle", "Rectangle", ArToolCategory.SHAPES_2D, "Tap corner 1, edge 2, then extend width"),
    CIRCLE("Circle", "Circle", ArToolCategory.SHAPES_2D, "Tap center point, then outer edge"),
    POLYGON_AREA("Poly", "Poly", ArToolCategory.SHAPES_2D, "Tap 3+ perimeter corners, then tap ✓"),
    POLY_SMOOTH("Poly Smooth", "Poly Smooth", ArToolCategory.SHAPES_2D, "Move phone along irregular contour; tap ✓ to close"),

    BOX_VOLUME("Cube / Volume", "Cube", ArToolCategory.VOLUMES_3D, "Measure base rectangle, then tilt to extrude height"),
    CYLINDER_VOLUME("Cylinder", "Cylinder", ArToolCategory.VOLUMES_3D, "Tap center & radius, then tilt to extrude height"),
    EXTRUDED_POLY_VOLUME("Volume Smooth", "Poly 3D", ArToolCategory.VOLUMES_3D, "Trace base polygon (✓), then tilt to extrude height"),

    ROOM_PLAN("Walls & Floor Plan", "Walls", ArToolCategory.ROOM_PLAN, "Pan around walls to auto-scan room (or tap + at corners)")
}

/**
 * Unified 6-tool non-AR / companion utility suite available on all devices (Auto Object first!).
 */
enum class UtilityTool(val label: String, val subtitle: String) {
    AUTO_CAMERA_OBJECT("Auto Object Scan", "Point camera at any object for zero-tap dimensions"),
    ON_SCREEN_RULER("On-Screen Ruler", "True-scale 2D glass ruler & calipers"),
    PHOTO_RULER("Photo Ruler", "Measure inside camera or gallery photos"),
    BUBBLE_LEVEL("Spirit & Laser Level", "2D bullseye, plumb clinometer & camera laser"),
    PROTRACTOR("Protractor", "Touch goniometer with live camera overlay"),
    IMU_TRIG("Trig Rangefinder", "Camera tilt distance & height estimator")
}

enum class LengthUnit(val label: String, val symbol: String, val isMetric: Boolean) {
    MM("Millimeters (mm)", "mm", true),
    CM("Centimeters (cm)", "cm", true),
    M("Meters (m)", "m", true),
    AUTO_METRIC("Auto Metric (mm/cm/m)", "m", true),
    INCH("Inches (in)", "in", false),
    FEET_INCHES("Feet & Inches (ft' in\")", "ft'in\"", false),
    FEET_DECIMAL("Decimal Feet (ft)", "ft", false),
    YARD("Yards (yd)", "yd", false)
}

enum class InchFractionPrecision(val label: String, val denominator: Int) {
    EIGHTH("1/8\"", 8),
    SIXTEENTH("1/16\"", 16),
    THIRTY_SECOND("1/32\"", 32),
    DECIMAL("Decimal (0.01\")", 0)
}

enum class VolumeUnit(val label: String, val symbol: String) {
    CUBIC_METER("Cubic Meters (m³)", "m³"),
    LITER("Liters (L)", "L"),
    CUBIC_FOOT("Cubic Feet (ft³)", "ft³"),
    CUBIC_YARD("Cubic Yards (yd³)", "yd³")
}

enum class BeamColorPreset(val label: String, val hex: Long) {
    YELLOW("Tape Yellow", 0xFFFFD600L),
    ORANGE("Vivid Orange", 0xFFFF6D00L),
    CYAN("Laser Cyan", 0xFF38BDF8L),
    EMERALD("Precision Green", 0xFF10B981L),
    WHITE("Crisp White", 0xFFF8FAFCL)
}

data class UserSettings(
    val lengthUnit: LengthUnit = LengthUnit.M,
    val inchPrecision: InchFractionPrecision = InchFractionPrecision.SIXTEENTH,
    val volumeUnit: VolumeUnit = VolumeUnit.CUBIC_METER,
    val beamColor: BeamColorPreset = BeamColorPreset.YELLOW,
    val screenDpiScaleFactor: Float = 1.0f,
    val cameraEyeHeightMeters: Float = 1.50f,
    val zoomLoupeEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val showRulerTicks: Boolean = true,
    val autoPinSteadyHold: Boolean = false
)

enum class SnapType(val label: String) {
    NONE("Free"),
    VERTEX("Vertex Lock"),
    MIDPOINT("Midpoint"),
    HORIZONTAL("Horizontal"),
    VERTICAL("Vertical"),
    RIGHT_ANGLE("90° Corner"),
    CLOSE_LOOP("Close Shape")
}

data class MagneticSnapResult(
    val point: Point3D,
    val snapType: SnapType,
    val snappedTargetId: String? = null
)

@Serializable
enum class WallOpeningType(val label: String) {
    DOOR("Door"),
    WINDOW("Window")
}

@Serializable
data class WallOpening(
    val id: String = UUID.randomUUID().toString(),
    val type: WallOpeningType,
    val wallIndex: Int,
    val offsetFromWallStartMeters: Float,
    val widthMeters: Float,
    val heightMeters: Float,
    val sillHeightMeters: Float = if (type == WallOpeningType.DOOR) 0f else 0.9f,
    val label: String = type.label
)

/**
 * Polymorphic measurement object stored inside a multi-measurement scene.
 */
@Serializable
sealed interface SceneItem {
    val id: String
    val label: String
    val colorHex: Long
    val createdAtMillis: Long

    fun anchorPoints(): List<Point3D>
    fun withUpdatedLabel(newLabel: String): SceneItem
    fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem

    @Serializable
    @SerialName("line")
    data class Line(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Line",
        override val colorHex: Long = BeamColorPreset.ORANGE.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val start: Point3D,
        val end: Point3D,
        val normalized2D: List<NormalizedPoint2D> = emptyList()
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = listOf(start, end)
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            start = if (start.id == pointId) newPos.copy(id = pointId) else start,
            end = if (end.id == pointId) newPos.copy(id = pointId) else end
        )
    }

    @Serializable
    @SerialName("polyline")
    data class Polyline(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Polyline",
        override val colorHex: Long = BeamColorPreset.ORANGE.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val points: List<Point3D>,
        val normalized2D: List<NormalizedPoint2D> = emptyList()
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = points
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            points = points.map { if (it.id == pointId) newPos.copy(id = pointId) else it }
        )
    }

    @Serializable
    @SerialName("rangefinder")
    data class RangefinderPin(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Range Distance",
        override val colorHex: Long = BeamColorPreset.CYAN.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val cameraOrigin: Point3D,
        val targetPoint: Point3D
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = listOf(cameraOrigin, targetPoint)
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            targetPoint = if (targetPoint.id == pointId) newPos.copy(id = pointId) else targetPoint
        )
    }

    @Serializable
    @SerialName("height")
    data class Height(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Height",
        override val colorHex: Long = BeamColorPreset.ORANGE.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val basePoint: Point3D,
        val topPoint: Point3D
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = listOf(basePoint, topPoint)
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            basePoint = if (basePoint.id == pointId) newPos.copy(id = pointId) else basePoint,
            topPoint = if (topPoint.id == pointId) newPos.copy(id = pointId) else topPoint
        )
    }

    @Serializable
    @SerialName("angle")
    data class Angle(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Angle",
        override val colorHex: Long = BeamColorPreset.YELLOW.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val armA: Point3D,
        val vertex: Point3D,
        val armB: Point3D,
        val normalized2D: List<NormalizedPoint2D> = emptyList()
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = listOf(armA, vertex, armB)
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            armA = if (armA.id == pointId) newPos.copy(id = pointId) else armA,
            vertex = if (vertex.id == pointId) newPos.copy(id = pointId) else vertex,
            armB = if (armB.id == pointId) newPos.copy(id = pointId) else armB
        )
    }

    @Serializable
    @SerialName("rectangle")
    data class Rectangle(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Rectangle",
        override val colorHex: Long = BeamColorPreset.ORANGE.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val corners: List<Point3D>, // 4 ordered corners [C0, C1, C2, C3]
        val planeNormal: Vector3D = Vector3D.UP
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = corners
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            corners = corners.map { if (it.id == pointId) newPos.copy(id = pointId) else it }
        )
    }

    @Serializable
    @SerialName("circle")
    data class Circle(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Circle",
        override val colorHex: Long = BeamColorPreset.ORANGE.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val center: Point3D,
        val edgePoint: Point3D,
        val planeNormal: Vector3D = Vector3D.UP
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = listOf(center, edgePoint)
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            center = if (center.id == pointId) newPos.copy(id = pointId) else center,
            edgePoint = if (edgePoint.id == pointId) newPos.copy(id = pointId) else edgePoint
        )
    }

    @Serializable
    @SerialName("polygon_area")
    data class PolygonArea(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Area",
        override val colorHex: Long = BeamColorPreset.ORANGE.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val vertices: List<Point3D>,
        val normalized2D: List<NormalizedPoint2D> = emptyList()
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = vertices
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            vertices = vertices.map { if (it.id == pointId) newPos.copy(id = pointId) else it }
        )
    }

    @Serializable
    @SerialName("box_volume")
    data class BoxVolume(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Box Volume",
        override val colorHex: Long = BeamColorPreset.ORANGE.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val baseCorners: List<Point3D>, // 4 ordered base corners
        val heightMeters: Float
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = baseCorners
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            baseCorners = baseCorners.map { if (it.id == pointId) newPos.copy(id = pointId) else it }
        )
    }

    @Serializable
    @SerialName("cylinder_volume")
    data class CylinderVolume(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Cylinder Volume",
        override val colorHex: Long = BeamColorPreset.ORANGE.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val center: Point3D,
        val edgePoint: Point3D,
        val heightMeters: Float
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = listOf(center, edgePoint)
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            center = if (center.id == pointId) newPos.copy(id = pointId) else center,
            edgePoint = if (edgePoint.id == pointId) newPos.copy(id = pointId) else edgePoint
        )
    }

    @Serializable
    @SerialName("extruded_poly_volume")
    data class ExtrudedPolygonVolume(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "3D Poly Volume",
        override val colorHex: Long = BeamColorPreset.ORANGE.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val baseVertices: List<Point3D>,
        val heightMeters: Float
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = baseVertices
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            baseVertices = baseVertices.map { if (it.id == pointId) newPos.copy(id = pointId) else it }
        )
    }

    @Serializable
    @SerialName("room_plan")
    data class RoomPlan(
        override val id: String = UUID.randomUUID().toString(),
        override val label: String = "Room Plan",
        override val colorHex: Long = BeamColorPreset.ORANGE.hex,
        override val createdAtMillis: Long = System.currentTimeMillis(),
        val floorCorners: List<Point3D>,
        val ceilingHeightMeters: Float,
        val openings: List<WallOpening> = emptyList()
    ) : SceneItem {
        override fun anchorPoints(): List<Point3D> = floorCorners
        override fun withUpdatedLabel(newLabel: String): SceneItem = copy(label = newLabel)
        override fun withMovedPoint(pointId: String, newPos: Point3D): SceneItem = copy(
            floorCorners = floorCorners.map { if (it.id == pointId) newPos.copy(id = pointId) else it }
        )
    }
}

enum class SceneSourceType(val label: String) {
    AR_MULTI_SCENE("AR 3D Scene"),
    ROOM_FLOOR_PLAN("Room Floor Plan"),
    PHOTO_RULER("Photo Ruler"),
    IMU_TRIG("Trig Rangefinder"),
    LEGACY_V1("Imported Session")
}

data class ProjectFolder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val notes: String = "",
    val accentColorHex: Long = BeamColorPreset.ORANGE.hex,
    val sceneCount: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class SavedScene(
    val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val title: String,
    val sourceType: SceneSourceType,
    val items: List<SceneItem>,
    val notes: String = "",
    val snapshotPath: String? = null,
    val sourcePhotoPath: String? = null,
    val referenceMetersPerNormUnit: Float? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

enum class TrackingQuality(val label: String) {
    UNAVAILABLE("No AR"),
    INITIALIZING("Move phone slowly to scan..."),
    PLANE_ONLY("Surface Locked"),
    DEPTH_SUPPORTED("3D Depth + Plane"),
    GOOD("High Precision")
}

data class LevelReading(
    val pitchDegrees: Float = 0f,
    val rollDegrees: Float = 0f,
    val cameraElevationDegrees: Float = 0f,
    val planeSlopeDegrees: Float? = null,
    val tarePitchDegrees: Float = 0f,
    val tareRollDegrees: Float = 0f,
    val isLevel: Boolean = false,
    val isPlumb: Boolean = false
)
