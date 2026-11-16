package com.ruler.ar.domain.format

import com.ruler.ar.domain.model.UnitSystem
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Formats distances (in meters) and areas (in square meters) into Metric or Imperial strings.
 */
object UnitFormatter {

    private const val METERS_TO_FEET = 3.2808399f
    private const val METERS_TO_INCHES = 39.3700787f
    private const val SQ_METERS_TO_SQ_FEET = 10.7639104f

    fun formatLength(meters: Float, unitSystem: UnitSystem): String {
        val safeMeters = meters.coerceAtLeast(0f)
        return when (unitSystem) {
            UnitSystem.METRIC -> formatMetricLength(safeMeters)
            UnitSystem.IMPERIAL -> formatImperialLength(safeMeters)
        }
    }

    fun formatArea(sqMeters: Float, unitSystem: UnitSystem): String {
        val safeArea = sqMeters.coerceAtLeast(0f)
        return when (unitSystem) {
            UnitSystem.METRIC -> String.format(Locale.US, "%.2f m²", safeArea)
            UnitSystem.IMPERIAL -> {
                val sqFeet = safeArea * SQ_METERS_TO_SQ_FEET
                String.format(Locale.US, "%.2f ft²", sqFeet)
            }
        }
    }

    private fun formatMetricLength(meters: Float): String {
        return when {
            meters < 0.10f -> String.format(Locale.US, "%.0f mm", meters * 1000f)
            meters < 1.0f -> String.format(Locale.US, "%.1f cm", meters * 100f)
            else -> String.format(Locale.US, "%.2f m", meters)
        }
    }

    private fun formatImperialLength(meters: Float): String {
        val totalInches = meters * METERS_TO_INCHES
        val sixteenthsTotal = (totalInches * 16f).roundToInt()
        val wholeInchesTotal = sixteenthsTotal / 16
        val remSixteenths = sixteenthsTotal % 16

        val feet = wholeInchesTotal / 12
        val inches = wholeInchesTotal % 12

        val fractionStr = simplifySixteenths(remSixteenths)
        return if (feet > 0) {
            if (fractionStr.isEmpty()) {
                "${feet}' ${inches}\""
            } else {
                "${feet}' ${inches} ${fractionStr}\""
            }
        } else {
            if (fractionStr.isEmpty()) {
                "${inches}\""
            } else if (inches == 0) {
                "${fractionStr}\""
            } else {
                "${inches} ${fractionStr}\""
            }
        }
    }

    private fun simplifySixteenths(sixteenths: Int): String {
        if (sixteenths <= 0) return ""
        val gcd = gcd(sixteenths, 16)
        return "${sixteenths / gcd}/${16 / gcd}"
    }

    private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    fun metersToFeet(meters: Float): Float = meters * METERS_TO_FEET
}
