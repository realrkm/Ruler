package com.ruler.ar.domain.serialization

import com.ruler.ar.domain.math.PhotoScaleCalculator
import com.ruler.ar.domain.math.ScreenRulerCalculator
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.NormalizedPoint2D
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.WallOpening
import com.ruler.ar.domain.model.WallOpeningType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class UtilityAndCodecTest {

    @Test
    fun `screen ruler calibration factor computes exact scale adjustment`() {
        val rawDpi = 420f
        val unscaledCardPx = ScreenRulerCalculator.ISO_ID1_CARD_WIDTH_MM * (rawDpi / 25.4f)
        // Simulate screen reporting slightly wrong DPI so user stretches bar by +5%
        val factor = ScreenRulerCalculator.computeCalibrationScaleFactor(
            measuredPixels = unscaledCardPx * 1.05f,
            rawDpi = rawDpi
        )
        assertEquals(1.05f, factor, 0.001f)
        val meters = ScreenRulerCalculator.pixelsToMeters(unscaledCardPx * 1.05f, rawDpi, factor)
        assertEquals(0.0856f, meters, 0.0002f)
    }

    @Test
    fun `photo scale calculator preserves isotropic metric scale on non-square aspect ratio`() {
        // 4:3 image (aspect = 1.3333), reference bar spans 0.25 of width = 0.20 m -> 0.80 m per full width
        val aspect = 4f / 3f
        val mPerWidth = PhotoScaleCalculator.metersPerNormalizedWidth(
            refStart = NormalizedPoint2D(0.1f, 0.5f),
            refEnd = NormalizedPoint2D(0.35f, 0.5f),
            imageAspectRatio = aspect,
            knownReferenceMeters = 0.20f
        )
        assertNotNull(mPerWidth)
        assertEquals(0.80f, mPerWidth!!, 0.001f)

        // Vertical span of 0.50 of image height = (0.50 / (4/3)) * 0.80m = 0.375 * 0.80 = 0.30m
        val p1 = PhotoScaleCalculator.toMetricPoint3D(NormalizedPoint2D(0.5f, 0.2f), aspect, mPerWidth)
        val p2 = PhotoScaleCalculator.toMetricPoint3D(NormalizedPoint2D(0.5f, 0.7f), aspect, mPerWidth)
        assertEquals(0.30f, SpatialGeometryEngine.distance(p1, p2), 0.001f)
    }

    @Test
    fun `scene json codec round-trips heterogeneous polymorphic scene items and migrates v1`() {
        val items: List<SceneItem> = listOf(
            SceneItem.Line(label = "Table Length", start = Point3D(0f, 0f, 0f), end = Point3D(1.5f, 0f, 0f)),
            SceneItem.BoxVolume(
                label = "Shipping Crate",
                baseCorners = listOf(
                    Point3D(0f, 0f, 0f),
                    Point3D(1f, 0f, 0f),
                    Point3D(1f, 0f, 1f),
                    Point3D(0f, 0f, 1f)
                ),
                heightMeters = 0.75f
            ),
            SceneItem.RoomPlan(
                label = "Studio",
                floorCorners = listOf(
                    Point3D(0f, 0f, 0f),
                    Point3D(3f, 0f, 0f),
                    Point3D(3f, 0f, 4f),
                    Point3D(0f, 0f, 4f)
                ),
                ceilingHeightMeters = 2.6f,
                openings = listOf(
                    WallOpening(
                        type = WallOpeningType.DOOR,
                        wallIndex = 0,
                        offsetFromWallStartMeters = 0.5f,
                        widthMeters = 0.85f,
                        heightMeters = 2.05f
                    )
                )
            )
        )

        val encoded = SceneJsonCodec.encodeItems(items, pretty = true)
        val decoded = SceneJsonCodec.decodeItems(encoded)
        assertEquals(3, decoded.size)
        assertEquals("Table Length", decoded[0].label)
        assertEquals(0.75f, (decoded[1] as SceneItem.BoxVolume).heightMeters, 0.001f)
        assertEquals(1, (decoded[2] as SceneItem.RoomPlan).openings.size)

        val legacyJson = """[{"id":"p1","x":0.0,"y":0.0,"z":-1.0},{"id":"p2","x":0.0,"y":1.8,"z":-1.0}]"""
        val migrated = SceneJsonCodec.migrateLegacyV1Points("Door Height", "HEIGHT", legacyJson, 1000L)
        assertEquals(1, migrated.size)
        val hItem = migrated.first() as SceneItem.Height
        assertEquals(1.8f, SpatialGeometryEngine.verticalHeight(hItem.basePoint, hItem.topPoint), 0.001f)
    }
}
