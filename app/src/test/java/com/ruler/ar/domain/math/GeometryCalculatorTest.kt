package com.ruler.ar.domain.math

import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SnapMode
import org.junit.Assert.assertEquals
import org.junit.Test

class GeometryCalculatorTest {

    @Test
    fun `distance calculates 3D euclidean distance`() {
        val a = Point3D(0f, 0f, 0f)
        val b = Point3D(3f, 4f, 0f)
        assertEquals(5f, GeometryCalculator.distance(a, b), 1e-4f)
    }

    @Test
    fun `polygonArea3D calculates floor rectangle area`() {
        val points = listOf(
            Point3D(0f, 0f, 0f),
            Point3D(4f, 0f, 0f),
            Point3D(4f, 0f, 3f),
            Point3D(0f, 0f, 3f)
        )
        assertEquals(12f, GeometryCalculator.polygonArea3D(points), 1e-4f)
    }

    @Test
    fun `polygonArea3D calculates vertical wall rectangle area`() {
        val points = listOf(
            Point3D(0f, 0f, 0f),
            Point3D(2.5f, 0f, 0f),
            Point3D(2.5f, 2.0f, 0f),
            Point3D(0f, 2.0f, 0f)
        )
        assertEquals(5.0f, GeometryCalculator.polygonArea3D(points), 1e-4f)
    }

    @Test
    fun `verticalHeight returns absolute Y delta`() {
        val floor = Point3D(1f, -0.5f, 2f)
        val ceiling = Point3D(1.2f, 2.1f, 2.1f)
        assertEquals(2.6f, GeometryCalculator.verticalHeight(floor, ceiling), 1e-4f)
    }

    @Test
    fun `applySnap horizontal locks Y to anchor`() {
        val anchor = Point3D(1f, 0.5f, 1f)
        val candidate = Point3D(2f, 0.7f, 1.5f)
        val result = GeometryCalculator.applySnap(candidate, anchor, null, SnapMode.HORIZONTAL)
        assertEquals(0.5f, result.point.y, 1e-4f)
        assertEquals(SnapMode.HORIZONTAL, result.snappedTo)
    }

    @Test
    fun `applySnap right angle makes segment orthogonal to previous segment`() {
        val prev = Point3D(0f, 0f, 0f)
        val anchor = Point3D(2f, 0f, 0f)
        val candidate = Point3D(2.2f, 0f, 3f)
        val result = GeometryCalculator.applySnap(candidate, anchor, prev, SnapMode.RIGHT_ANGLE)
        val angle = GeometryCalculator.angleDegreesBetween(prev, anchor, result.point)
        assertEquals(90f, angle, 0.1f)
    }

    @Test
    fun `planeSlopeDegrees detects horizontal and vertical planes`() {
        assertEquals(0f, GeometryCalculator.planeSlopeDegrees(0f, 1f, 0f), 1e-3f)
        assertEquals(90f, GeometryCalculator.planeSlopeDegrees(1f, 0f, 0f), 1e-3f)
    }
}
