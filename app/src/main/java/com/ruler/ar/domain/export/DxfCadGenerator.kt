package com.ruler.ar.domain.export

import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SavedScene
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.UserSettings
import java.util.Locale

/**
 * Pure-Kotlin AutoCAD DXF (R12/2000 universal ASCII) and CSV Bill-of-Quantities generator.
 * Maps ARCore Y-up world coordinates (x, y, z) to CAD Z-up coordinates (X = x, Y = -z, Z = y).
 */
object DxfCadGenerator {

    fun generateDxf(scene: SavedScene, settings: UserSettings): String {
        val sb = StringBuilder()
        // HEADER section (INSUNITS = 6 -> Meters)
        sb.appendLine("0")
        sb.appendLine("SECTION")
        sb.appendLine("2")
        sb.appendLine("HEADER")
        sb.appendLine("9")
        sb.appendLine("\$INSUNITS")
        sb.appendLine("70")
        sb.appendLine("6")
        sb.appendLine("0")
        sb.appendLine("ENDSEC")

        // ENTITIES section
        sb.appendLine("0")
        sb.appendLine("SECTION")
        sb.appendLine("2")
        sb.appendLine("ENTITIES")

        for (item in scene.items) {
            when (item) {
                is SceneItem.Line -> {
                    appendDxfLine(sb, "DIMENSIONS", item.start, item.end)
                    appendDxfMidText(sb, "ANNOTATIONS", item.start, item.end, "${item.label}: ${ProUnitFormatter.summarizeItem(item, settings)}")
                }
                is SceneItem.RangefinderPin -> {
                    appendDxfLine(sb, "RANGEFINDER", item.cameraOrigin, item.targetPoint)
                    appendDxfMidText(sb, "ANNOTATIONS", item.cameraOrigin, item.targetPoint, ProUnitFormatter.summarizeItem(item, settings))
                }
                is SceneItem.Height -> {
                    appendDxfLine(sb, "HEIGHTS", item.basePoint, item.topPoint)
                    appendDxfMidText(sb, "ANNOTATIONS", item.basePoint, item.topPoint, ProUnitFormatter.summarizeItem(item, settings))
                }
                is SceneItem.Polyline -> {
                    for (i in 0 until item.points.size - 1) {
                        appendDxfLine(sb, "POLYLINES", item.points[i], item.points[i + 1])
                    }
                }
                is SceneItem.Angle -> {
                    appendDxfLine(sb, "ANGLES", item.vertex, item.armA)
                    appendDxfLine(sb, "ANGLES", item.vertex, item.armB)
                    appendDxfText(sb, "ANNOTATIONS", item.vertex, ProUnitFormatter.summarizeItem(item, settings))
                }
                is SceneItem.Rectangle -> {
                    appendClosedLoopLines(sb, "SHAPES", item.corners)
                }
                is SceneItem.Circle -> {
                    val r = SpatialGeometryEngine.distance(item.center, item.edgePoint)
                    appendDxfCircle(sb, "SHAPES", item.center, r)
                }
                is SceneItem.PolygonArea -> {
                    appendClosedLoopLines(sb, "SHAPES", item.vertices)
                }
                is SceneItem.BoxVolume -> {
                    appendExtrudedPrismDxf(sb, "VOLUMES", item.baseCorners, item.heightMeters)
                }
                is SceneItem.CylinderVolume -> {
                    val r = SpatialGeometryEngine.distance(item.center, item.edgePoint)
                    appendDxfCircle(sb, "VOLUMES", item.center, r)
                    appendDxfCircle(sb, "VOLUMES", item.center.copy(y = item.center.y + item.heightMeters), r)
                }
                is SceneItem.ExtrudedPolygonVolume -> {
                    appendExtrudedPrismDxf(sb, "VOLUMES", item.baseVertices, item.heightMeters)
                }
                is SceneItem.RoomPlan -> {
                    appendExtrudedPrismDxf(sb, "WALLS", item.floorCorners, item.ceilingHeightMeters)
                    for (i in item.floorCorners.indices) {
                        val a = item.floorCorners[i]
                        val b = item.floorCorners[(i + 1) % item.floorCorners.size]
                        val wLen = SpatialGeometryEngine.distance(a, b)
                        appendDxfMidText(sb, "ANNOTATIONS", a, b, "W${i + 1} ${ProUnitFormatter.formatLength(wLen, settings)}")

                        for (op in item.openings.filter { it.wallIndex == i }) {
                            if (wLen < 0.05f) continue
                            val ux = (b.x - a.x) / wLen
                            val uy = (b.y - a.y) / wLen
                            val uz = (b.z - a.z) / wLen
                            val s0 = op.offsetFromWallStartMeters.coerceIn(0f, wLen)
                            val s1 = (op.offsetFromWallStartMeters + op.widthMeters).coerceIn(0f, wLen)
                            val p0 = Point3D(a.x + ux * s0, a.y + uy * s0 + op.sillHeightMeters, a.z + uz * s0)
                            val p1 = Point3D(a.x + ux * s1, a.y + uy * s1 + op.sillHeightMeters, a.z + uz * s1)
                            val p2 = p1.copy(y = p1.y + op.heightMeters)
                            val p3 = p0.copy(y = p0.y + op.heightMeters)
                            appendClosedLoopLines(sb, "OPENINGS", listOf(p0, p1, p2, p3))
                        }
                    }
                }
            }
        }

        sb.appendLine("0")
        sb.appendLine("ENDSEC")
        sb.appendLine("0")
        sb.appendLine("EOF")
        return sb.toString()
    }

