package com.ruler.ar.domain.math

import com.ruler.ar.domain.model.NormalizedPoint2D
import com.ruler.ar.domain.model.Point3D
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot

/**
 * Pure calibration and geometry math for the On-Screen 2D Physical Ruler and Photo Ruler.
 */
object ScreenRulerCalculator {

    const val ISO_ID1_CARD_WIDTH_MM = 85.60f
    const val ISO_ID1_CARD_HEIGHT_MM = 53.98f
    const val MM_PER_INCH = 25.4f

    fun pixelsPerMillimeter(rawDpi: Float, scaleFactor: Float = 1.0f): Float {
        val safeDpi = rawDpi.coerceIn(80f, 1000f)
        val safeScale = scaleFactor.coerceIn(0.5f, 2.0f)
        return (safeDpi / MM_PER_INCH) * safeScale
    }

    fun pixelsPerInch(rawDpi: Float, scaleFactor: Float = 1.0f): Float {
        val safeDpi = rawDpi.coerceIn(80f, 1000f)
        val safeScale = scaleFactor.coerceIn(0.5f, 2.0f)
        return safeDpi * safeScale
    }

    fun pixelsToMeters(pixels: Float, rawDpi: Float, scaleFactor: Float = 1.0f): Float {
        val pxPerMm = pixelsPerMillimeter(rawDpi, scaleFactor)
        if (pxPerMm <= 0f) return 0f
        return (abs(pixels) / pxPerMm) / 1000f
    }

    /**
     * Computes updated [scaleFactor] when the user aligns an on-screen bar of [measuredPixels]
     * against a real object of [knownMillimeters] (e.g. a standard 85.60 mm credit card).
     */
    fun computeCalibrationScaleFactor(
        measuredPixels: Float,
        rawDpi: Float,
        knownMillimeters: Float = ISO_ID1_CARD_WIDTH_MM
    ): Float {
        if (measuredPixels < 20f || knownMillimeters <= 0f) return 1.0f
        val basePxPerMm = rawDpi.coerceIn(80f, 1000f) / MM_PER_INCH
        val expectedPixelsAtScaleOne = knownMillimeters * basePxPerMm
        return (measuredPixels / expectedPixelsAtScaleOne).coerceIn(0.65f, 1.50f)
    }
}

enum class ReferenceObjectPreset(val label: String, val meters: Float) {
    CREDIT_CARD_LONG("Credit Card Width (85.6 mm)", 0.0856f),
    CREDIT_CARD_SHORT("Credit Card Height (54.0 mm)", 0.05398f),
    A4_LONG("A4 Long Side (297 mm)", 0.297f),
    A4_SHORT("A4 Short Side (210 mm)", 0.210f),
    US_LETTER_LONG("US Letter Height (11 in)", 0.2794f),
    US_DOLLAR_BILL("US Bill Width (156 mm)", 0.156f),
    DOOR_STANDARD("Standard Door Width (0.80 m)", 0.80f),
    ONE_METER("1 Meter Stick (1.00 m)", 1.00f),
    CUSTOM("Custom Length", 0.10f)
}

/**
 * Converts normalized [0..1] image coordinates combined with an image aspect ratio
 * and a 2-point reference bar into real-world metric [Point3D] coordinates (z = 0).
 */
object PhotoScaleCalculator {

    /**
     * Computes meters per normalized horizontal image-width unit (`u` in [0..1]).
     * Aspect ratio is `imageWidth / imageHeight` so vertical distances scale isotropically.
     */
    fun metersPerNormalizedWidth(
        refStart: NormalizedPoint2D,
        refEnd: NormalizedPoint2D,
        imageAspectRatio: Float,
        knownReferenceMeters: Float
    ): Float? {
        if (knownReferenceMeters <= 0f || imageAspectRatio <= 0f) return null
        val du = refEnd.u - refStart.u
        val dvScaled = (refEnd.v - refStart.v) / imageAspectRatio
        val normDist = hypot(du.toDouble(), dvScaled.toDouble()).toFloat()
        if (normDist < 0.01f) return null
        return knownReferenceMeters / normDist
    }

    fun toMetricPoint3D(
        pt: NormalizedPoint2D,
        imageAspectRatio: Float,
        metersPerNormWidth: Float
    ): Point3D {
        val safeAspect = imageAspectRatio.coerceAtLeast(0.05f)
        return Point3D(
            x = pt.u * metersPerNormWidth,
            y = (pt.v / safeAspect) * metersPerNormWidth,
            z = 0f,
            id = pt.id
        )
    }

    fun angle2DDegrees(a: NormalizedPoint2D, vertex: NormalizedPoint2D, b: NormalizedPoint2D, imageAspectRatio: Float): Float {
        val safeAspect = imageAspectRatio.coerceAtLeast(0.05f)
        val v1x = a.u - vertex.u
        val v1y = (a.v - vertex.v) / safeAspect
        val v2x = b.u - vertex.u
        val v2y = (b.v - vertex.v) / safeAspect
        val m1 = hypot(v1x.toDouble(), v1y.toDouble())
        val m2 = hypot(v2x.toDouble(), v2y.toDouble())
        if (m1 < 1e-6 || m2 < 1e-6) return 0f
        val cos = ((v1x * v2x + v1y * v2y) / (m1 * m2)).coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(cos)).toFloat()
    }
}
