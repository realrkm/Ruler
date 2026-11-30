package com.ruler.ar.domain.math

import com.ruler.ar.domain.model.BeamColorPreset
import com.ruler.ar.domain.model.DetectedShapeKind
import com.ruler.ar.domain.model.LiveAutoDetectedObject
import com.ruler.ar.domain.model.NormalizedRect2D
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.Vector3D
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Complete unified P (Perimeter), S (Surface/Planar Area), H (Height), and V (Volume)
 * summary statistics matching the stacked violet telemetry pills in AR Ruler 3D.
 */
data class UnifiedShapeTelemetry(
    val perimeterMeters: Float,
    val surfaceAreaSqMeters: Float,
    val heightMeters: Float?,
    val volumeCubicMeters: Float?
)

/**
 * Pure-Kotlin 3D spatial solver & temporal stabilizer for zero-tap ("Point & Measure")
 * object dimensioning across ARCore Depth, ARCore Planes, and Non-AR Camera+IMU modes.
 */
object AutoDimensionSolver {

    /**
     * Computes exact `P=`, `S=`, `H=`, `V=` values for any 2D or 3D [SceneItem].
     * For a 3D Box (W, D, H): P = 4*(W + D + H) [all 12 edges], S = 2*(WD + WH + DH), V = W*D*H.
     * For a 3D Cylinder (r, H): P = 4*pi*r [top + bottom rims], S = 2*pi*r^2 + 2*pi*r*H, V = pi*r^2*H.
     */
    fun computeTelemetry(item: SceneItem): UnifiedShapeTelemetry? {
        return when (item) {
            is SceneItem.Rectangle -> {
                val m = SpatialGeometryEngine.rectangleMetrics(item.corners)
                UnifiedShapeTelemetry(
                    perimeterMeters = m.perimeterMeters,
                    surfaceAreaSqMeters = m.areaSqMeters,
                    heightMeters = null,
                    volumeCubicMeters = null
                )
            }
            is SceneItem.Circle -> {
                val c = SpatialGeometryEngine.circleMetrics(item.center, item.edgePoint)
                UnifiedShapeTelemetry(
                    perimeterMeters = c.circumferenceMeters,
                    surfaceAreaSqMeters = c.areaSqMeters,
                    heightMeters = null,
                    volumeCubicMeters = null
                )
            }
            is SceneItem.PolygonArea -> {
                val area = SpatialGeometryEngine.polygonArea3D(item.vertices)
                val perim = SpatialGeometryEngine.totalPathLength(item.vertices, closed = true)
                UnifiedShapeTelemetry(
                    perimeterMeters = perim,
                    surfaceAreaSqMeters = area,
                    heightMeters = null,
                    volumeCubicMeters = null
                )
            }
            is SceneItem.BoxVolume -> {
                val r = SpatialGeometryEngine.rectangleMetrics(item.baseCorners)
                val v = SpatialGeometryEngine.boxVolumeMetrics(item.baseCorners, item.heightMeters)
                val totalWireframePerimeter = 4f * (r.widthMeters + r.depthMeters + v.heightMeters)
                UnifiedShapeTelemetry(
                    perimeterMeters = totalWireframePerimeter,
                    surfaceAreaSqMeters = v.surfaceAreaSqMeters,
                    heightMeters = v.heightMeters,
                    volumeCubicMeters = v.volumeCubicMeters
                )
            }
            is SceneItem.CylinderVolume -> {
                val c = SpatialGeometryEngine.circleMetrics(item.center, item.edgePoint)
                val v = SpatialGeometryEngine.cylinderVolumeMetrics(item.center, item.edgePoint, item.heightMeters)
                UnifiedShapeTelemetry(
                    perimeterMeters = 2f * c.circumferenceMeters,
                    surfaceAreaSqMeters = v.surfaceAreaSqMeters,
                    heightMeters = v.heightMeters,
                    volumeCubicMeters = v.volumeCubicMeters
                )
            }
            is SceneItem.ExtrudedPolygonVolume -> {
                val basePerim = SpatialGeometryEngine.totalPathLength(item.baseVertices, closed = true)
                val v = SpatialGeometryEngine.extrudedPolygonVolumeMetrics(item.baseVertices, item.heightMeters)
                val totalEdges = 2f * basePerim + item.baseVertices.size * v.heightMeters
                UnifiedShapeTelemetry(
                    perimeterMeters = totalEdges,
                    surfaceAreaSqMeters = v.surfaceAreaSqMeters,
                    heightMeters = v.heightMeters,
                    volumeCubicMeters = v.volumeCubicMeters
                )
            }
            is SceneItem.RoomPlan -> {
                val rm = SpatialGeometryEngine.roomPlanMetrics(item.floorCorners, item.ceilingHeightMeters, item.openings)
                UnifiedShapeTelemetry(
                    perimeterMeters = rm.perimeterMeters,
                    surfaceAreaSqMeters = rm.floorAreaSqMeters,
                    heightMeters = rm.ceilingHeightMeters,
                    volumeCubicMeters = rm.volumeCubicMeters
                )
            }
            else -> null
        }
    }