    fun generateCsv(scene: SavedScene, settings: UserSettings): String {
        val sb = StringBuilder()
        sb.appendLine("Scene Title,Item Label,Item Type,Formatted Summary,Length (m),Area (m2),Height (m),Volume (m3)")
        for (item in scene.items) {
            val summary = ProUnitFormatter.summarizeItem(item, settings)
            val (lenM, areaM2, heightM, volM3) = when (item) {
                is SceneItem.Line -> Quad(SpatialGeometryEngine.distance(item.start, item.end), 0f, 0f, 0f)
                is SceneItem.Polyline -> Quad(SpatialGeometryEngine.totalPathLength(item.points, false), 0f, 0f, 0f)
                is SceneItem.RangefinderPin -> Quad(SpatialGeometryEngine.distance(item.cameraOrigin, item.targetPoint), 0f, 0f, 0f)
                is SceneItem.Height -> Quad(0f, 0f, SpatialGeometryEngine.verticalHeight(item.basePoint, item.topPoint), 0f)
                is SceneItem.Angle -> Quad(0f, 0f, 0f, 0f)
                is SceneItem.Rectangle -> {
                    val m = SpatialGeometryEngine.rectangleMetrics(item.corners)
                    Quad(m.perimeterMeters, m.areaSqMeters, 0f, 0f)
                }
                is SceneItem.Circle -> {
                    val c = SpatialGeometryEngine.circleMetrics(item.center, item.edgePoint)
                    Quad(c.circumferenceMeters, c.areaSqMeters, 0f, 0f)
                }
                is SceneItem.PolygonArea -> Quad(
                    SpatialGeometryEngine.totalPathLength(item.vertices, true),
                    SpatialGeometryEngine.polygonArea3D(item.vertices),
                    0f, 0f
                )
                is SceneItem.BoxVolume -> {
                    val v = SpatialGeometryEngine.boxVolumeMetrics(item.baseCorners, item.heightMeters)
                    Quad(0f, v.baseAreaSqMeters, v.heightMeters, v.volumeCubicMeters)
                }
                is SceneItem.CylinderVolume -> {
                    val v = SpatialGeometryEngine.cylinderVolumeMetrics(item.center, item.edgePoint, item.heightMeters)
                    Quad(0f, v.baseAreaSqMeters, v.heightMeters, v.volumeCubicMeters)
                }
                is SceneItem.ExtrudedPolygonVolume -> {
                    val v = SpatialGeometryEngine.extrudedPolygonVolumeMetrics(item.baseVertices, item.heightMeters)
                    Quad(0f, v.baseAreaSqMeters, v.heightMeters, v.volumeCubicMeters)
                }
                is SceneItem.RoomPlan -> {
                    val rm = SpatialGeometryEngine.roomPlanMetrics(item.floorCorners, item.ceilingHeightMeters, item.openings)
                    Quad(rm.perimeterMeters, rm.floorAreaSqMeters, rm.ceilingHeightMeters, rm.volumeCubicMeters)
                }
            }
            sb.appendLine(
                listOf(
                    csvEscape(scene.title),
                    csvEscape(item.label),
                    item::class.simpleName ?: "Item",
                    csvEscape(summary),
                    fmt(lenM),
                    fmt(areaM2),
                    fmt(heightM),
                    fmt(volM3)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)

    private fun appendClosedLoopLines(sb: StringBuilder, layer: String, pts: List<Point3D>) {
        if (pts.size < 2) return
        for (i in pts.indices) {
            appendDxfLine(sb, layer, pts[i], pts[(i + 1) % pts.size])
        }
    }

    private fun appendExtrudedPrismDxf(sb: StringBuilder, layer: String, base: List<Point3D>, heightM: Float) {
        if (base.size < 3) return
        val top = base.map { it.copy(y = it.y + heightM) }
        appendClosedLoopLines(sb, layer, base)
        appendClosedLoopLines(sb, layer, top)
        for (i in base.indices) {
            appendDxfLine(sb, layer, base[i], top[i])
        }
    }

    private fun appendDxfLine(sb: StringBuilder, layer: String, a: Point3D, b: Point3D) {
        sb.appendLine("0")
        sb.appendLine("LINE")
        sb.appendLine("8")
        sb.appendLine(layer)
        sb.appendLine("10")
        sb.appendLine(fmt(a.x))
        sb.appendLine("20")
        sb.appendLine(fmt(-a.z))
        sb.appendLine("30")
        sb.appendLine(fmt(a.y))
        sb.appendLine("11")
        sb.appendLine(fmt(b.x))
        sb.appendLine("21")
        sb.appendLine(fmt(-b.z))
        sb.appendLine("31")
        sb.appendLine(fmt(b.y))
    }

    private fun appendDxfCircle(sb: StringBuilder, layer: String, center: Point3D, radius: Float) {
        sb.appendLine("0")
        sb.appendLine("CIRCLE")
        sb.appendLine("8")
        sb.appendLine(layer)
        sb.appendLine("10")
        sb.appendLine(fmt(center.x))
        sb.appendLine("20")
        sb.appendLine(fmt(-center.z))
        sb.appendLine("30")
        sb.appendLine(fmt(center.y))
        sb.appendLine("40")
        sb.appendLine(fmt(radius))
    }

    private fun appendDxfMidText(sb: StringBuilder, layer: String, a: Point3D, b: Point3D, text: String) {
        appendDxfText(sb, layer, SpatialGeometryEngine.midpoint(a, b), text)
    }

    private fun appendDxfText(sb: StringBuilder, layer: String, p: Point3D, text: String) {
        sb.appendLine("0")
        sb.appendLine("TEXT")
        sb.appendLine("8")
        sb.appendLine(layer)
        sb.appendLine("10")
        sb.appendLine(fmt(p.x))
        sb.appendLine("20")
        sb.appendLine(fmt(-p.z))
        sb.appendLine("30")
        sb.appendLine(fmt(p.y))
        sb.appendLine("40")
        sb.appendLine("0.08")
        sb.appendLine("1")
        sb.appendLine(text.replace("\n", " "))
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.4f", v)

    private fun csvEscape(s: String): String {
        val clean = s.replace("\"", "\"\"")
        return "\"$clean\""
    }
}
