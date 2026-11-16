package com.ruler.ar.domain.math

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.tan

/**
 * Trigonometry and 2D reference-object calibration math for non-ARCore fallback mode.
 */
object TrigCalculator {

    private const val MIN_ANGLE_DEG = 2.0f
    private const val MAX_ANGLE_DEG = 88.0f

    /**
     * Estimates horizontal ground distance from camera to the base of an object/wall,
     * given camera height above the floor and downward depression angle in degrees (> 0).
     */
    fun groundDistanceFromDepression(
        cameraHeightMeters: Float,
        depressionAngleDegrees: Float
    ): Float? {
        if (cameraHeightMeters <= 0f) return null
        val clampedAngle = depressionAngleDegrees.coerceIn(-89f, 89f)
        if (clampedAngle < MIN_ANGLE_DEG || clampedAngle > MAX_ANGLE_DEG) return null
        val rad = Math.toRadians(clampedAngle.toDouble())
        return (cameraHeightMeters / tan(rad)).toFloat()
    }

    /**
     * Estimates vertical object/wall height given horizontal distance to its base,
     * camera height above the floor, and elevation angle to the top in degrees
     * (positive = aiming above horizontal, negative = aiming below horizontal).
     */
    fun heightFromElevation(
        groundDistanceMeters: Float,
        cameraHeightMeters: Float,
        topElevationAngleDegrees: Float
    ): Float? {
        if (groundDistanceMeters <= 0f || cameraHeightMeters < 0f) return null
        val clamped = topElevationAngleDegrees.coerceIn(-88f, 88f)
        val rad = Math.toRadians(clamped.toDouble())
        return (cameraHeightMeters + groundDistanceMeters * tan(rad)).coerceAtLeast(0.0).toFloat()
    }

    /**
     * Computes meters-per-pixel scale from a known-size reference object spanning two screen points.
     */
    fun metersPerPixelFromReference(
        knownMeters: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float
    ): Float? {
        if (knownMeters <= 0f) return null
        val pxDist = hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()).toFloat()
        if (pxDist < 10f) return null
        return knownMeters / pxDist
    }

    /**
     * Converts a 2D pixel distance to meters using a calibrated metersPerPixel scale.
     */
    fun distance2DMeters(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        metersPerPixel: Float
    ): Float {
        if (metersPerPixel <= 0f) return 0f
        val px = hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()).toFloat()
        return px * metersPerPixel
    }

    /**
     * Computes 2D polygon area in square meters using the Shoelace formula and calibrated scale.
     */
    fun polygonArea2DSqMeters(
        points: List<Pair<Float, Float>>,
        metersPerPixel: Float
    ): Float {
        if (points.size < 3 || metersPerPixel <= 0f) return 0f
        var sum = 0.0
        val n = points.size
        for (i in 0 until n) {
            val (x1, y1) = points[i]
            val (x2, y2) = points[(i + 1) % n]
            sum += (x1.toDouble() * y2.toDouble()) - (x2.toDouble() * y1.toDouble())
        }
        val pxArea = abs(sum) * 0.5
        return (pxArea * metersPerPixel * metersPerPixel).toFloat()
    }
}
