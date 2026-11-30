package com.ruler.ar.ui.ar

import android.app.Activity
import android.graphics.Bitmap
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.ar.core.Frame
import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.ArTool
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SnapType
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.domain.model.Vector3D
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerOrange
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

data class ProjectedBadge(
    val key: String,
    val itemId: String?,
    val xPx: Float,
    val yPx: Float,
    val text: String,
    val subText: String? = null,
    val accentColor: Color,
    val isSelected: Boolean = false
)

data class ProjectedSegment2D(
    val startPx: Offset,
    val endPx: Offset,
    val start3D: Point3D,
    val end3D: Point3D,
    val color: Color,
    val dashed: Boolean = false,
    val drawTicks: Boolean = true
)

data class ProjectedPolygonFill2D(
    val screenVertices: List<Offset>,
    val fillColor: Color
)

data class DraggablePin2D(
    val itemId: String,
    val pointId: String,
    val screenPos: Offset,
    val color: Color,
    val isSelected: Boolean
)

class WorldScreenProjector(
    viewProjectMatrix: FloatArray,
    private val viewportWidth: Int,
    private val viewportHeight: Int
) {
    private val vp = viewProjectMatrix

    fun project(pt: Point3D): Offset? {
        val vec = floatArrayOf(pt.x, pt.y, pt.z, 1f)
        val clip = FloatArray(4)
        Matrix.multiplyMV(clip, 0, vp, 0, vec, 0)
        if (clip[3] <= 0.05f) return null
        val ndcX = clip[0] / clip[3]
        val ndcY = clip[1] / clip[3]
        if (ndcX < -1.6f || ndcX > 1.6f || ndcY < -1.6f || ndcY > 1.6f) return null
        val sx = (ndcX + 1f) * 0.5f * viewportWidth
        val sy = (1f - ndcY) * 0.5f * viewportHeight
        return Offset(sx, sy)
    }

    companion object {
        fun fromFrame(frame: Frame, width: Int, height: Int): WorldScreenProjector? {
            if (width <= 1 || height <= 1) return null
            val view = FloatArray(16)
            val proj = FloatArray(16)
            val vp = FloatArray(16)
            frame.camera.getViewMatrix(view, 0)
            frame.camera.getProjectionMatrix(proj, 0, 0.03f, 50f)
            Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
            return WorldScreenProjector(vp, width, height)
        }
    }
}

object ArOverlayGeometryBuilder {

    data class OverlayRenderData(
        val polygonFills: List<ProjectedPolygonFill2D>,
        val segments: List<ProjectedSegment2D>,
        val pins: List<DraggablePin2D>,
        val badges: List<ProjectedBadge>
    )

