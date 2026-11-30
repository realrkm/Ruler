package com.ruler.ar.domain.math

import com.ruler.ar.domain.model.MagneticSnapResult
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.QuaternionData
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SnapType
import com.ruler.ar.domain.model.Vector3D
import com.ruler.ar.domain.model.WallOpening
import com.ruler.ar.domain.model.WallOpeningType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class CircleMetrics(
    val radiusMeters: Float,
    val diameterMeters: Float,
    val circumferenceMeters: Float,
    val areaSqMeters: Float
)

data class RectangleMetrics(
    val widthMeters: Float,
    val depthMeters: Float,
    val perimeterMeters: Float,
    val areaSqMeters: Float
)

data class VolumeMetrics(
    val baseAreaSqMeters: Float,
    val heightMeters: Float,
    val volumeCubicMeters: Float,
    val surfaceAreaSqMeters: Float
)

data class WallSegmentInfo(
    val wallIndex: Int,
    val start: Point3D,
    val end: Point3D,
    val lengthMeters: Float,
    val heightMeters: Float,
    val grossAreaSqMeters: Float,
    val openingsAreaSqMeters: Float,
    val netAreaSqMeters: Float,
    val openings: List<WallOpening>
)

data class RoomPlanMetrics(
    val floorAreaSqMeters: Float,
    val perimeterMeters: Float,
    val ceilingHeightMeters: Float,
    val grossWallAreaSqMeters: Float,
    val openingsAreaSqMeters: Float,
    val netWallAreaSqMeters: Float,
    val volumeCubicMeters: Float,
    val walls: List<WallSegmentInfo>
)

/**
 * Pure 3D spatial geometry, ray-axis extrusion, surface alignment, and magnetic snap engine.
 */
object SpatialGeometryEngine {

    private const val VERTEX_SNAP_RADIUS_M = 0.055f
    private const val MIDPOINT_SNAP_RADIUS_M = 0.035f
    private const val AXIS_SNAP_THRESHOLD_M = 0.035f
    private const val RIGHT_ANGLE_COS_THRESHOLD = 0.087f // ~5 degrees around 90°

    fun distance(a: Point3D, b: Point3D): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dz = b.z - a.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun midpoint(a: Point3D, b: Point3D): Point3D = Point3D(
        x = (a.x + b.x) * 0.5f,
        y = (a.y + b.y) * 0.5f,
        z = (a.z + b.z) * 0.5f
    )

    fun totalPathLength(points: List<Point3D>, closed: Boolean = false): Float {
        if (points.size < 2) return 0f
        var sum = 0f
        for (i in 0 until points.size - 1) {
            sum += distance(points[i], points[i + 1])
        }
        if (closed && points.size >= 3) {
            sum += distance(points.last(), points.first())
        }
        return sum
    }

    fun verticalHeight(base: Point3D, top: Point3D): Float = abs(top.y - base.y)

    /**
     * Computes the area of an arbitrary 3D planar polygon using Newell's normal vector method.
     */
    fun polygonArea3D(points: List<Point3D>): Float {
        if (points.size < 3) return 0f
        var nx = 0f
        var ny = 0f
        var nz = 0f
        val n = points.size
        for (i in 0 until n) {
            val curr = points[i]
            val next = points[(i + 1) % n]
            nx += (curr.y - next.y) * (curr.z + next.z)
            ny += (curr.z - next.z) * (curr.x + next.x)
            nz += (curr.x - next.x) * (curr.y + next.y)
        }
        return 0.5f * sqrt(nx * nx + ny * ny + nz * nz)
    }