    /**
     * Exact ray-plane intersection P = rayOrigin + t * rayDirection.
     */
    fun intersectRayWithPlane(
        rayOrigin: Point3D,
        rayDirection: Vector3D,
        planePoint: Point3D,
        planeNormal: Vector3D
    ): Point3D? {
        val dirMag = sqrt(
            rayDirection.x * rayDirection.x +
                rayDirection.y * rayDirection.y +
                rayDirection.z * rayDirection.z
        )
        val normMag = sqrt(
            planeNormal.x * planeNormal.x +
                planeNormal.y * planeNormal.y +
                planeNormal.z * planeNormal.z
        )
        if (dirMag < 1e-5f || normMag < 1e-5f) return null

        val dx = rayDirection.x / dirMag
        val dy = rayDirection.y / dirMag
        val dz = rayDirection.z / dirMag
        val nx = planeNormal.x / normMag
        val ny = planeNormal.y / normMag
        val nz = planeNormal.z / normMag

        val denom = dx * nx + dy * ny + dz * nz
        if (abs(denom) < 1e-3f) return null

        val wx = planePoint.x - rayOrigin.x
        val wy = planePoint.y - rayOrigin.y
        val wz = planePoint.z - rayOrigin.z
        val t = (wx * nx + wy * ny + wz * nz) / denom
        if (t < 0.06f || t > 20f) return null

        return Point3D(
            x = rayOrigin.x + dx * t,
            y = rayOrigin.y + dy * t,
            z = rayOrigin.z + dz * t
        )
    }