    fun build(
        projector: WorldScreenProjector?,
        uiState: ArStudioUiState
    ): OverlayRenderData {
        if (projector == null) {
            return OverlayRenderData(emptyList(), emptyList(), emptyList(), emptyList())
        }

        val fills = mutableListOf<ProjectedPolygonFill2D>()
        val segs = mutableListOf<ProjectedSegment2D>()
        val pins = mutableListOf<DraggablePin2D>()
        val badges = mutableListOf<ProjectedBadge>()
        val settings = uiState.settings

        // 1. Committed Scene Items
        for (item in uiState.sceneItems) {
            val selected = item.id == uiState.selectedItemId
            val baseColor = if (selected) RulerEmerald else Color(item.colorHex.toInt())

            item.anchorPoints().forEach { pt ->
                projector.project(pt)?.let { pos ->
                    pins.add(DraggablePin2D(item.id, pt.id, pos, baseColor, selected))
                }
            }

            when (item) {
                is SceneItem.Line -> {
                    addSegmentWithBadge(
                        projector, segs, badges, item.id, item.start, item.end, baseColor,
                        label = ProUnitFormatter.formatLength(
                            SpatialGeometryEngine.distance(item.start, item.end), settings
                        ),
                        subLabel = item.label.takeIf { !it.startsWith("Line ") },
                        selected = selected,
                        showTicks = settings.showRulerTicks
                    )
                }
                is SceneItem.RangefinderPin -> {
                    val target2D = projector.project(item.targetPoint)
                    if (target2D != null) {
                        badges.add(
                            ProjectedBadge(
                                key = "rf_${item.id}",
                                itemId = item.id,
                                xPx = target2D.x,
                                yPx = target2D.y - 34f,
                                text = ProUnitFormatter.formatLength(
                                    SpatialGeometryEngine.distance(item.cameraOrigin, item.targetPoint),
                                    settings
                                ),
                                subText = item.label,
                                accentColor = RulerCyan,
                                isSelected = selected
                            )
                        )
                    }
                }
                is SceneItem.Height -> {
                    addSegmentWithBadge(
                        projector, segs, badges, item.id, item.basePoint, item.topPoint, baseColor,
                        label = "H ${ProUnitFormatter.formatLength(SpatialGeometryEngine.verticalHeight(item.basePoint, item.topPoint), settings)}",
                        subLabel = item.label.takeIf { !it.startsWith("Height ") },
                        selected = selected,
                        showTicks = settings.showRulerTicks
                    )
                }
                is SceneItem.Polyline -> {
                    for (i in 0 until item.points.size - 1) {
                        val a = item.points[i]
                        val b = item.points[i + 1]
                        addSegmentWithBadge(
                            projector, segs, badges, item.id, a, b, baseColor,
                            label = ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(a, b), settings),
                            subLabel = null,
                            selected = selected,
                            keySuffix = "_$i",
                            showTicks = settings.showRulerTicks
                        )
                    }
                }
                is SceneItem.Angle -> {
                    addProjectedSegmentOnly(projector, segs, item.vertex, item.armA, baseColor, showTicks = false)
                    addProjectedSegmentOnly(projector, segs, item.vertex, item.armB, baseColor, showTicks = false)
                    projector.project(item.vertex)?.let { vPos ->
                        val deg = SpatialGeometryEngine.angleDegrees(item.armA, item.vertex, item.armB)
                        badges.add(
                            ProjectedBadge(
                                key = "ang_${item.id}",
                                itemId = item.id,
                                xPx = vPos.x,
                                yPx = vPos.y - 38f,
                                text = ProUnitFormatter.formatAngle(deg),
                                subText = item.label.takeIf { !it.startsWith("Angle ") },
                                accentColor = baseColor,
                                isSelected = selected
                            )
                        )
                    }
                }
                is SceneItem.Rectangle -> {
                    addPolygonOverlay(projector, fills, segs, item.corners, baseColor, settings.showRulerTicks)
                    val m = SpatialGeometryEngine.rectangleMetrics(item.corners)
                    if (item.corners.size >= 4) {
                        addSegmentMidBadge(projector, badges, item.id, "${item.id}_w", item.corners[0], item.corners[1],
                            ProUnitFormatter.formatLength(m.widthMeters, settings), baseColor, selected)
                        addSegmentMidBadge(projector, badges, item.id, "${item.id}_d", item.corners[1], item.corners[2],
                            ProUnitFormatter.formatLength(m.depthMeters, settings), baseColor, selected)
                        centroid2D(projector, item.corners)?.let { cPos ->
                            badges.add(
                                ProjectedBadge(
                                    key = "rect_c_${item.id}",
                                    itemId = item.id,
                                    xPx = cPos.x,
                                    yPx = cPos.y,
                                    text = ProUnitFormatter.formatArea(m.areaSqMeters, settings.lengthUnit),
                                    subText = item.label,
                                    accentColor = baseColor,
                                    isSelected = selected
                                )
                            )
                        }
                    }
                }
                is SceneItem.Circle -> {
                    val ring = SpatialGeometryEngine.sampleCirclePoints3D(
                        item.center, item.edgePoint, item.planeNormal, segments = 36
                    )
                    addPolygonOverlay(projector, fills, segs, ring, baseColor, showTicks = false)
                    addProjectedSegmentOnly(projector, segs, item.center, item.edgePoint, baseColor, dashed = true, showTicks = false)
                    val c = SpatialGeometryEngine.circleMetrics(item.center, item.edgePoint)
                    projector.project(item.center)?.let { cPos ->
                        badges.add(
                            ProjectedBadge(
                                key = "circ_${item.id}",
                                itemId = item.id,
                                xPx = cPos.x,
                                yPx = cPos.y,
                                text = "Ø ${ProUnitFormatter.formatLength(c.diameterMeters, settings)}",
                                subText = ProUnitFormatter.formatArea(c.areaSqMeters, settings.lengthUnit),
                                accentColor = baseColor,
                                isSelected = selected
                            )
                        )
                    }
                }
                is SceneItem.PolygonArea -> {
                    addPolygonOverlay(projector, fills, segs, item.vertices, baseColor, settings.showRulerTicks)
                    for (i in item.vertices.indices) {
                        val a = item.vertices[i]
                        val b = item.vertices[(i + 1) % item.vertices.size]
                        addSegmentMidBadge(
                            projector, badges, item.id, "${item.id}_e$i", a, b,
                            ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(a, b), settings),
                            baseColor, selected
                        )
                    }
                    centroid2D(projector, item.vertices)?.let { cPos ->
                        val area = SpatialGeometryEngine.polygonArea3D(item.vertices)
                        badges.add(
                            ProjectedBadge(
                                key = "poly_c_${item.id}",
                                itemId = item.id,
                                xPx = cPos.x,
                                yPx = cPos.y,
                                text = ProUnitFormatter.formatArea(area, settings.lengthUnit),
                                subText = item.label,
                                accentColor = baseColor,
                                isSelected = selected
                            )
                        )
                    }
                }
                is SceneItem.BoxVolume -> {
                    val topCorners = item.baseCorners.map { it.copy(y = it.y + item.heightMeters) }
                    addPolygonOverlay(projector, fills, segs, item.baseCorners, baseColor, settings.showRulerTicks)
                    addPolygonOverlay(projector, fills, segs, topCorners, baseColor, showTicks = false)
                    for (i in item.baseCorners.indices) {
                        addProjectedSegmentOnly(projector, segs, item.baseCorners[i], topCorners[i], baseColor, showTicks = i == 0)
                    }
                    val vol = SpatialGeometryEngine.boxVolumeMetrics(item.baseCorners, item.heightMeters)
                    val rect = SpatialGeometryEngine.rectangleMetrics(item.baseCorners)
                    val center3D = centroid3D(item.baseCorners + topCorners)
                    projector.project(center3D)?.let { cPos ->
                        badges.add(
                            ProjectedBadge(
                                key = "box_${item.id}",
                                itemId = item.id,
                                xPx = cPos.x,
                                yPx = cPos.y,
                                text = ProUnitFormatter.formatVolume(vol.volumeCubicMeters, settings.volumeUnit),
                                subText = "${ProUnitFormatter.formatLength(rect.widthMeters, settings)} × ${ProUnitFormatter.formatLength(rect.depthMeters, settings)} × ${ProUnitFormatter.formatLength(vol.heightMeters, settings)}",
                                accentColor = baseColor,
                                isSelected = selected
                            )
                        )
                    }
                }
                is SceneItem.CylinderVolume -> {
                    val baseRing = SpatialGeometryEngine.sampleCirclePoints3D(item.center, item.edgePoint, Vector3D.UP, 32)
                    val topRing = baseRing.map { it.copy(y = it.y + item.heightMeters) }
                    addPolygonOverlay(projector, fills, segs, baseRing, baseColor, showTicks = false)
                    addPolygonOverlay(projector, fills, segs, topRing, baseColor, showTicks = false)
                    val vol = SpatialGeometryEngine.cylinderVolumeMetrics(item.center, item.edgePoint, item.heightMeters)
                    val c = SpatialGeometryEngine.circleMetrics(item.center, item.edgePoint)
                    val midCenter = item.center.copy(y = item.center.y + item.heightMeters * 0.5f)
                    projector.project(midCenter)?.let { cPos ->
                        badges.add(
                            ProjectedBadge(
                                key = "cyl_${item.id}",
                                itemId = item.id,
                                xPx = cPos.x,
                                yPx = cPos.y,
                                text = ProUnitFormatter.formatVolume(vol.volumeCubicMeters, settings.volumeUnit),
                                subText = "Ø ${ProUnitFormatter.formatLength(c.diameterMeters, settings)} × H ${ProUnitFormatter.formatLength(vol.heightMeters, settings)}",
                                accentColor = baseColor,
                                isSelected = selected
                            )
                        )
                    }
                }
                is SceneItem.ExtrudedPolygonVolume -> {
                    val topPts = item.baseVertices.map { it.copy(y = it.y + item.heightMeters) }
                    addPolygonOverlay(projector, fills, segs, item.baseVertices, baseColor, settings.showRulerTicks)
                    addPolygonOverlay(projector, fills, segs, topPts, baseColor, showTicks = false)
                    for (i in item.baseVertices.indices) {
                        addProjectedSegmentOnly(projector, segs, item.baseVertices[i], topPts[i], baseColor, showTicks = i == 0)
                    }
                    val vol = SpatialGeometryEngine.extrudedPolygonVolumeMetrics(item.baseVertices, item.heightMeters)
                    projector.project(centroid3D(item.baseVertices + topPts))?.let { cPos ->
                        badges.add(
                            ProjectedBadge(
                                key = "epoly_${item.id}",
                                itemId = item.id,
                                xPx = cPos.x,
                                yPx = cPos.y,
                                text = ProUnitFormatter.formatVolume(vol.volumeCubicMeters, settings.volumeUnit),
                                subText = "Base ${ProUnitFormatter.formatArea(vol.baseAreaSqMeters, settings.lengthUnit)} • H ${ProUnitFormatter.formatLength(vol.heightMeters, settings)}",
                                accentColor = baseColor,
                                isSelected = selected
                            )
                        )
                    }
                }
                is SceneItem.RoomPlan -> {
                    val topPts = item.floorCorners.map { it.copy(y = it.y + item.ceilingHeightMeters) }
                    addPolygonOverlay(projector, fills, segs, item.floorCorners, baseColor, settings.showRulerTicks)
                    addPolygonOverlay(projector, fills, segs, topPts, baseColor, showTicks = false)
                    for (i in item.floorCorners.indices) {
                        val a = item.floorCorners[i]
                        val b = item.floorCorners[(i + 1) % item.floorCorners.size]
                        addProjectedSegmentOnly(projector, segs, a, topPts[i], baseColor, showTicks = false)
                        addSegmentMidBadge(
                            projector, badges, item.id, "${item.id}_wall$i", a, b,
                            "W${i + 1}: ${ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(a, b), settings)}",
                            baseColor, selected
                        )
                    }
                    val rm = SpatialGeometryEngine.roomPlanMetrics(item.floorCorners, item.ceilingHeightMeters, item.openings)
                    centroid2D(projector, item.floorCorners)?.let { cPos ->
                        badges.add(
                            ProjectedBadge(
                                key = "room_${item.id}",
                                itemId = item.id,
                                xPx = cPos.x,
                                yPx = cPos.y,
                                text = "Floor ${ProUnitFormatter.formatArea(rm.floorAreaSqMeters, settings.lengthUnit)}",
                                subText = "Net Walls ${ProUnitFormatter.formatArea(rm.netWallAreaSqMeters, settings.lengthUnit)} • H ${ProUnitFormatter.formatLength(rm.ceilingHeightMeters, settings)}",
                                accentColor = baseColor,
                                isSelected = selected
                            )
                        )
                    }
                }
            }
        }

        // 2. Live Elastic Draft Preview
        val draftColor = Color(settings.beamColor.hex.toInt())
        val reticle = uiState.reticleWorldPoint
        val draftPts = uiState.draftPoints

        if (uiState.draftPhase == DraftPhase.EXTRUDING_HEIGHT && draftPts.isNotEmpty()) {
            val h = uiState.liveExtrudedHeightMeters
            when (uiState.activeTool) {
                ArTool.HEIGHT -> {
                    val base = draftPts.first()
                    val top = base.copy(y = base.y + h)
                    addSegmentWithBadge(
                        projector, segs, badges, null, base, top, draftColor,
                        label = "H ${ProUnitFormatter.formatLength(abs(h), settings)}",
                        subLabel = null,
                        selected = true,
                        dashed = true,
                        keySuffix = "_draft_h",
                        showTicks = settings.showRulerTicks
                    )
                }
                ArTool.BOX_VOLUME, ArTool.EXTRUDED_POLY_VOLUME, ArTool.ROOM_PLAN -> {
                    val topPts = draftPts.map { it.copy(y = it.y + h) }
                    addPolygonOverlay(projector, fills, segs, draftPts, draftColor, showTicks = false)
                    addPolygonOverlay(projector, fills, segs, topPts, draftColor, dashed = true, showTicks = false)
                    for (i in draftPts.indices) {
                        addProjectedSegmentOnly(projector, segs, draftPts[i], topPts[i], draftColor, dashed = true, showTicks = i == 0)
                    }
                }
                ArTool.CYLINDER_VOLUME -> if (draftPts.size >= 2) {
                    val baseRing = SpatialGeometryEngine.sampleCirclePoints3D(draftPts[0], draftPts[1], Vector3D.UP, 28)
                    val topRing = baseRing.map { it.copy(y = it.y + h) }
                    addPolygonOverlay(projector, fills, segs, baseRing, draftColor, showTicks = false)
                    addPolygonOverlay(projector, fills, segs, topRing, draftColor, dashed = true, showTicks = false)
                }
                else -> Unit
            }
        } else if (draftPts.isNotEmpty() && reticle != null) {
            when (uiState.activeTool) {
                ArTool.RECTANGLE, ArTool.BOX_VOLUME -> {
                    if (draftPts.size == 1) {
                        addSegmentWithBadge(
                            projector, segs, badges, null, draftPts[0], reticle, draftColor,
                            label = ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(draftPts[0], reticle), settings),
                            subLabel = null, selected = true, dashed = true, keySuffix = "_draft_r1",
                            showTicks = settings.showRulerTicks
                        )
                    } else if (draftPts.size >= 2) {
                        val corners = SpatialGeometryEngine.buildOrthogonalRectangle(
                            draftPts[0], draftPts[1], reticle, uiState.draftPlaneNormal
                        )
                        addPolygonOverlay(projector, fills, segs, corners, draftColor, dashed = true, showTicks = false)
                    }
                }
                ArTool.CIRCLE, ArTool.CYLINDER_VOLUME -> {
                    val ring = SpatialGeometryEngine.sampleCirclePoints3D(
                        draftPts[0], reticle, uiState.draftPlaneNormal, 32
                    )
                    addPolygonOverlay(projector, fills, segs, ring, draftColor, dashed = true, showTicks = false)
                    addSegmentWithBadge(
                        projector, segs, badges, null, draftPts[0], reticle, draftColor,
                        label = "r ${ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(draftPts[0], reticle), settings)}",
                        subLabel = null, selected = true, dashed = true, keySuffix = "_draft_cr",
                        showTicks = false
                    )
                }
                else -> {
                    for (i in 0 until draftPts.size - 1) {
                        addProjectedSegmentOnly(projector, segs, draftPts[i], draftPts[i + 1], draftColor, showTicks = settings.showRulerTicks)
                    }
                    val last = draftPts.last()
                    addSegmentWithBadge(
                        projector, segs, badges, null, last, reticle, draftColor,
                        label = ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(last, reticle), settings),
                        subLabel = null, selected = true, dashed = true, keySuffix = "_draft_live",
                        showTicks = settings.showRulerTicks
                    )
                    if ((uiState.activeTool == ArTool.POLYGON_AREA ||
                            uiState.activeTool == ArTool.EXTRUDED_POLY_VOLUME ||
                            uiState.activeTool == ArTool.ROOM_PLAN) && draftPts.size >= 2
                    ) {
                        addPolygonOverlay(projector, fills, segs, draftPts + reticle, draftColor, dashed = true, showTicks = false)
                    }
                }
            }
        }

        return OverlayRenderData(fills, segs, pins, badges)
    }

    private fun addProjectedSegmentOnly(
        projector: WorldScreenProjector,
        segs: MutableList<ProjectedSegment2D>,
        a: Point3D,
        b: Point3D,
        color: Color,
        dashed: Boolean = false,
        showTicks: Boolean = true
    ) {
        val pa = projector.project(a) ?: return
        val pb = projector.project(b) ?: return
        segs.add(ProjectedSegment2D(pa, pb, a, b, color, dashed, showTicks))
    }

    private fun addSegmentWithBadge(
        projector: WorldScreenProjector,
        segs: MutableList<ProjectedSegment2D>,
        badges: MutableList<ProjectedBadge>,
        itemId: String?,
        a: Point3D,
        b: Point3D,
        color: Color,
        label: String,
        subLabel: String?,
        selected: Boolean,
        dashed: Boolean = false,
        keySuffix: String = "",
        showTicks: Boolean = true
    ) {
        val pa = projector.project(a) ?: return
        val pb = projector.project(b) ?: return
        segs.add(ProjectedSegment2D(pa, pb, a, b, color, dashed, showTicks))
        badges.add(
            ProjectedBadge(
                key = "seg_${itemId ?: "draft"}$keySuffix",
                itemId = itemId,
                xPx = (pa.x + pb.x) * 0.5f,
                yPx = (pa.y + pb.y) * 0.5f,
                text = label,
                subText = subLabel,
                accentColor = color,
                isSelected = selected
            )
        )
    }

    private fun addSegmentMidBadge(
        projector: WorldScreenProjector,
        badges: MutableList<ProjectedBadge>,
        itemId: String,
        badgeKey: String,
        a: Point3D,
        b: Point3D,
        label: String,
        color: Color,
        selected: Boolean
    ) {
        val pa = projector.project(a) ?: return
        val pb = projector.project(b) ?: return
        badges.add(
            ProjectedBadge(
                key = badgeKey,
                itemId = itemId,
                xPx = (pa.x + pb.x) * 0.5f,
                yPx = (pa.y + pb.y) * 0.5f,
                text = label,
                accentColor = color,
                isSelected = selected
            )
        )
    }

    private fun addPolygonOverlay(
        projector: WorldScreenProjector,
        fills: MutableList<ProjectedPolygonFill2D>,
        segs: MutableList<ProjectedSegment2D>,
        pts3D: List<Point3D>,
        color: Color,
        showTicks: Boolean,
        dashed: Boolean = false
    ) {
        if (pts3D.size < 3) return
        val pts2D = pts3D.mapNotNull { projector.project(it) }
        if (pts2D.size == pts3D.size) {
            fills.add(ProjectedPolygonFill2D(pts2D, color.copy(alpha = 0.16f)))
        }
        for (i in pts3D.indices) {
            val a = pts3D[i]
            val b = pts3D[(i + 1) % pts3D.size]
            addProjectedSegmentOnly(projector, segs, a, b, color, dashed = dashed, showTicks = showTicks)
        }
    }

    private fun centroid2D(projector: WorldScreenProjector, pts: List<Point3D>): Offset? {
        if (pts.isEmpty()) return null
        return projector.project(centroid3D(pts))
    }

    private fun centroid3D(pts: List<Point3D>): Point3D {
        val n = pts.size.coerceAtLeast(1)
        return Point3D(
            x = pts.sumOf { it.x.toDouble() }.toFloat() / n,
            y = pts.sumOf { it.y.toDouble() }.toFloat() / n,
            z = pts.sumOf { it.z.toDouble() }.toFloat() / n
        )
    }
}

