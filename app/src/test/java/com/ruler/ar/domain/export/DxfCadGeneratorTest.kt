package com.ruler.ar.domain.export

import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SavedScene
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SceneSourceType
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.domain.model.WallOpening
import com.ruler.ar.domain.model.WallOpeningType
import org.junit.Assert.assertTrue
import org.junit.Test

class DxfCadGeneratorTest {

    @Test
    fun `generates valid AutoCAD DXF and CSV schedule for room plan and circle`() {
        val scene = SavedScene(
            projectId = "proj_1",
            title = "Living Room Remodel",
            sourceType = SceneSourceType.ROOM_FLOOR_PLAN,
            items = listOf(
                SceneItem.RoomPlan(
                    label = "Main Living",
                    floorCorners = listOf(
                        Point3D(0f, 0f, 0f),
                        Point3D(5f, 0f, 0f),
                        Point3D(5f, 0f, 4f),
                        Point3D(0f, 0f, 4f)
                    ),
                    ceilingHeightMeters = 2.7f,
                    openings = listOf(
                        WallOpening(
                            type = WallOpeningType.DOOR,
                            wallIndex = 0,
                            offsetFromWallStartMeters = 1.0f,
                            widthMeters = 0.9f,
                            heightMeters = 2.1f
                        )
                    )
                ),
                SceneItem.Circle(
                    label = "Round Rug",
                    center = Point3D(2.5f, 0f, 2.0f),
                    edgePoint = Point3D(3.5f, 0f, 2.0f)
                )
            )
        )

        val dxf = DxfCadGenerator.generateDxf(scene, UserSettings())
        assertTrue(dxf.contains("\$INSUNITS"))
        assertTrue(dxf.contains("WALLS"))
        assertTrue(dxf.contains("OPENINGS"))
        assertTrue(dxf.contains("CIRCLE"))
        assertTrue(dxf.trim().endsWith("EOF"))

        val csv = DxfCadGenerator.generateCsv(scene, UserSettings())
        assertTrue(csv.contains("\"Living Room Remodel\""))
        assertTrue(csv.contains("\"Main Living\""))
        assertTrue(csv.contains("20.0000")) // 5m x 4m = 20 m²
    }
}
