package com.ruler.ar.domain.math

import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SnapMode
import com.ruler.ar.domain.model.SnapResult
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Pure 3D geometry utilities for ARCore world-space measurements (meters, Y-up).
 */
object GeometryCalculator {

    private const val AXIS_SNAP_THRESHOLD_METERS = 0.04f
    private const val ANGLE_SNAP_COS_THRESHOLD = 0.087f // ~5 degrees around 90°

    fun distance(a: Point3D, b: Point3D): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dz = b.z - a.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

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

    /**
     * Vertical height difference between two 3D points along the gravity-aligned Y axis.
     */
    fun verticalHeight(a: Point3D, b: Point3D): Float = abs(b.y - a.y)

    /**
     * Computes the area of an arbitrary 3D planar polygon using Newell's method.
     * Works for floors (XZ), walls (XY/YZ), and tilted planes.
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
     * Computes axis-aligned rectangle width and height from 2 opposite corners
     * (horizontal XZ span vs vertical Y span, or 2D dominant axes if flat on floor).
     */
    fun rectangleDimensions(a: Point3D, b: Point3D): Pair<Float, Float> {
        val dx = abs(b.x - a.x)
        val dy = abs(b.y - a.y)
        val dz = abs(b.z - a.z)
        val horizontalSpan = sqrt(dx * dx + dz * dz)
        return if (dy > 0.05f) {
            // Vertical surface (e.g., wall / picture frame): width = horizontal span, height = dy
            horizontalSpan to dy
        } else {
            // Horizontal surface (e.g., table / rug): width = dx, height = dz
            maxOf(dx, dz) to minOf(dx, dz)
        }
    }

    /**
     * Computes angle in degrees between two vectors (0..180).
     */
    fun angleDegreesBetween(a: Point3D, vertex: Point3D, b: Point3D): Float {
        val v1x = a.x - vertex.x
        val v1y = a.y - vertex.y
        val v1z = a.z - vertex.z
        val v2x = b.x - vertex.x
        val v2y = b.y - vertex.y
        val v2z = b.z - vertex.z

        val mag1 = sqrt(v1x * v1x + v1y * v1y + v1z * v1z)
        val mag2 = sqrt(v2x * v2x + v2y * v2y + v2z * v2z)
        if (mag1 < 1e-5f || mag2 < 1e-5f) return 0f

        val dot = (v1x * v2x + v1y * v2y + v1z * v2z) / (mag1 * mag2)
        val clamped = dot.coerceIn(-1f, 1f)
        return Math.toDegrees(acos(clamped).toDouble()).toFloat()
    }

    /**
     * Calculates the tilt angle (in degrees) of an AR plane normal relative to world up (0, 1, 0).
     * 0° means perfectly horizontal (level); 90° means perfectly vertical (plumb).
     */
    fun planeSlopeDegrees(normalX: Float, normalY: Float, normalZ: Float): Float {
        val mag = sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ)
        if (mag < 1e-5f) return 0f
        val cosTheta = abs(normalY / mag).coerceIn(0f, 1f)
        return Math.toDegrees(acos(cosTheta).toDouble()).toFloat()
    }

    /**
     * Applies smart snapping to a candidate 3D point relative to the previous anchor(s).
     */
    fun applySnap(
        candidate: Point3D,
        anchor: Point3D?,
        prevAnchor: Point3D?,
        mode: SnapMode
    ): SnapResult {
        if (anchor == null || mode == SnapMode.NONE) {
            return SnapResult(candidate, SnapMode.NONE)
        }

        return when (mode) {
            SnapMode.HORIZONTAL -> {
                SnapResult(
                    point = candidate.copy(y = anchor.y),
                    snappedTo = SnapMode.HORIZONTAL
                )
            }
            SnapMode.VERTICAL -> {
                SnapResult(
                    point = candidate.copy(x = anchor.x, z = anchor.z),
                    snappedTo = SnapMode.VERTICAL
                )
            }
            SnapMode.RIGHT_ANGLE -> {
                val snapped = snapRightAngle(candidate, anchor, prevAnchor)
                SnapResult(snapped, SnapMode.RIGHT_ANGLE)
            }
            SnapMode.EDGE_CORNER -> {
                when {
                    abs(candidate.y - anchor.y) < AXIS_SNAP_THRESHOLD_METERS ->
                        SnapResult(candidate.copy(y = anchor.y), SnapMode.HORIZONTAL)
                    sqrt(
                        (candidate.x - anchor.x) * (candidate.x - anchor.x) +
                            (candidate.z - anchor.z) * (candidate.z - anchor.z)
                    ) < AXIS_SNAP_THRESHOLD_METERS ->
                        SnapResult(candidate.copy(x = anchor.x, z = anchor.z), SnapMode.VERTICAL)
                    prevAnchor != null -> {
                        val rightAngled = snapRightAngleIfClose(candidate, anchor, prevAnchor)
                        if (rightAngled != null) {
                            SnapResult(rightAngled, SnapMode.RIGHT_ANGLE)
                        } else {
                            SnapResult(candidate, SnapMode.NONE)
                        }
                    }
                    else -> SnapResult(candidate, SnapMode.NONE)
                }
            }
            SnapMode.NONE -> SnapResult(candidate, SnapMode.NONE)
        }
    }

    private fun snapRightAngle(
        candidate: Point3D,
        anchor: Point3D,
        prevAnchor: Point3D?
    ): Point3D {
        if (prevAnchor == null) {
            return candidate.copy(y = anchor.y)
        }
        val refX = anchor.x - prevAnchor.x
        val refY = anchor.y - prevAnchor.y
        val refZ = anchor.z - prevAnchor.z
        val refLenSq = refX * refX + refY * refY + refZ * refZ
        if (refLenSq < 1e-6f) return candidate

        val vx = candidate.x - anchor.x
        val vy = candidate.y - anchor.y
        val vz = candidate.z - anchor.z
        val proj = (vx * refX + vy * refY + vz * refZ) / refLenSq
        return Point3D(
            x = anchor.x + (vx - proj * refX),
            y = anchor.y + (vy - proj * refY),
            z = anchor.z + (vz - proj * refZ),
            id = candidate.id
        )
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
        if (refMag < 1e-5f || vMag < 1e-5f) return null

        val cos = abs((vx * refX + vy * refY + vz * refZ) / (refMag * vMag))
        return if (cos <= ANGLE_SNAP_COS_THRESHOLD) {
            snapRightAngle(candidate, anchor, prevAnchor)
        } else {
            null
        }
    }
}
