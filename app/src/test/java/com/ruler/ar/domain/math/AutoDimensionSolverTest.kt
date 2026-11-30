package com.ruler.ar.domain.math

import com.ruler.ar.domain.model.DetectedShapeKind
import com.ruler.ar.domain.model.NormalizedRect2D
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.Vector3D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class AutoDimensionSolverTest {

    @Test
    fun `unified telemetry matches AR Ruler 3D P S H V formulas on 80cm cube`() {
        val cube = SceneItem.BoxVolume(
            baseCorners = listOf(
                Point3D(0f, 0f, 0f),
                Point3D(0.80f, 0f, 0f),
                Point3D(0.80f, 0f, 0.80f),
                Point3D(0f, 0f, 0.80f)
            ),
            heightMeters = 0.80f
        )
        val t = AutoDimensionSolver.computeTelemetry(cube)
        assertNotNull(t)
        // P = 12 * 0.80m = 9.60m, S = 6 * 0.64 = 3.84m², H = 0.80m, V = 0.512m³
        assertEquals(9.60f, t!!.perimeterMeters, 0.01f)
        assertEquals(3.84f, t.surfaceAreaSqMeters, 0.01f)
        assertEquals(0.80f, t.heightMeters!!, 0.005f)
        assertEquals(0.512f, t.volumeCubicMeters!!, 0.005f)
    }

    @Test
    fun `PCA point cluster fitter recovers rotated 3D box and cylindrical object`() {
        val yaw = Math.toRadians(30.0)
        val c = cos(yaw).toFloat()
        val s = sin(yaw).toFloat()
        val pts = mutableListOf<Point3D>()
        for (ix in 0..4) {
            val u = -0.30f + 0.60f * (ix / 4f) // 0.60m span
            for (iz in 0..4) {
                val w = -0.20f + 0.40f * (iz / 4f) // 0.40m span
                val rx = u * c - w * s
                val rz = u * s + w * c
                pts.add(Point3D(rx, 0.50f, rz - 1.5f))
            }
        }

        val boxFit = AutoDimensionSolver.fit3DObjectFromPointCluster(
            clusterPoints = pts,
            basePlaneY = 0f,
            circularityHint = 0.2f
        )
        assertNotNull(boxFit)
        assertEquals(DetectedShapeKind.BOX_3D, boxFit!!.first)
        val box = boxFit.second as SceneItem.BoxVolume
        val rect = SpatialGeometryEngine.rectangleMetrics(box.baseCorners)
        assertEquals(0.60f * 0.40f, rect.areaSqMeters, 0.02f)
        assertEquals(0.50f, box.heightMeters, 0.02f)

        // Cylinder fit when circularityHint >= 0.62 and near-1:1 footprint
        val cylPts = (0 until 24).map { i ->
            val ang = 2.0 * Math.PI * i / 24.0
            Point3D((0.12 * cos(ang)).toFloat(), 0.33f, (-1.2 + 0.12 * sin(ang)).toFloat())
        }
        val cylFit = AutoDimensionSolver.fit3DObjectFromPointCluster(
            clusterPoints = cylPts,
            basePlaneY = 0f,
            circularityHint = 0.85f
        )
        assertNotNull(cylFit)
        assertEquals(DetectedShapeKind.CYLINDER_3D, cylFit!!.first)
    }

    @Test
    fun `2D box plus plane solver handles floor cuboid and vertical wall frame`() {
        val cam = Point3D(0f, 1.4f, 0f)
        val floorSupport = Point3D(0f, 0f, -2.0f)

        val floorSolved = AutoDimensionSolver.solveFrom2DBoxAndPlane(
            cameraOrigin = cam,
            supportPoint = floorSupport,
            supportNormal = Vector3D.UP,
            topLeftRay = Vector3D(-0.20f, -0.35f, -1f),
            topCenterRay = Vector3D(0f, -0.35f, -1f),
            topRightRay = Vector3D(0.20f, -0.35f, -1f),
            bottomLeftRay = Vector3D(-0.20f, -0.70f, -1f),
            bottomCenterRay = Vector3D(0f, -0.70f, -1f),
            bottomRightRay = Vector3D(0.20f, -0.70f, -1f),
            circularityScore = 0.2f
        )
        assertNotNull(floorSolved)
        assertEquals(DetectedShapeKind.BOX_3D, floorSolved!!.first)
        val box = floorSolved.second as SceneItem.BoxVolume
        assertEquals(0.80f, SpatialGeometryEngine.distance(box.baseCorners[0], box.baseCorners[1]), 0.03f)
        assertEquals(0.70f, box.heightMeters, 0.03f)

        // Vertical wall at z = -2.0m with normal (0, 0, 1)
        val wallSolved = AutoDimensionSolver.solveFrom2DBoxAndPlane(
            cameraOrigin = cam,
            supportPoint = Point3D(0f, 1.4f, -2.0f),
            supportNormal = Vector3D(0f, 0f, 1f),
            topLeftRay = Vector3D(-0.20f, 0.255f, -1f),
            topCenterRay = Vector3D(0f, 0.255f, -1f),
            topRightRay = Vector3D(0.20f, 0.255f, -1f),
            bottomLeftRay = Vector3D(-0.20f, -0.255f, -1f),
            bottomCenterRay = Vector3D(0f, -0.255f, -1f),
            bottomRightRay = Vector3D(0.20f, -0.255f, -1f)
        )
        assertNotNull(wallSolved)
        assertEquals(DetectedShapeKind.WALL_RECTANGLE, wallSolved!!.first)
    }

    @Test
    fun `non-AR camera box solver and temporal stabilizer converge smoothly`() {
        val stabilizer = AutoDetectionStabilizer(alpha = 0.5f)
        val raw1 = AutoDimensionSolver.solveFromNonArCameraBox(
            boxNorm = NormalizedRect2D(0.32f, 0.35f, 0.68f, 0.78f),
            cameraEyeHeightMeters = 1.50f,
            cameraElevationDegrees = -18f
        )
        assertNotNull(raw1)
        val s1 = stabilizer.smooth(raw1!!)
        val s2 = stabilizer.smooth(raw1)
        assertTrue(s2.steadyFrames >= 2)
    }
}