@Composable
fun ArOverlay2DCanvas(
    projector: WorldScreenProjector?,
    uiState: ArStudioUiState,
    onSelectBadgeItem: (String) -> Unit,
    onStartPinDrag: (itemId: String, pointId: String, screenX: Float, screenY: Float) -> Unit,
    onDragPin: (screenX: Float, screenY: Float) -> Unit,
    onStopPinDrag: () -> Unit,
    modifier: Modifier = Modifier
) {
    val renderData = remember(
        projector,
        uiState.sceneItems,
        uiState.selectedItemId,
        uiState.draftPoints,
        uiState.draftPhase,
        uiState.liveExtrudedHeightMeters,
        uiState.reticleWorldPoint,
        uiState.settings
    ) {
        ArOverlayGeometryBuilder.build(projector, uiState)
    }

    Box(
        modifier = modifier.pointerInput(renderData.pins) {
            val hitRadiusPx = 44.dp.toPx()
            detectDragGestures(
                onDragStart = { down ->
                    val hit = renderData.pins.minByOrNull { pin ->
                        hypot((pin.screenPos.x - down.x).toDouble(), (pin.screenPos.y - down.y).toDouble())
                    }?.takeIf { pin ->
                        hypot((pin.screenPos.x - down.x).toDouble(), (pin.screenPos.y - down.y).toDouble()) <= hitRadiusPx
                    }
                    if (hit != null) {
                        onStartPinDrag(hit.itemId, hit.pointId, down.x, down.y)
                    }
                },
                onDrag = { change, _ ->
                    change.consume()
                    onDragPin(change.position.x, change.position.y)
                },
                onDragEnd = onStopPinDrag,
                onDragCancel = onStopPinDrag
            )
        }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            // 1. Translucent 2D/3D shape faces
            renderData.polygonFills.forEach { poly ->
                if (poly.screenVertices.size >= 3) {
                    val path = Path().apply {
                        moveTo(poly.screenVertices[0].x, poly.screenVertices[0].y)
                        for (i in 1 until poly.screenVertices.size) {
                            lineTo(poly.screenVertices[i].x, poly.screenVertices[i].y)
                        }
                        close()
                    }
                    drawPath(path, color = poly.fillColor)
                }
            }

            // 2. Crisp glowing tape beams + perspective-accurate 3D ruler tick marks
            renderData.segments.forEach { seg ->
                drawLine(
                    color = seg.color.copy(alpha = 0.32f),
                    start = seg.startPx,
                    end = seg.endPx,
                    strokeWidth = 14f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = seg.color,
                    start = seg.startPx,
                    end = seg.endPx,
                    strokeWidth = 5.5f,
                    cap = StrokeCap.Round,
                    pathEffect = if (seg.dashed) PathEffect.dashPathEffect(floatArrayOf(16f, 12f)) else null
                )

                if (seg.drawTicks && projector != null) {
                    drawPerspectiveRulerTicks(projector, seg, uiState.settings)
                }
            }

            // 3. Pin handles
            renderData.pins.forEach { pin ->
                drawCircle(
                    color = pin.color.copy(alpha = 0.35f),
                    radius = if (pin.isSelected) 20f else 14f,
                    center = pin.screenPos
                )
                drawCircle(
                    color = pin.color,
                    radius = if (pin.isSelected) 11f else 8.5f,
                    center = pin.screenPos
                )
                drawCircle(
                    color = Color.White,
                    radius = 4f,
                    center = pin.screenPos
                )
            }

            // 4. Center screen subtle aiming reticle ring
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val reticleAccent = when {
                uiState.reticleWorldPoint == null -> Color.White.copy(alpha = 0.45f)
                uiState.activeSnapType != SnapType.NONE -> RulerEmerald
                else -> Color(uiState.settings.beamColor.hex.toInt())
            }
            drawCircle(
                color = reticleAccent,
                radius = 22f,
                center = center,
                style = Stroke(width = 2.5f)
            )
            drawCircle(
                color = Color.White,
                radius = 3.5f,
                center = center
            )
        }

        // 5. Pixel-accurate floating dimension badges
        renderData.badges.forEach { badge ->
            var badgeSize by remember(badge.key) { mutableStateOf(IntSize.Zero) }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = RulerGlassSurface.copy(alpha = 0.92f),
                border = BorderStroke(
                    width = if (badge.isSelected) 1.5.dp else 1.dp,
                    color = badge.accentColor.copy(alpha = if (badge.isSelected) 1f else 0.75f)
                ),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .onSizeChanged { badgeSize = it }
                    .offset {
                        IntOffset(
                            x = (badge.xPx - badgeSize.width * 0.5f).roundToInt(),
                            y = (badge.yPx - badgeSize.height * 0.5f - 18f).roundToInt()
                        )
                    }
                    .then(
                        if (badge.itemId != null) {
                            Modifier.clickable { onSelectBadgeItem(badge.itemId) }
                        } else Modifier
                    )
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badge.text,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (!badge.subText.isNullOrBlank()) {
                        Text(
                            text = badge.subText,
                            color = badge.accentColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawPerspectiveRulerTicks(
    projector: WorldScreenProjector,
    seg: ProjectedSegment2D,
    settings: UserSettings
) {
    val lenM = SpatialGeometryEngine.distance(seg.start3D, seg.end3D)
    val pxSpan = hypot(
        (seg.endPx.x - seg.startPx.x).toDouble(),
        (seg.endPx.y - seg.startPx.y).toDouble()
    ).toFloat()
    if (lenM < 0.03f || pxSpan < 48f) return

    val spec = ProUnitFormatter.tickSpacingForSegment(lenM, settings.lengthUnit)
    val maxTicks = 80
    val step = maxOf(spec.minorStepMeters, lenM / maxTicks)

    // Perpendicular 2D screen normal
    val nx = -(seg.endPx.y - seg.startPx.y) / pxSpan
    val ny = (seg.endPx.x - seg.startPx.x) / pxSpan

    var d = step
    var idx = 1
    while (d < lenM - step * 0.35f && idx <= maxTicks) {
        val t = d / lenM
        val pt3D = Point3D(
            x = seg.start3D.x + (seg.end3D.x - seg.start3D.x) * t,
            y = seg.start3D.y + (seg.end3D.y - seg.start3D.y) * t,
            z = seg.start3D.z + (seg.end3D.z - seg.start3D.z) * t
        )
        val p2D = projector.project(pt3D)
        if (p2D != null) {
            val isMajor = abs((d % spec.majorStepMeters)) < step * 0.35f ||
                abs((d % spec.majorStepMeters) - spec.majorStepMeters) < step * 0.35f
            val halfTick = if (isMajor) 9f else 5f
            drawLine(
                color = Color.White.copy(alpha = if (isMajor) 0.92f else 0.65f),
                start = Offset(p2D.x - nx * halfTick, p2D.y - ny * halfTick),
                end = Offset(p2D.x + nx * halfTick, p2D.y + ny * halfTick),
                strokeWidth = if (isMajor) 2.2f else 1.4f,
                cap = StrokeCap.Round
            )
        }
        d += step
        idx++
    }
}

/**
 * Corner precision loupe displayed during pin dragging or fine aiming.
 */
@Composable
fun PrecisionCornerLoupe(
    uiState: ArStudioUiState,
    modifier: Modifier = Modifier
) {
    val active = uiState.settings.zoomLoupeEnabled &&
        (uiState.draggingItemAndPoint != null || uiState.draftPoints.isNotEmpty() || uiState.activeSnapType != SnapType.NONE)
    if (!active) return

    val accent = if (uiState.activeSnapType != SnapType.NONE) RulerEmerald else RulerOrange
    Surface(
        shape = CircleShape,
        color = RulerObsidian.copy(alpha = 0.88f),
        border = BorderStroke(2.dp, accent),
        shadowElevation = 8.dp,
        modifier = modifier.size(94.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val step = size.width / 6f
                for (i in 1..5) {
                    val pos = i * step
                    drawLine(RulerGlassBorder, Offset(pos, 0f), Offset(pos, size.height), 1f)
                    drawLine(RulerGlassBorder, Offset(0f, pos), Offset(size.width, pos), 1f)
                }
                drawCircle(accent.copy(alpha = 0.35f), radius = 18f, center = c, style = Stroke(2f))
                drawLine(accent, Offset(c.x - 28f, c.y), Offset(c.x + 28f, c.y), 2f)
                drawLine(accent, Offset(c.x, c.y - 28f), Offset(c.x, c.y + 28f), 2f)
                drawCircle(Color.White, radius = 3.5f, center = c)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(RulerGlassSurface)
                    .border(0.5.dp, accent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = if (uiState.activeSnapType != SnapType.NONE) uiState.activeSnapType.label else "FINE AIM",
                    color = accent,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Captures the raw AR SurfaceView (without UI buttons) via PixelCopy and composites
 * crisp measurement beams, ticks, and dimension badges onto the saved PNG file.
 */
object CleanArSnapshotCapturer {

    suspend fun captureCleanSnapshot(
        activity: Activity,
        projector: WorldScreenProjector?,
        uiState: ArStudioUiState,
        outputDir: File
    ): String? {
        val rootView = activity.window?.decorView as? ViewGroup ?: return null
        val surfaceView = findFirstSurfaceView(rootView)

        val rawBitmap = if (surfaceView != null && surfaceView.width > 0 && surfaceView.height > 0) {
            copySurfaceView(surfaceView)
        } else {
            copyWindow(activity)
        } ?: return null

        // Composite clean dimension overlays onto raw AR camera + 3D render frame
        val canvas = android.graphics.Canvas(rawBitmap)
        val renderData = ArOverlayGeometryBuilder.build(projector, uiState)

        val pillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(225, 15, 23, 42)
            style = android.graphics.Paint.Style.FILL
        }
        val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 3f
        }
        val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 30f
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }

        for (seg in renderData.segments) {
            val linePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(
                    240,
                    (seg.color.red * 255).roundToInt(),
                    (seg.color.green * 255).roundToInt(),
                    (seg.color.blue * 255).roundToInt()
                )
                strokeWidth = 6f
                strokeCap = android.graphics.Paint.Cap.ROUND
            }
            canvas.drawLine(seg.startPx.x, seg.startPx.y, seg.endPx.x, seg.endPx.y, linePaint)
        }

        for (badge in renderData.badges) {
            val tw = textPaint.measureText(badge.text)
            val halfW = tw * 0.5f + 22f
            val rect = android.graphics.RectF(
                badge.xPx - halfW,
                badge.yPx - 54f,
                badge.xPx + halfW,
                badge.yPx - 10f
            )
            borderPaint.color = android.graphics.Color.argb(
                255,
                (badge.accentColor.red * 255).roundToInt(),
                (badge.accentColor.green * 255).roundToInt(),
                (badge.accentColor.blue * 255).roundToInt()
            )
            canvas.drawRoundRect(rect, 18f, 18f, pillPaint)
            canvas.drawRoundRect(rect, 18f, 18f, borderPaint)
            canvas.drawText(badge.text, badge.xPx, badge.yPx - 22f, textPaint)
        }

        outputDir.mkdirs()
        val outFile = File(outputDir, "ar_snap_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { out ->
            rawBitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        rawBitmap.recycle()
        return outFile.absolutePath
    }

    private fun findFirstSurfaceView(view: View): SurfaceView? {
        if (view is SurfaceView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findFirstSurfaceView(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private suspend fun copySurfaceView(surfaceView: SurfaceView): Bitmap? = suspendCoroutine { cont ->
        val bmp = Bitmap.createBitmap(surfaceView.width, surfaceView.height, Bitmap.Config.ARGB_8888)
        runCatching {
            PixelCopy.request(surfaceView, bmp, { result ->
                if (result == PixelCopy.SUCCESS) cont.resume(bmp)
                else {
                    bmp.recycle()
                    cont.resume(null)
                }
            }, Handler(Looper.getMainLooper()))
        }.onFailure {
            bmp.recycle()
            cont.resume(null)
        }
    }

    private suspend fun copyWindow(activity: Activity): Bitmap? = suspendCoroutine { cont ->
        val decor = activity.window?.decorView ?: run {
            cont.resume(null)
            return@suspendCoroutine
        }
        val bmp = Bitmap.createBitmap(
            decor.width.coerceAtLeast(1),
            decor.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        runCatching {
            PixelCopy.request(activity.window, bmp, { result ->
                if (result == PixelCopy.SUCCESS) cont.resume(bmp)
                else {
                    bmp.recycle()
                    cont.resume(null)
                }
            }, Handler(Looper.getMainLooper()))
        }.onFailure {
            bmp.recycle()
            cont.resume(null)
        }
    }
}