    /**
     * Interior angle in degrees [0..180] at [vertex] formed by [armA] and [armB].
     */
    fun angleDegrees(armA: Point3D, vertex: Point3D, armB: Point3D): Float {
        val v1x = armA.x - vertex.x
        val v1y = armA.y - vertex.y
        val v1z = armA.z - vertex.z
        val v2x = armB.x - vertex.x
        val v2y = armB.y - vertex.y
        val v2z = armB.z - vertex.z

        val mag1 = sqrt(v1x * v1x + v1y * v1y + v1z * v1z)
        val mag2 = sqrt(v2x * v2x + v2y * v2y + v2z * v2z)
        if (mag1 < 1e-5f || mag2 < 1e-5f) return 0f

        val dot = ((v1x * v2x + v1y * v2y + v1z * v2z) / (mag1 * mag2)).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(dot.toDouble())).toFloat()
    }

    /**
     * Generates 3D arc points between [armA] and [armB] around [vertex] for visual rendering.
     */
    fun angleArcPoints3D(
        armA: Point3D,
        vertex: Point3D,
        armB: Point3D,
        steps: Int = 18
    ): List<Point3D> {
        val d1 = distance(vertex, armA)
        val d2 = distance(vertex, armB)
        if (d1 < 1e-4f || d2 < 1e-4f) return emptyList()
        val arcRadius = (minOf(d1, d2) * 0.28f).coerceIn(0.03f, 0.25f)

        val u1 = Vector3D((armA.x - vertex.x) / d1, (armA.y - vertex.y) / d1, (armA.z - vertex.z) / d1)
        val u2 = Vector3D((armB.x - vertex.x) / d2, (armB.y - vertex.y) / d2, (armB.z - vertex.z) / d2)

        return (0..steps).map { i ->
            val t = i.toFloat() / steps.toFloat()
            val rx = u1.x * (1f - t) + u2.x * t
            val ry = u1.y * (1f - t) + u2.y * t
            val rz = u1.z * (1f - t) + u2.z * t
            val rMag = sqrt(rx * rx + ry * ry + rz * rz)
            if (rMag < 1e-5f) {
                vertex
            } else {
                Point3D(
                    x = vertex.x + (rx / rMag) * arcRadius,
                    y = vertex.y + (ry / rMag) * arcRadius,
                    z = vertex.z + (rz / rMag) * arcRadius
                )
            }
        }
    }

    /**
     * Builds an exact 90-degree 4-corner rectangle [c0, c1, c2, c3] from edge [c0 -> c1]
     * and candidate third point [rawC2] projected onto the in-plane perpendicular direction.
     */
    fun buildOrthogonalRectangle(
        c0: Point3D,
        c1: Point3D,
        rawC2: Point3D,
        planeNormal: Vector3D = Vector3D.UP
    ): List<Point3D> {
        val ex = c1.x - c0.x
        val ey = c1.y - c0.y
        val ez = c1.z - c0.z
        val eLen = sqrt(ex * ex + ey * ey + ez * ez)
        if (eLen < 1e-5f) return listOf(c0, c1, rawC2, c0)

        val ux = ex / eLen
        val uy = ey / eLen
        val uz = ez / eLen

        // Cross product: perp = planeNormal x u
        var px = planeNormal.y * uz - planeNormal.z * uy
        var py = planeNormal.z * ux - planeNormal.x * uz
        var pz = planeNormal.x * uy - planeNormal.y * ux
        var pLen = sqrt(px * px + py * py + pz * pz)

        // Fallback if edge was nearly parallel to planeNormal
        if (pLen < 1e-4f) {
            px = -uz
            py = 0f
            pz = ux
            pLen = sqrt(px * px + pz * pz).coerceAtLeast(1e-4f)
        }
        px /= pLen
        py /= pLen
        pz /= pLen

        val vx = rawC2.x - c1.x
        val vy = rawC2.y - c1.y
        val vz = rawC2.z - c1.z
        val signedDepth = vx * px + vy * py + vz * pz

        val ox = px * signedDepth
        val oy = py * signedDepth
        val oz = pz * signedDepth

        val c2 = Point3D(c1.x + ox, c1.y + oy, c1.z + oz, id = rawC2.id)
        val c3 = Point3D(c0.x + ox, c0.y + oy, c0.z + oz)
        return listOf(c0, c1, c2, c3)
    }

    /**
     * Builds a 4-corner axis-aligned rectangle from 2 opposite corners (used for legacy v1 migration).
     */
    fun buildAxisAlignedRectangleFromOppositeCorners(a: Point3D, b: Point3D): List<Point3D> {
        val dy = abs(b.y - a.y)
        return if (dy > 0.05f) {
            // Vertical rectangle
            listOf(
                a,
                Point3D(b.x, a.y, b.z),
                b,
                Point3D(a.x, b.y, a.z)
            )
        } else {
            val midY = (a.y + b.y) * 0.5f
            listOf(
                Point3D(a.x, midY, a.z, id = a.id),
                Point3D(b.x, midY, a.z),
                Point3D(b.x, midY, b.z, id = b.id),
                Point3D(a.x, midY, b.z)
            )
        }
    }

    fun rectangleMetrics(corners: List<Point3D>): RectangleMetrics {
        if (corners.size < 4) return RectangleMetrics(0f, 0f, 0f, 0f)
        val w = distance(corners[0], corners[1])
        val d = distance(corners[1], corners[2])
        return RectangleMetrics(
            widthMeters = w,
            depthMeters = d,
            perimeterMeters = 2f * (w + d),
            areaSqMeters = w * d
        )
    }

    fun circleMetrics(center: Point3D, edgePoint: Point3D): CircleMetrics {
        val r = distance(center, edgePoint)
        val area = (PI * r * r).toFloat()
        return CircleMetrics(
            radiusMeters = r,
            diameterMeters = 2f * r,
            circumferenceMeters = (2.0 * PI * r).toFloat(),
            areaSqMeters = area
        )
    }

    /**
     * Samples 3D perimeter points on the circle defined by [center], [edgePoint], and [planeNormal].
     */
    fun sampleCirclePoints3D(
        center: Point3D,
        edgePoint: Point3D,
        planeNormal: Vector3D = Vector3D.UP,
        segments: Int = 48
    ): List<Point3D> {
        val r = distance(center, edgePoint)
        if (r < 1e-5f) return emptyList()

        val nMag = sqrt(
            planeNormal.x * planeNormal.x +
                planeNormal.y * planeNormal.y +
                planeNormal.z * planeNormal.z
        ).coerceAtLeast(1e-5f)
        val nx = planeNormal.x / nMag
        val ny = planeNormal.y / nMag
        val nz = planeNormal.z / nMag

        // Basis vector u in circle plane
        var ux = edgePoint.x - center.x
        var uy = edgePoint.y - center.y
        var uz = edgePoint.z - center.z
        // Project out normal component
        val dotN = ux * nx + uy * ny + uz * nz
        ux -= dotN * nx
        uy -= dotN * ny
        uz -= dotN * nz
        var uMag = sqrt(ux * ux + uy * uy + uz * uz)
        if (uMag < 1e-5f) {
            ux = if (abs(ny) < 0.9f) 0f else 1f
            uy = if (abs(ny) < 0.9f) 1f else 0f
            uz = 0f
            val d2 = ux * nx + uy * ny + uz * nz
            ux -= d2 * nx
            uy -= d2 * ny
            uz -= d2 * nz
            uMag = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-5f)
        }
        ux /= uMag
        uy /= uMag
        uz /= uMag

        // Basis vector v = n x u
        val vx = ny * uz - nz * uy
        val vy = nz * ux - nx * uz
        val vz = nx * uy - ny * ux

        return (0 until segments).map { i ->
            val theta = (2.0 * PI * i.toDouble() / segments.toDouble()).toFloat()
            val c = cos(theta)
            val s = sin(theta)
            Point3D(
                x = center.x + r * (c * ux + s * vx),
                y = center.y + r * (c * uy + s * vy),
                z = center.z + r * (c * uz + s * vz)
            )
        }
    }

    fun boxVolumeMetrics(baseCorners: List<Point3D>, heightMeters: Float): VolumeMetrics {
        val rect = rectangleMetrics(baseCorners)
        val h = abs(heightMeters)
        val vol = rect.areaSqMeters * h
        val surf = 2f * rect.areaSqMeters + rect.perimeterMeters * h
        return VolumeMetrics(
            baseAreaSqMeters = rect.areaSqMeters,
            heightMeters = h,
            volumeCubicMeters = vol,
            surfaceAreaSqMeters = surf
        )
    }

    fun cylinderVolumeMetrics(center: Point3D, edgePoint: Point3D, heightMeters: Float): VolumeMetrics {
        val c = circleMetrics(center, edgePoint)
        val h = abs(heightMeters)
        val vol = c.areaSqMeters * h
        val surf = 2f * c.areaSqMeters + c.circumferenceMeters * h
        return VolumeMetrics(
            baseAreaSqMeters = c.areaSqMeters,
            heightMeters = h,
            volumeCubicMeters = vol,
            surfaceAreaSqMeters = surf
        )
    }

    fun extrudedPolygonVolumeMetrics(baseVertices: List<Point3D>, heightMeters: Float): VolumeMetrics {
        val area = polygonArea3D(baseVertices)
        val perim = totalPathLength(baseVertices, closed = true)
        val h = abs(heightMeters)
        return VolumeMetrics(
            baseAreaSqMeters = area,
            heightMeters = h,
            volumeCubicMeters = area * h,
            surfaceAreaSqMeters = 2f * area + perim * h
        )
    }

    fun roomPlanMetrics(
        floorCorners: List<Point3D>,
        ceilingHeightMeters: Float,
        openings: List<WallOpening>
    ): RoomPlanMetrics {
        val h = abs(ceilingHeightMeters)
        val floorArea = polygonArea3D(floorCorners)
        val perim = totalPathLength(floorCorners, closed = true)
        val walls = if (floorCorners.size >= 2) {
            val wallCount = if (floorCorners.size >= 3) floorCorners.size else floorCorners.size - 1
            (0 until wallCount).map { idx ->
                val a = floorCorners[idx]
                val b = floorCorners[(idx + 1) % floorCorners.size]
                val len = distance(a, b)
                val gross = len * h
                val wallOpenings = openings.filter { it.wallIndex == idx }
                val opArea = wallOpenings.sumOf { (it.widthMeters * it.heightMeters).toDouble() }
                    .toFloat()
                    .coerceAtMost(gross)
                WallSegmentInfo(
                    wallIndex = idx,
                    start = a,
                    end = b,
                    lengthMeters = len,
                    heightMeters = h,
                    grossAreaSqMeters = gross,
                    openingsAreaSqMeters = opArea,
                    netAreaSqMeters = (gross - opArea).coerceAtLeast(0f),
                    openings = wallOpenings
                )
            }
        } else emptyList()

        val grossWall = walls.sumOf { it.grossAreaSqMeters.toDouble() }.toFloat()
        val totalOpenings = walls.sumOf { it.openingsAreaSqMeters.toDouble() }.toFloat()
        val netWall = (grossWall - totalOpenings).coerceAtLeast(0f)

        return RoomPlanMetrics(
            floorAreaSqMeters = floorArea,
            perimeterMeters = perim,
            ceilingHeightMeters = h,
            grossWallAreaSqMeters = grossWall,
            openingsAreaSqMeters = totalOpenings,
            netWallAreaSqMeters = netWall,
            volumeCubicMeters = floorArea * h,
            walls = walls
        )
    }

    /**
     * Intersects the live camera center ray C + s*dir with the gravity-aligned vertical axis
     * passing through [baseAnchor] (P_base + t*(0, 1, 0)) using closest-point skew-line math.
     *
     * Returns the signed vertical displacement `t` in meters (clamped to [-15m, +15m]),
     * or null if the camera ray is parallel to Y or points away from the vertical axis.
     */
    fun extrudeAlongVerticalAxis(
        baseAnchor: Point3D,
        cameraOrigin: Point3D,
        cameraRayDirection: Vector3D
    ): Float? {
        val dirMag = sqrt(
            cameraRayDirection.x * cameraRayDirection.x +
                cameraRayDirection.y * cameraRayDirection.y +
                cameraRayDirection.z * cameraRayDirection.z
        )
        if (dirMag < 1e-5f) return null
        val vx = cameraRayDirection.x / dirMag
        val vy = cameraRayDirection.y / dirMag
        val vz = cameraRayDirection.z / dirMag

        val denom = 1f - vy * vy
        if (denom < 1e-3f) return null // Looking nearly straight up or down

        val w0x = baseAnchor.x - cameraOrigin.x
        val w0y = baseAnchor.y - cameraOrigin.y
        val w0z = baseAnchor.z - cameraOrigin.z

        // u = (0, 1, 0), so b = vy, d = w0y, e = v . w0
        val b = vy
        val d = w0y
        val e = vx * w0x + vy * w0y + vz * w0z

        val t = (b * e - d) / denom
        val s = b * t + e
        if (s <= 0.05f) return null // Intersection is behind camera

        return t.coerceIn(-15f, 15f)
    }

    /**
     * Computes a unit quaternion rotating +Y (0, 1, 0) onto [surfaceNormal] so the 3D reticle
     * lies flush against horizontal floors, vertical walls, and sloped planes.
     */
    fun normalToUpQuaternion(surfaceNormal: Vector3D): QuaternionData {
        val mag = sqrt(
            surfaceNormal.x * surfaceNormal.x +
                surfaceNormal.y * surfaceNormal.y +
                surfaceNormal.z * surfaceNormal.z
        )
        if (mag < 1e-5f) return QuaternionData(0f, 0f, 0f, 1f)

        val nx = surfaceNormal.x / mag
        val ny = surfaceNormal.y / mag
        val nz = surfaceNormal.z / mag

        // Dot with +Y = ny
        if (ny > 0.9999f) {
            return QuaternionData(0f, 0f, 0f, 1f)
        }
        if (ny < -0.9999f) {
            // 180° rotation around X axis
            return QuaternionData(1f, 0f, 0f, 0f)
        }

        // Cross((0, 1, 0), (nx, ny, nz)) = (nz, 0, -nx)
        val cx = nz
        val cy = 0f
        val cz = -nx
        val s = sqrt((1f + ny) * 2f)
        val invS = 1f / s
        return QuaternionData(
            x = cx * invS,
            y = cy * invS,
            z = cz * invS,
            w = s * 0.5f
        )
    }

    fun planeSlopeDegrees(normal: Vector3D): Float {
        val mag = sqrt(normal.x * normal.x + normal.y * normal.y + normal.z * normal.z)
        if (mag < 1e-5f) return 0f
        val cosTheta = abs(normal.y / mag).coerceIn(0f, 1f)
        return Math.toDegrees(acos(cosTheta.toDouble())).toFloat()
    }

    /**
     * Prioritized magnetic snap solver across existing scene items and active drawing points.
     */
    fun solveMagneticSnap(
        candidate: Point3D,
        activePoints: List<Point3D>,
        existingItems: List<SceneItem>,
        allowLoopClose: Boolean = false,
        magneticEnabled: Boolean = true
    ): MagneticSnapResult {
        if (!magneticEnabled) return MagneticSnapResult(candidate, SnapType.NONE)

        // 1. Loop closure snap back to first active point (for Polygons & Room Plans)
        if (allowLoopClose && activePoints.size >= 3) {
            val start = activePoints.first()
            if (distance(candidate, start) <= VERTEX_SNAP_RADIUS_M * 1.25f) {
                return MagneticSnapResult(
                    point = start.copy(id = candidate.id),
                    snapType = SnapType.CLOSE_LOOP,
                    snappedTargetId = start.id
                )
            }
        }

        // 2. Existing scene item vertex snap
        for (item in existingItems) {
            for (v in item.anchorPoints()) {
                if (distance(candidate, v) <= VERTEX_SNAP_RADIUS_M) {
                    return MagneticSnapResult(
                        point = v.copy(id = candidate.id),
                        snapType = SnapType.VERTEX,
                        snappedTargetId = v.id
                    )
                }
            }
        }

        // 3. Existing line/polyline segment midpoint snap
        for (item in existingItems) {
            val pts = item.anchorPoints()
            if (pts.size >= 2) {
                for (i in 0 until pts.size - 1) {
                    val mid = midpoint(pts[i], pts[i + 1])
                    if (distance(candidate, mid) <= MIDPOINT_SNAP_RADIUS_M) {
                        return MagneticSnapResult(
                            point = mid.copy(id = candidate.id),
                            snapType = SnapType.MIDPOINT
                        )
                    }
                }
            }
        }

        // 4. Axis & 90-degree snap relative to previous active point(s)
        val anchor = activePoints.lastOrNull() ?: return MagneticSnapResult(candidate, SnapType.NONE)
        val prevAnchor = if (activePoints.size >= 2) activePoints[activePoints.size - 2] else null

        if (prevAnchor != null) {
            val rightSnapped = snapRightAngleIfClose(candidate, anchor, prevAnchor)
            if (rightSnapped != null) {
                return MagneticSnapResult(rightSnapped, SnapType.RIGHT_ANGLE)
            }
        }

        val horizDist = sqrt(
            (candidate.x - anchor.x) * (candidate.x - anchor.x) +
                (candidate.z - anchor.z) * (candidate.z - anchor.z)
        )
        if (horizDist < AXIS_SNAP_THRESHOLD_M && abs(candidate.y - anchor.y) > AXIS_SNAP_THRESHOLD_M) {
            return MagneticSnapResult(
                point = candidate.copy(x = anchor.x, z = anchor.z),
                snapType = SnapType.VERTICAL
            )
        }

        if (abs(candidate.y - anchor.y) < AXIS_SNAP_THRESHOLD_M) {
            return MagneticSnapResult(
                point = candidate.copy(y = anchor.y),
                snapType = SnapType.HORIZONTAL
            )
        }

        return MagneticSnapResult(candidate, SnapType.NONE)
    }

    private fun snapRightAngleIfClose(
        candidate: Point3D,
        anchor: Point3D,
        prevAnchor: Point3D
    ): Point3D? {
        val refX = anchor.x - prevAnchor.x
        val refY = anchor.y - prevAnchor.y
        val refZ = anchor.z - prevAnchor.z
        val vx = candidate.x - anchor.x
        val vy = candidate.y - anchor.y
        val vz = candidate.z - anchor.z

        val refMag = sqrt(refX * refX + refY * refY + refZ * refZ)
        val vMag = sqrt(vx * vx + vy * vy + vz * vz)
        if (refMag < 1e-4f || vMag < 1e-4f) return null

        val cosAngle = abs((vx * refX + vy * refY + vz * refZ) / (refMag * vMag))
        if (cosAngle > RIGHT_ANGLE_COS_THRESHOLD) return null

        val refLenSq = refMag * refMag
        val proj = (vx * refX + vy * refY + vz * refZ) / refLenSq
        return Point3D(
            x = anchor.x + (vx - proj * refX),
            y = anchor.y + (vy - proj * refY),
            z = anchor.z + (vz - proj * refZ),
            id = candidate.id
        )
    }
}
