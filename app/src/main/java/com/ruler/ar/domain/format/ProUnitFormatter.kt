package com.ruler.ar.domain.format

import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.InchFractionPrecision
import com.ruler.ar.domain.model.LengthUnit
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.domain.model.VolumeUnit
import java.util.Locale
import kotlin.math.roundToInt

data class TickSpacingSpec(
    val majorStepMeters: Float,
    val minorStepMeters: Float
)

/**
 * High-precision formatter for linear dimensions, areas, 3D volumes, angles, and tape tick spacings.
 */
object ProUnitFormatter {

    private const val METERS_TO_INCHES = 39.3700787f
    private const val METERS_TO_FEET = 3.2808399f
    private const val METERS_TO_YARDS = 1.0936133f

    private const val SQ_METERS_TO_SQ_INCHES = 1550.0031f
    private const val SQ_METERS_TO_SQ_FEET = 10.7639104f
    private const val SQ_METERS_TO_SQ_YARDS = 1.1959900f

    private const val CUBIC_METERS_TO_LITERS = 1000.0f
    private const val CUBIC_METERS_TO_CUBIC_FEET = 35.314667f
    private const val CUBIC_METERS_TO_CUBIC_YARDS = 1.3079506f

    fun formatLength(
        meters: Float,
        unit: LengthUnit,
        inchPrecision: InchFractionPrecision = InchFractionPrecision.SIXTEENTH
    ): String {
        val m = meters.coerceAtLeast(0f)
        return when (unit) {
            LengthUnit.MM -> "${fmtDecimal(m * 1000f, 0)} mm"
            LengthUnit.CM -> {
                val cm = m * 100f
                if (cm < 10f) "${fmtDecimal(cm, 2)} cm"
                else "${fmtDecimal(cm, 1)} cm"
            }
            LengthUnit.M -> "${fmtDecimal(m, 2)} m"
            LengthUnit.AUTO_METRIC -> when {
                m < 0.10f -> "${fmtDecimal(m * 1000f, 0)} mm"
                m < 1.00f -> "${fmtDecimal(m * 100f, 1)} cm"
                else -> "${fmtDecimal(m, 2)} m"
            }
            LengthUnit.INCH -> formatInchesOnly(m * METERS_TO_INCHES, inchPrecision)
            LengthUnit.FEET_INCHES -> formatFeetAndInches(m * METERS_TO_INCHES, inchPrecision)
            LengthUnit.FEET_DECIMAL -> "${fmtDecimal(m * METERS_TO_FEET, 2)} ft"
            LengthUnit.YARD -> "${fmtDecimal(m * METERS_TO_YARDS, 2)} yd"
        }
    }

    fun formatLength(meters: Float, settings: UserSettings): String =
        formatLength(meters, settings.lengthUnit, settings.inchPrecision)

    fun formatArea(sqMeters: Float, unit: LengthUnit): String {
        val a = sqMeters.coerceAtLeast(0f)
        return when (unit) {
            LengthUnit.MM -> String.format(Locale.US, "%.0f mm²", a * 1_000_000f)
            LengthUnit.CM -> {
                if (a >= 1.0f) String.format(Locale.US, "%.2f m²", a)
                else String.format(Locale.US, "%.1f cm²", a * 10_000f)
            }
            LengthUnit.M, LengthUnit.AUTO_METRIC -> String.format(Locale.US, "%.2f m²", a)
            LengthUnit.INCH -> {
                val sqIn = a * SQ_METERS_TO_SQ_INCHES
                if (sqIn >= 288f) String.format(Locale.US, "%.2f ft²", a * SQ_METERS_TO_SQ_FEET)
                else String.format(Locale.US, "%.1f in²", sqIn)
            }
            LengthUnit.FEET_INCHES, LengthUnit.FEET_DECIMAL ->
                String.format(Locale.US, "%.2f ft²", a * SQ_METERS_TO_SQ_FEET)
            LengthUnit.YARD ->
                String.format(Locale.US, "%.2f yd²", a * SQ_METERS_TO_SQ_YARDS)
        }
    }