    /**
     * Fits a Principal-Component Oriented 3D Bounding Box (or Cylinder) to a 3D foreground
     * point cluster resting on horizontal plane `y = basePlaneY`.
     */
    fun fit3DObjectFromPointCluster(
        clusterPoints: List<Point3D>,
        basePlaneY: Float,
        circularityHint: Float = 0f,
        colorHex: Long = BeamColorPreset.YELLOW.hex,
        label: String = "Auto Object"
    ): Pair<DetectedShapeKind, SceneItem>? {
        val elevated = clusterPoints.filter { (it.y - basePlaneY) in 0.02f..4.0f }
        if (elevated.size < 8) return null

        val sortedHeights = elevated.map { it.y - basePlaneY }.sorted()
        val p92Idx = ((sortedHeights.size - 1) * 0.92f).toInt().coerceIn(0, sortedHeights.lastIndex)
        val heightMeters = sortedHeights[p92Idx].coerceIn(0.03f, 3.8f)

        val n = elevated.size.toFloat()
        val meanX = elevated.sumOf { it.x.toDouble() }.toFloat() / n
        val meanZ = elevated.sumOf { it.z.toDouble() }.toFloat() / n

        var covXX = 0f
        var covXZ = 0f
        var covZZ = 0f
        for (p in elevated) {
            val dx = p.x - meanX
            val dz = p.z - meanZ
            covXX += dx * dx
            covXZ += dx * dz
            covZZ += dz * dz
        }
        covXX /= n
        covXZ /= n
        covZZ /= n

        val yaw = 0.5f * atan2(2f * covXZ, covXX - covZZ)
        val ux = cos(yaw)
        val uz = sin(yaw)
        val wx = -uz
        val wz = ux

        var minU = Float.POSITIVE_INFINITY
        var maxU = Float.NEGATIVE_INFINITY
        var minW = Float.POSITIVE_INFINITY
        var maxW = Float.NEGATIVE_INFINITY
        for (p in elevated) {
            val dx = p.x - meanX
            val dz = p.z - meanZ
            val u = dx * ux + dz * uz
            val w = dx * wx + dz * wz
            if (u < minU) minU = u
            if (u > maxU) maxU = u
            if (w < minW) minW = w
            if (w > maxW) maxW = w
        }

        val spanU = (maxU - minU).coerceIn(0.04f, 6.0f)
        val spanW = (maxW - minW).coerceIn(0.04f, 6.0f)

        // Check cylinder fit when circularityHint is high and aspect ratio of footprint is near 1:1
        val aspect = minOf(spanU, spanW) / maxOf(spanU, spanW)
        if (circularityHint >= 0.62f && aspect >= 0.68f) {
            val radius = (spanU + spanW) * 0.25f
            val center = Point3D(
                x = meanX + ux * ((minU + maxU) * 0.5f) + wx * ((minW + maxW) * 0.5f),
                y = basePlaneY,
                z = meanZ + uz * ((minU + maxU) * 0.5f) + wz * ((minW + maxW) * 0.5f)
            )
            val edge = Point3D(center.x + ux * radius, basePlaneY, center.z + uz * radius)
            return DetectedShapeKind.CYLINDER_3D to SceneItem.CylinderVolume(
                label = label,
                colorHex = colorHex,
                center = center,
                edgePoint = edge,
                heightMeters = heightMeters
            )
        }

        fun corner(u: Float, w: Float) = Point3D(
            x = meanX + ux * u + wx * w,
            y = basePlaneY,
            z = meanZ + uz * u + wz * w
        )

        val baseCorners = listOf(
            corner(minU, minW),
            corner(maxU, minW),
            corner(maxU, maxW),
            corner(minU, maxW)
        )
        return DetectedShapeKind.BOX_3D to SceneItem.BoxVolume(
            label = label,
            colorHex = colorHex,
            baseCorners = baseCorners,
            heightMeters = heightMeters
        )
    }

