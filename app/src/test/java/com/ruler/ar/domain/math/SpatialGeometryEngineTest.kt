package com.ruler.ar.domain.math

import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SnapType
import com.ruler.ar.domain.model.Vector3D
import com.ruler.ar.domain.model.WallOpening
import com.ruler.ar.domain.model.WallOpeningType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class SpatialGeometryEngineTest {

    @Test
    fun `3D orthogonal rectangle preserves exact 90 degree corner at arbitrary yaw`() {
        val yaw = Math.toRadians(37.0)
        val c0 = Point3D(1f, 0f, -2f)
        val width = 1.6f
        val depth = 0.9f
        val c1 = Point3D(
            x = c0.x + (width * cos(yaw)).toFloat(),
            y = 0f,
            z = c0.z + (width * sin(yaw)).toFloat()
        )
        // Candidate C2 has an extra 0.4m drift along the width edge; orthogonal projection must strip it
        val perpX = -sin(yaw).toFloat()
        val perpZ = cos(yaw).toFloat()
        val noisyC2 = Point3D(
            x = c1.x + perpX * depth + 0.4f * cos(yaw).toFloat(),
            y = 0f,
            z = c1.z + perpZ * depth + 0.4f * sin(yaw).toFloat()
        )

        val corners = SpatialGeometryEngine.buildOrthogonalRectangle(c0, c1, noisyC2, Vector3D.UP)
        assertEquals(4, corners.size)
        val cornerAngle = SpatialGeometryEngine.angleDegrees(corners[0], corners[1], corners[2])
        assertEquals(90f, cornerAngle, 0.05f)

        val metrics = SpatialGeometryEngine.rectangleMetrics(corners)
        assertEquals(width, metrics.widthMeters, 0.005f)
        assertEquals(depth, metrics.depthMeters, 0.005f)
        assertEquals(width * depth, metrics.areaSqMeters, 0.005f)
    }

    @Test
    fun `camera ray vertical extrusion computes accurate height at 0 and 45 degrees`() {
        val base = Point3D(0f, 0f, -2f)
        val cam = Point3D(0f, 1.2f, 0f)

        // Horizontal ray along -Z intersects vertical axis x=0, z=-2 at y = 1.2m
        val hHorizontal = SpatialGeometryEngine.extrudeAlongVerticalAxis(
            baseAnchor = base,
            cameraOrigin = cam,
            cameraRayDirection = Vector3D(0f, 0f, -1f)
        )
        assertNotNull(hHorizontal)
        assertEquals(1.2f, hHorizontal!!, 0.001f)

        // 45° upward ray rises an extra 2.0m over the 2.0m Z span -> y = 3.2m
        val invSqrt2 = (1.0 / sqrt(2.0)).toFloat()
        val h45 = SpatialGeometryEngine.extrudeAlongVerticalAxis(
            baseAnchor = base,
            cameraOrigin = cam,
            cameraRayDirection = Vector3D(0f, invSqrt2, -invSqrt2)
        )
        assertNotNull(h45)
        assertEquals(3.2f, h45!!, 0.005f)

        // Ray pointing away (+Z) should return null (behind camera)
        val behind = SpatialGeometryEngine.extrudeAlongVerticalAxis(
            baseAnchor = base,
            cameraOrigin = cam,
            cameraRayDirection = Vector3D(0f, 0f, 1f)
        )
        assertNull(behind)
    }

    @Test
    fun `box cylinder and extruded polygon volumes compute accurately`() {
        val rect = listOf(
            Point3D(0f, 0f, 0f),
            Point3D(2f, 0f, 0f),
            Point3D(2f, 0f, 1.5f),
            Point3D(0f, 0f, 1.5f)
        )
        val box = SpatialGeometryEngine.boxVolumeMetrics(rect, 0.8f)
        assertEquals(3.0f, box.baseAreaSqMeters, 0.001f)
        assertEquals(2.4f, box.volumeCubicMeters, 0.001f)

        val cyl = SpatialGeometryEngine.cylinderVolumeMetrics(
            center = Point3D(0f, 0f, 0f),
            edgePoint = Point3D(0.5f, 0f, 0f),
            heightMeters = 2.0f
        )
        assertEquals((Math.PI * 0.25 * 2.0).toFloat(), cyl.volumeCubicMeters, 0.002f)

        val poly = SpatialGeometryEngine.extrudedPolygonVolumeMetrics(rect, 1.2f)
        assertEquals(3.6f, poly.volumeCubicMeters, 0.002f)
    }

    @Test
    fun `room plan metrics subtract door and window openings from gross wall area`() {
        // 4m x 3m room, 2.5m ceiling -> floor = 12 m², perim = 14 m, gross wall = 35 m², vol = 30 m³
        val corners = listOf(
            Point3D(0f, 0f, 0f),
            Point3D(4f, 0f, 0f),
            Point3D(4f, 0f, 3f),
            Point3D(0f, 0f, 3f)
        )
        val openings = listOf(
            WallOpening(
                type = WallOpeningType.DOOR,
                wallIndex = 0,
                offsetFromWallStartMeters = 1.0f,
                widthMeters = 0.9f,
                heightMeters = 2.1f
            ), // 1.89 m²
            WallOpening(
                type = WallOpeningType.WINDOW,
                wallIndex = 1,
                offsetFromWallStartMeters = 0.8f,
                widthMeters = 1.2f,
                heightMeters = 1.0f
            ) // 1.20 m²
        )
        val rm = SpatialGeometryEngine.roomPlanMetrics(corners, 2.5f, openings)
        assertEquals(12.0f, rm.floorAreaSqMeters, 0.01f)
        assertEquals(14.0f, rm.perimeterMeters, 0.01f)
        assertEquals(35.0f, rm.grossWallAreaSqMeters, 0.01f)
        assertEquals(3.09f, rm.openingsAreaSqMeters, 0.01f)
        assertEquals(31.91f, rm.netWallAreaSqMeters, 0.01f)
        assertEquals(30.0f, rm.volumeCubicMeters, 0.01f)
    }

    @Test
    fun `surface normal quaternion handles floor wall and ceiling`() {
        val qFloor = SpatialGeometryEngine.normalToUpQuaternion(Vector3D(0f, 1f, 0f))
        assertEquals(1f, qFloor.w, 0.001f)

        val qCeiling = SpatialGeometryEngine.normalToUpQuaternion(Vector3D(0f, -1f, 0f))
        val magCeiling = sqrt(qCeiling.x * qCeiling.x + qCeiling.y * qCeiling.y + qCeiling.z * qCeiling.z + qCeiling.w * qCeiling.w)
        assertEquals(1f, magCeiling, 0.001f)

        val qWall = SpatialGeometryEngine.normalToUpQuaternion(Vector3D(0f, 0f, 1f))
        val magWall = sqrt(qWall.x * qWall.x + qWall.y * qWall.y + qWall.z * qWall.z + qWall.w * qWall.w)
        assertEquals(1f, magWall, 0.001f)
    }

    @Test
    fun `magnetic snap locks onto existing scene vertices and loop closure`() {
        val v1 = Point3D(1.0f, 0f, -1.0f, id = "v1")
        val v2 = Point3D(2.0f, 0f, -1.0f, id = "v2")
        val existing = listOf(SceneItem.Line(start = v1, end = v2))

        val snapVertex = SpatialGeometryEngine.solveMagneticSnap(
            candidate = Point3D(1.03f, 0.01f, -0.98f),
            activePoints = emptyList(),
            existingItems = existing
        )
        assertEquals(SnapType.VERTEX, snapVertex.snapType)
        assertEquals(1.0f, snapVertex.point.x, 0.001f)

        val activeLoop = listOf(
            Point3D(0f, 0f, 0f),
            Point3D(1f, 0f, 0f),
            Point3D(1f, 0f, 1f)
        )
        val snapClose = SpatialGeometryEngine.solveMagneticSnap(
            candidate = Point3D(0.04f, 0f, 0.02f),
            activePoints = activeLoop,
            existingItems = emptyList(),
            allowLoopClose = true
        )
        assertEquals(SnapType.CLOSE_LOOP, snapClose.snapType)
        assertTrue(SpatialGeometryEngine.distance(snapClose.point, activeLoop.first()) < 0.001f)
    }
}