    fun formatVolume(cubicMeters: Float, volumeUnit: VolumeUnit): String {
        val v = cubicMeters.coerceAtLeast(0f)
        return when (volumeUnit) {
            VolumeUnit.CUBIC_METER -> {
                if (v < 0.01f) String.format(Locale.US, "%.0f cm³", v * 1_000_000f)
                else String.format(Locale.US, "%.3f m³", v)
            }
            VolumeUnit.LITER -> String.format(Locale.US, "%.1f L", v * CUBIC_METERS_TO_LITERS)
            VolumeUnit.CUBIC_FOOT -> String.format(Locale.US, "%.2f ft³", v * CUBIC_METERS_TO_CUBIC_FEET)
            VolumeUnit.CUBIC_YARD -> String.format(Locale.US, "%.2f yd³", v * CUBIC_METERS_TO_CUBIC_YARDS)
        }
    }

    fun formatAngle(degrees: Float): String =
        String.format(Locale.US, "%.1f°", degrees)

    /**
     * Returns major and minor physical tick intervals in meters for rendering tape markings
     * along a segment of length [segmentLengthMeters].
     */
    fun tickSpacingForSegment(segmentLengthMeters: Float, unit: LengthUnit): TickSpacingSpec {
        return if (unit.isMetric) {
            when {
                segmentLengthMeters <= 0.60f -> TickSpacingSpec(majorStepMeters = 0.10f, minorStepMeters = 0.01f)
                segmentLengthMeters <= 3.00f -> TickSpacingSpec(majorStepMeters = 0.10f, minorStepMeters = 0.05f)
                else -> TickSpacingSpec(majorStepMeters = 0.50f, minorStepMeters = 0.10f)
            }
        } else {
            val inchM = 0.0254f
            val footM = 0.3048f
            when {
                segmentLengthMeters <= 0.75f -> TickSpacingSpec(majorStepMeters = inchM * 6f, minorStepMeters = inchM)
                segmentLengthMeters <= 3.50f -> TickSpacingSpec(majorStepMeters = footM, minorStepMeters = inchM * 3f)
                else -> TickSpacingSpec(majorStepMeters = footM, minorStepMeters = footM * 0.5f)
            }
        }
    }