    /**
     * Solves 3D metric dimensions from a 2D detected bounding box + camera corner rays +
     * supporting 3D plane `(supportPoint, supportNormal)` — works on ALL ARCore phones!
     */
    fun solveFrom2DBoxAndPlane(
        cameraOrigin: Point3D,
        supportPoint: Point3D,
        supportNormal: Vector3D,
        topLeftRay: Vector3D,
        topCenterRay: Vector3D,
        topRightRay: Vector3D,
        bottomLeftRay: Vector3D,
        bottomCenterRay: Vector3D,
        bottomRightRay: Vector3D,
        circularityScore: Float = 0f,
        depthAspectRatio: Float = 0.85f,
        colorHex: Long = BeamColorPreset.YELLOW.hex,
        label: String = "Auto Object"
    ): Pair<DetectedShapeKind, SceneItem>? {
        val isVerticalWall = abs(supportNormal.y) < 0.42f

        if (isVerticalWall) {
            // Project 4 screen corners onto the vertical wall plane (e.g., painting, window, door)
            val tl = intersectRayWithPlane(cameraOrigin, topLeftRay, supportPoint, supportNormal) ?: return null
            val tr = intersectRayWithPlane(cameraOrigin, topRightRay, supportPoint, supportNormal) ?: return null
            val bl = intersectRayWithPlane(cameraOrigin, bottomLeftRay, supportPoint, supportNormal) ?: return null
            val corners = SpatialGeometryEngine.buildOrthogonalRectangle(bl, Point3D(tr.x, bl.y, tr.z), tr, supportNormal)
            val m = SpatialGeometryEngine.rectangleMetrics(corners)
            if (m.widthMeters < 0.03f || m.depthMeters < 0.03f || m.widthMeters > 8f || m.depthMeters > 8f) {
                return null
            }
            return DetectedShapeKind.WALL_RECTANGLE to SceneItem.Rectangle(
                label = label,
                colorHex = colorHex,
                corners = corners,
                planeNormal = supportNormal
            )
        }

        // Horizontal floor / tabletop object
        val baseY = supportPoint.y
        val horizPlaneNormal = Vector3D.UP
        val basePlaneRef = Point3D(supportPoint.x, baseY, supportPoint.z)

        val pBL = intersectRayWithPlane(cameraOrigin, bottomLeftRay, basePlaneRef, horizPlaneNormal)
        val pBC = intersectRayWithPlane(cameraOrigin, bottomCenterRay, basePlaneRef, horizPlaneNormal)
            ?: Point3D(supportPoint.x, baseY, supportPoint.z)
        val pBR = intersectRayWithPlane(cameraOrigin, bottomRightRay, basePlaneRef, horizPlaneNormal)

        // Compute front base edge [frontLeft -> frontRight]
        val frontLeft: Point3D
        val frontRight: Point3D
        if (pBL != null && pBR != null && SpatialGeometryEngine.distance(pBL, pBR) in 0.04f..5.0f) {
            frontLeft = pBL.copy(y = baseY)
            frontRight = pBR.copy(y = baseY)
        } else {
            return null
        }

        val widthM = SpatialGeometryEngine.distance(frontLeft, frontRight)
        if (widthM < 0.04f || widthM > 5.0f) return null

        // Extrude top-center ray vertically above front-base midpoint to get exact object height H!
        val frontMid = SpatialGeometryEngine.midpoint(frontLeft, frontRight)
        val rawH = SpatialGeometryEngine.extrudeAlongVerticalAxis(
            baseAnchor = frontMid,
            cameraOrigin = cameraOrigin,
            cameraRayDirection = topCenterRay
        ) ?: (widthM * 0.75f)
        val heightM = rawH.coerceIn(0.04f, 3.5f)

        // Away-from-camera horizontal unit vector in XZ plane for object depth D
        val awayX = frontMid.x - cameraOrigin.x
        val awayZ = frontMid.z - cameraOrigin.z
        val awayMag = hypot(awayX.toDouble(), awayZ.toDouble()).toFloat().coerceAtLeast(1e-4f)
        val dx = awayX / awayMag
        val dz = awayZ / awayMag

        if (circularityScore >= 0.62f) {
            val radius = widthM * 0.5f
            val center = Point3D(
                x = frontMid.x + dx * radius,
                y = baseY,
                z = frontMid.z + dz * radius
            )
            val edge = Point3D(
                x = center.x + (frontRight.x - frontMid.x),
                y = baseY,
                z = center.z + (frontRight.z - frontMid.z)
            )
            return DetectedShapeKind.CYLINDER_3D to SceneItem.CylinderVolume(
                label = label,
                colorHex = colorHex,
                center = center,
                edgePoint = edge,
                heightMeters = heightM
            )
        }

        val depthM = (widthM * depthAspectRatio.coerceIn(0.45f, 1.35f)).coerceIn(0.04f, 4.0f)
        // Orthogonal perpendicular in XZ to front edge
        val ux = (frontRight.x - frontLeft.x) / widthM
        val uz = (frontRight.z - frontLeft.z) / widthM
        var px = -uz
        var pz = ux
        // Ensure perpendicular points away from camera
        if (px * dx + pz * dz < 0f) {
            px = -px
            pz = -pz
        }

        val backRight = Point3D(frontRight.x + px * depthM, baseY, frontRight.z + pz * depthM)
        val backLeft = Point3D(frontLeft.x + px * depthM, baseY, frontLeft.z + pz * depthM)

        return DetectedShapeKind.BOX_3D to SceneItem.BoxVolume(
            label = label,
            colorHex = colorHex,
            baseCorners = listOf(frontLeft, frontRight, backRight, backLeft),
            heightMeters = heightM
        )
    }

