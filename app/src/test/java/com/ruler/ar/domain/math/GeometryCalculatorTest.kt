package com.ruler.ar.domain.math

import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SnapMode
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.sqrt

class GeometryCalculatorTest {

    @Test
    fun `distance calculates 3D euclidean distance`() {
        val a = Point3D(0f, 0f, 0f)
        val b = Point3D(3f, 4f, 0f)
        assertEquals(5f, GeometryCalculator.distance(a, b), 1e-4f)
    }

    @Test
    fun `totalPathLength handles empty and single point edge cases`() {
        assertEquals(0f, GeometryCalculator.totalPathLength(emptyList()), 1e-4f)
        assertEquals(0f, GeometryCalculator.totalPathLength(emptyList(), closed = true), 1e-4f)

        val single = listOf(Point3D(1f, 2f, 3f))
        assertEquals(0f, GeometryCalculator.totalPathLength(single), 1e-4f)
        assertEquals(0f, GeometryCalculator.totalPathLength(single, closed = true), 1e-4f)
    }

    @Test
    fun `totalPathLength sums open and closed paths`() {
        val twoPoints = listOf(Point3D(0f, 0f, 0f), Point3D(3f, 4f, 0f))
        assertEquals(5f, GeometryCalculator.totalPathLength(twoPoints, closed = false), 1e-4f)
        assertEquals(5f, GeometryCalculator.totalPathLength(twoPoints, closed = true), 1e-4f)

        val triangle = listOf(
            Point3D(0f, 0f, 0f),
            Point3D(3f, 0f, 0f),
            Point3D(3f, 0f, 4f)
        )
        assertEquals(7f, GeometryCalculator.totalPathLength(triangle, closed = false), 1e-4f)
        assertEquals(12f, GeometryCalculator.totalPathLength(triangle, closed = true), 1e-4f)
    }

    @Test
    fun `polygonArea3D returns zero for fewer than three points`() {
        assertEquals(0f, GeometryCalculator.polygonArea3D(emptyList()), 1e-4f)
        assertEquals(0f, GeometryCalculator.polygonArea3D(listOf(Point3D(0f, 0f, 0f))), 1e-4f)
        assertEquals(
            0f,
            GeometryCalculator.polygonArea3D(
                listOf(Point3D(0f, 0f, 0f), Point3D(1f, 0f, 0f))
            ),
            1e-4f
        )
    }