    /**
     * Generates a concise one-line headline summary for any [SceneItem].
     */
    fun summarizeItem(item: SceneItem, settings: UserSettings): String {
        return when (item) {
            is SceneItem.Line -> formatLength(SpatialGeometryEngine.distance(item.start, item.end), settings)
            is SceneItem.Polyline -> {
                val total = SpatialGeometryEngine.totalPathLength(item.points, closed = false)
                "${formatLength(total, settings)} (${(item.points.size - 1).coerceAtLeast(0)} segs)"
            }
            is SceneItem.RangefinderPin ->
                formatLength(SpatialGeometryEngine.distance(item.cameraOrigin, item.targetPoint), settings)
            is SceneItem.Height ->
                "H: ${formatLength(SpatialGeometryEngine.verticalHeight(item.basePoint, item.topPoint), settings)}"
            is SceneItem.Angle ->
                formatAngle(SpatialGeometryEngine.angleDegrees(item.armA, item.vertex, item.armB))
            is SceneItem.Rectangle -> {
                val m = SpatialGeometryEngine.rectangleMetrics(item.corners)
                "${formatLength(m.widthMeters, settings)} × ${formatLength(m.depthMeters, settings)} (${formatArea(m.areaSqMeters, settings.lengthUnit)})"
            }
            is SceneItem.Circle -> {
                val c = SpatialGeometryEngine.circleMetrics(item.center, item.edgePoint)
                "Ø ${formatLength(c.diameterMeters, settings)} • ${formatArea(c.areaSqMeters, settings.lengthUnit)}"
            }
            is SceneItem.PolygonArea -> {
                val area = SpatialGeometryEngine.polygonArea3D(item.vertices)
                val perim = SpatialGeometryEngine.totalPathLength(item.vertices, closed = true)
                "${formatArea(area, settings.lengthUnit)} • Perim ${formatLength(perim, settings)}"
            }
            is SceneItem.BoxVolume -> {
                val rect = SpatialGeometryEngine.rectangleMetrics(item.baseCorners)
                val vol = SpatialGeometryEngine.boxVolumeMetrics(item.baseCorners, item.heightMeters)
                "${formatLength(rect.widthMeters, settings)} × ${formatLength(rect.depthMeters, settings)} × ${formatLength(vol.heightMeters, settings)} (${formatVolume(vol.volumeCubicMeters, settings.volumeUnit)})"
            }
            is SceneItem.CylinderVolume -> {
                val c = SpatialGeometryEngine.circleMetrics(item.center, item.edgePoint)
                val vol = SpatialGeometryEngine.cylinderVolumeMetrics(item.center, item.edgePoint, item.heightMeters)
                "Ø ${formatLength(c.diameterMeters, settings)} × H ${formatLength(vol.heightMeters, settings)} (${formatVolume(vol.volumeCubicMeters, settings.volumeUnit)})"
            }
            is SceneItem.ExtrudedPolygonVolume -> {
                val vol = SpatialGeometryEngine.extrudedPolygonVolumeMetrics(item.baseVertices, item.heightMeters)
                "${formatVolume(vol.volumeCubicMeters, settings.volumeUnit)} (H ${formatLength(vol.heightMeters, settings)})"
            }
            is SceneItem.RoomPlan -> {
                val rm = SpatialGeometryEngine.roomPlanMetrics(item.floorCorners, item.ceilingHeightMeters, item.openings)
                "Floor ${formatArea(rm.floorAreaSqMeters, settings.lengthUnit)} • Net Walls ${formatArea(rm.netWallAreaSqMeters, settings.lengthUnit)}"
            }
        }
    }

    private fun formatInchesOnly(totalInches: Float, precision: InchFractionPrecision): String {
        if (precision == InchFractionPrecision.DECIMAL || precision.denominator <= 0) {
            return String.format(Locale.US, "%.2f in", totalInches)
        }
        val denom = precision.denominator
        val totalParts = (totalInches * denom).roundToInt()
        val whole = totalParts / denom
        val rem = totalParts % denom
        val frac = reduceFraction(rem, denom)
        return when {
            frac.isEmpty() -> "$whole\""
            whole == 0 -> "$frac\""
            else -> "$whole $frac\""
        }
    }

    private fun formatFeetAndInches(totalInches: Float, precision: InchFractionPrecision): String {
        if (precision == InchFractionPrecision.DECIMAL || precision.denominator <= 0) {
            val feet = (totalInches / 12f).toInt()
            val remIn = totalInches - feet * 12f
            return if (feet > 0) String.format(Locale.US, "%d' %.1f\"", feet, remIn)
            else String.format(Locale.US, "%.2f\"", remIn)
        }
        val denom = precision.denominator
        val totalParts = (totalInches * denom).roundToInt()
        val wholeInchesTotal = totalParts / denom
        val rem = totalParts % denom

        val feet = wholeInchesTotal / 12
        val inches = wholeInchesTotal % 12
        val frac = reduceFraction(rem, denom)

        return if (feet > 0) {
            if (frac.isEmpty()) "$feet' $inches\"" else "$feet' $inches $frac\""
        } else {
            when {
                frac.isEmpty() -> "$inches\""
                inches == 0 -> "$frac\""
                else -> "$inches $frac\""
            }
        }
    }

    private fun reduceFraction(numerator: Int, denominator: Int): String {
        if (numerator <= 0 || denominator <= 0) return ""
        val g = gcd(numerator, denominator)
        return "${numerator / g}/${denominator / g}"
    }

    private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    private fun fmtDecimal(value: Float, decimals: Int): String {
        if (value.isNaN() || value.isInfinite()) return "0"
        return java.math.BigDecimal(value.toString())
            .setScale(decimals, java.math.RoundingMode.HALF_UP)
            .toPlainString()
    }
}