    /**
     * Zero-tap 3D object solver for Non-AR CameraX + IMU devices using eye-height & FOV geometry.
     */
    fun solveFromNonArCameraBox(
        boxNorm: NormalizedRect2D,
        cameraEyeHeightMeters: Float,
        cameraElevationDegrees: Float,
        circularityScore: Float = 0f,
        hfovDegrees: Float = 56f,
        vfovDegrees: Float = 70f,
        colorHex: Long = BeamColorPreset.YELLOW.hex,
        label: String = "Auto Object"
    ): LiveAutoDetectedObject? {
        if (boxNorm.width < 0.06f || boxNorm.height < 0.06f) return null

        // Depression angle (positive = below horizon) to bottom of object box
        val bottomOffsetDeg = (boxNorm.bottom - 0.5f) * vfovDegrees
        val topOffsetDeg = (boxNorm.top - 0.5f) * vfovDegrees
        val bottomDepressionDeg = (-cameraElevationDegrees + bottomOffsetDeg).coerceIn(4f, 82f)
        val topElevationDeg = (cameraElevationDegrees - topOffsetDeg).coerceIn(-80f, 80f)

        val groundDistM = (cameraEyeHeightMeters / tan(Math.toRadians(bottomDepressionDeg.toDouble())))
            .toFloat()
            .coerceIn(0.25f, 8.0f)
        val slantDistM = hypot(groundDistM.toDouble(), cameraEyeHeightMeters.toDouble()).toFloat()

        val halfAngularWidthRad = Math.toRadians((boxNorm.width * hfovDegrees * 0.5f).toDouble())
        val widthM = (2.0 * slantDistM * tan(halfAngularWidthRad)).toFloat().coerceIn(0.05f, 4.5f)
        val topY = (cameraEyeHeightMeters + groundDistM * tan(Math.toRadians(topElevationDeg.toDouble())))
            .toFloat()
        val heightM = topY.coerceIn(0.05f, 3.2f)

        val halfW = widthM * 0.5f
        val item: SceneItem
        val kind: DetectedShapeKind
        if (circularityScore >= 0.62f) {
            kind = DetectedShapeKind.CYLINDER_3D
            val r = halfW
            val center = Point3D(0f, 0f, -(groundDistM + r))
            val edge = Point3D(r, 0f, -(groundDistM + r))
            item = SceneItem.CylinderVolume(
                label = label,
                colorHex = colorHex,
                center = center,
                edgePoint = edge,
                heightMeters = heightM
            )
        } else {
            kind = DetectedShapeKind.BOX_3D
            val depthM = (widthM * 0.85f).coerceIn(0.05f, 3.5f)
            val corners = listOf(
                Point3D(-halfW, 0f, -groundDistM),
                Point3D(halfW, 0f, -groundDistM),
                Point3D(halfW, 0f, -(groundDistM + depthM)),
                Point3D(-halfW, 0f, -(groundDistM + depthM))
            )
            item = SceneItem.BoxVolume(
                label = label,
                colorHex = colorHex,
                baseCorners = corners,
                heightMeters = heightM
            )
        }

        return LiveAutoDetectedObject(
            trackingKey = "non_ar_auto",
            shapeKind = kind,
            categoryLabel = label,
            confidence = 0.85f,
            previewItem = item,
            screenBoundsNorm = boxNorm
        )
    }
}