    @Test
    fun `polygonArea3D returns zero for collinear points`() {
        val collinear = listOf(
            Point3D(0f, 0f, 0f),
            Point3D(1f, 2f, 3f),
            Point3D(2f, 4f, 6f),
            Point3D(3f, 6f, 9f)
        )
        assertEquals(0f, GeometryCalculator.polygonArea3D(collinear), 1e-4f)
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
    fun `polygonArea3D calculates tilted 45 degree ramp area`() {
        // 3m wide x 4m long rectangle tilted at 45 degrees (dy = dz = 4 / sqrt(2))
        val rampOffset = 4f / sqrt(2f)
        val points = listOf(
            Point3D(0f, 0f, 0f),
            Point3D(3f, 0f, 0f),
            Point3D(3f, rampOffset, rampOffset),
            Point3D(0f, rampOffset, rampOffset)
        )
        assertEquals(12f, GeometryCalculator.polygonArea3D(points), 1e-3f)
    }

    @Test
    fun `verticalHeight returns absolute Y delta`() {
        val floor = Point3D(1f, -0.5f, 2f)
        val ceiling = Point3D(1.2f, 2.1f, 2.1f)
        assertEquals(2.6f, GeometryCalculator.verticalHeight(floor, ceiling), 1e-4f)
    }

    @Test
    fun `rectangleDimensions handles horizontal floor or table surface`() {
        val a = Point3D(0f, 0f, 0f)
        val b = Point3D(1.2f, 0.02f, 2.5f)
        val (width, height) = GeometryCalculator.rectangleDimensions(a, b)
        assertEquals(2.5f, width, 1e-4f)
        assertEquals(1.2f, height, 1e-4f)
    }

    @Test
    fun `rectangleDimensions handles vertical wall or picture frame surface`() {
        val a = Point3D(0f, 0f, 0f)
        val b = Point3D(3f, 2f, 4f)
        val (width, height) = GeometryCalculator.rectangleDimensions(a, b)
        assertEquals(5f, width, 1e-4f)
        assertEquals(2f, height, 1e-4f)
    }

    @Test
    fun `angleDegreesBetween calculates 0 90 180 and degenerate zero vectors`() {
        val vertex = Point3D(0f, 0f, 0f)
        assertEquals(
            0f,
            GeometryCalculator.angleDegreesBetween(
                Point3D(2f, 0f, 0f),
                vertex,
                Point3D(5f, 0f, 0f)
            ),
            1e-3f
        )
        assertEquals(
            90f,
            GeometryCalculator.angleDegreesBetween(
                Point3D(1f, 0f, 0f),
                vertex,
                Point3D(0f, 1f, 0f)
            ),
            1e-3f
        )
        assertEquals(
            180f,
            GeometryCalculator.angleDegreesBetween(
                Point3D(-1f, 0f, 0f),
                vertex,
                Point3D(1f, 0f, 0f)
            ),
            1e-3f
        )
        assertEquals(
            0f,
            GeometryCalculator.angleDegreesBetween(
                vertex,
                vertex,
                Point3D(1f, 0f, 0f)
            ),
            1e-3f
        )
        assertEquals(
            0f,
            GeometryCalculator.angleDegreesBetween(
                Point3D(1f, 0f, 0f),
                vertex,
                vertex
            ),
            1e-3f
        )
    }

    @Test
    fun `planeSlopeDegrees detects level sloped plumb and zero vector`() {
        assertEquals(0f, GeometryCalculator.planeSlopeDegrees(0f, 1f, 0f), 1e-3f)
        assertEquals(0f, GeometryCalculator.planeSlopeDegrees(0f, -1f, 0f), 1e-3f)
        assertEquals(45f, GeometryCalculator.planeSlopeDegrees(1f, 1f, 0f), 1e-2f)
        assertEquals(90f, GeometryCalculator.planeSlopeDegrees(1f, 0f, 0f), 1e-3f)
        assertEquals(90f, GeometryCalculator.planeSlopeDegrees(0f, 0f, -1f), 1e-3f)
        assertEquals(0f, GeometryCalculator.planeSlopeDegrees(0f, 0f, 0f), 1e-3f)
    }

    @Test
    fun `applySnap none or null anchor returns candidate unchanged`() {
        val candidate = Point3D(2f, 3f, 4f, id = "c1")
        val anchor = Point3D(1f, 1f, 1f)

        val noneResult = GeometryCalculator.applySnap(candidate, anchor, null, SnapMode.NONE)
        assertEquals(candidate, noneResult.point)
        assertEquals(SnapMode.NONE, noneResult.snappedTo)

        val nullAnchorResult = GeometryCalculator.applySnap(candidate, null, null, SnapMode.HORIZONTAL)
        assertEquals(candidate, nullAnchorResult.point)
        assertEquals(SnapMode.NONE, nullAnchorResult.snappedTo)
    }

    @Test
    fun `applySnap horizontal locks Y to anchor`() {
        val anchor = Point3D(1f, 0.5f, 1f)
        val candidate = Point3D(2f, 0.7f, 1.5f)
        val result = GeometryCalculator.applySnap(candidate, anchor, null, SnapMode.HORIZONTAL)
        assertEquals(2f, result.point.x, 1e-4f)
        assertEquals(0.5f, result.point.y, 1e-4f)
        assertEquals(1.5f, result.point.z, 1e-4f)
        assertEquals(SnapMode.HORIZONTAL, result.snappedTo)
    }

    @Test
    fun `applySnap vertical locks X and Z to anchor`() {
        val anchor = Point3D(1f, 0.5f, 2f)
        val candidate = Point3D(1.3f, 2.2f, 2.4f)
        val result = GeometryCalculator.applySnap(candidate, anchor, null, SnapMode.VERTICAL)
        assertEquals(1f, result.point.x, 1e-4f)
        assertEquals(2.2f, result.point.y, 1e-4f)
        assertEquals(2f, result.point.z, 1e-4f)
        assertEquals(SnapMode.VERTICAL, result.snappedTo)
    }

    @Test
    fun `applySnap right angle makes segment orthogonal to previous segment`() {
        val prev = Point3D(0f, 0f, 0f)
        val anchor = Point3D(2f, 0f, 0f)
        val candidate = Point3D(2.2f, 0f, 3f)
        val result = GeometryCalculator.applySnap(candidate, anchor, prev, SnapMode.RIGHT_ANGLE)
        val angle = GeometryCalculator.angleDegreesBetween(prev, anchor, result.point)
        assertEquals(90f, angle, 0.1f)
        assertEquals(SnapMode.RIGHT_ANGLE, result.snappedTo)
    }

    @Test
    fun `applySnap right angle without prevAnchor falls back to horizontal`() {
        val anchor = Point3D(1f, 0.5f, 1f)
        val candidate = Point3D(2f, 0.9f, 1.5f)
        val result = GeometryCalculator.applySnap(candidate, anchor, null, SnapMode.RIGHT_ANGLE)
        assertEquals(0.5f, result.point.y, 1e-4f)
        assertEquals(SnapMode.RIGHT_ANGLE, result.snappedTo)
    }

    @Test
    fun `applySnap edge corner snaps within horizontal vertical and right angle thresholds`() {
        val anchor = Point3D(2f, 1f, 0f)
        val prev = Point3D(0f, 1f, 0f)

        // Within horizontal Y threshold (< 0.04m)
        val nearHorizontal = Point3D(3f, 1.02f, 1f)
        val horizResult = GeometryCalculator.applySnap(nearHorizontal, anchor, prev, SnapMode.EDGE_CORNER)
        assertEquals(1f, horizResult.point.y, 1e-4f)
        assertEquals(SnapMode.HORIZONTAL, horizResult.snappedTo)

        // Outside Y threshold, within vertical XZ threshold (< 0.04m)
        val nearVertical = Point3D(2.02f, 2.0f, 0.01f)
        val vertResult = GeometryCalculator.applySnap(nearVertical, anchor, prev, SnapMode.EDGE_CORNER)
        assertEquals(2f, vertResult.point.x, 1e-4f)
        assertEquals(0f, vertResult.point.z, 1e-4f)
        assertEquals(2.0f, vertResult.point.y, 1e-4f)
        assertEquals(SnapMode.VERTICAL, vertResult.snappedTo)

        // Outside axis thresholds, within ~5 deg of 90 deg from prev->anchor
        val nearRightAngle = Point3D(2.05f, 1.5f, 2f)
        val rightResult = GeometryCalculator.applySnap(nearRightAngle, anchor, prev, SnapMode.EDGE_CORNER)
        assertEquals(90f, GeometryCalculator.angleDegreesBetween(prev, anchor, rightResult.point), 0.1f)
        assertEquals(SnapMode.RIGHT_ANGLE, rightResult.snappedTo)
    }

    @Test
    fun `applySnap edge corner returns none when outside all thresholds`() {
        val prev = Point3D(0f, 0f, 0f)
        val anchor = Point3D(2f, 0f, 0f)
        val candidate = Point3D(3f, 0.5f, 1f)

        val result = GeometryCalculator.applySnap(candidate, anchor, prev, SnapMode.EDGE_CORNER)
        assertEquals(candidate, result.point)
        assertEquals(SnapMode.NONE, result.snappedTo)

        val noPrevResult = GeometryCalculator.applySnap(candidate, anchor, null, SnapMode.EDGE_CORNER)
        assertEquals(candidate, noPrevResult.point)
        assertEquals(SnapMode.NONE, noPrevResult.snappedTo)
    }
}
