package com.ruler.ar.domain.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrigCalculatorTest {

    @Test
    fun `groundDistanceFromDepression computes exact 45 degree distance`() {
        val dist = TrigCalculator.groundDistanceFromDepression(
            cameraHeightMeters = 1.5f,
            depressionAngleDegrees = 45f
        )!!
        assertEquals(1.5f, dist, 1e-3f)
    }

    @Test
    fun `groundDistanceFromDepression rejects invalid angle or height`() {
        assertNull(TrigCalculator.groundDistanceFromDepression(1.5f, 0f))
        assertNull(TrigCalculator.groundDistanceFromDepression(-1f, 30f))
    }

    @Test
    fun `heightFromElevation computes wall height above camera`() {
        // 3.0 m away, camera at 1.5 m, top at +45 deg => 1.5 + 3.0 = 4.5 m
        val height = TrigCalculator.heightFromElevation(
            groundDistanceMeters = 3.0f,
            cameraHeightMeters = 1.5f,
            topElevationAngleDegrees = 45f
        )!!
        assertEquals(4.5f, height, 1e-3f)
    }

    @Test
    fun `reference calibration and 2D distance and area`() {
        val mpp = TrigCalculator.metersPerPixelFromReference(
            knownMeters = 0.10f,
            x1 = 0f,
            y1 = 0f,
            x2 = 100f,
            y2 = 0f
        )!!
        assertEquals(0.001f, mpp, 1e-6f)

        val d = TrigCalculator.distance2DMeters(0f, 0f, 300f, 400f, mpp)
        assertEquals(0.5f, d, 1e-4f)

        val rect = listOf(0f to 0f, 200f to 0f, 200f to 100f, 0f to 100f)
        val area = TrigCalculator.polygonArea2DSqMeters(rect, mpp)
        assertEquals(0.02f, area, 1e-5f)
    }
}