/**
 * Exponential Moving Average (EMA) smoother so zero-tap 3D wireframes lock smoothly without jitter.
 */
class AutoDetectionStabilizer(private val alpha: Float = 0.30f) {

    private var prevKey: String? = null
    private var prevItem: SceneItem? = null
    private var prevBounds: NormalizedRect2D? = null
    private var steadyCount: Int = 0

    fun reset() {
        prevKey = null
        prevItem = null
        prevBounds = null
        steadyCount = 0
    }

    fun smooth(candidate: LiveAutoDetectedObject): LiveAutoDetectedObject {
        val lastItem = prevItem
        val lastBounds = prevBounds
        val sameRegion = lastBounds != null &&
            abs(candidate.screenBoundsNorm.centerX - lastBounds.centerX) < 0.14f &&
            abs(candidate.screenBoundsNorm.centerY - lastBounds.centerY) < 0.14f

        if (lastItem == null || !sameRegion || lastItem::class != candidate.previewItem::class) {
            prevKey = candidate.trackingKey
            prevItem = candidate.previewItem
            prevBounds = candidate.screenBoundsNorm
            steadyCount = 1
            return candidate.copy(steadyFrames = 1)
        }

        val smoothedBounds = NormalizedRect2D(
            left = lerp(lastBounds!!.left, candidate.screenBoundsNorm.left),
            top = lerp(lastBounds.top, candidate.screenBoundsNorm.top),
            right = lerp(lastBounds.right, candidate.screenBoundsNorm.right),
            bottom = lerp(lastBounds.bottom, candidate.screenBoundsNorm.bottom)
        )

        val smoothedItem: SceneItem = when (val next = candidate.previewItem) {
            is SceneItem.BoxVolume -> {
                val p = lastItem as SceneItem.BoxVolume
                if (p.baseCorners.size == 4 && next.baseCorners.size == 4) {
                    val corners = (0..3).map { i -> lerpPt(p.baseCorners[i], next.baseCorners[i]) }
                    val h = lerp(p.heightMeters, next.heightMeters)
                    if (abs(h - p.heightMeters) < 0.025f) steadyCount++ else steadyCount = 1
                    next.copy(id = p.id, baseCorners = corners, heightMeters = h)
                } else next
            }
            is SceneItem.CylinderVolume -> {
                val p = lastItem as SceneItem.CylinderVolume
                val c = lerpPt(p.center, next.center)
                val e = lerpPt(p.edgePoint, next.edgePoint)
                val h = lerp(p.heightMeters, next.heightMeters)
                if (abs(h - p.heightMeters) < 0.025f) steadyCount++ else steadyCount = 1
                next.copy(id = p.id, center = c, edgePoint = e, heightMeters = h)
            }
            is SceneItem.Rectangle -> {
                val p = lastItem as SceneItem.Rectangle
                if (p.corners.size == 4 && next.corners.size == 4) {
                    val corners = (0..3).map { i -> lerpPt(p.corners[i], next.corners[i]) }
                    steadyCount++
                    next.copy(id = p.id, corners = corners)
                } else next
            }
            else -> next
        }

        prevItem = smoothedItem
        prevBounds = smoothedBounds
        return candidate.copy(
            previewItem = smoothedItem,
            screenBoundsNorm = smoothedBounds,
            steadyFrames = steadyCount
        )
    }

    private fun lerp(a: Float, b: Float): Float = a + alpha * (b - a)

    private fun lerpPt(a: Point3D, b: Point3D): Point3D = Point3D(
        x = lerp(a.x, b.x),
        y = lerp(a.y, b.y),
        z = lerp(a.z, b.z),
        id = a.id
    )
}
