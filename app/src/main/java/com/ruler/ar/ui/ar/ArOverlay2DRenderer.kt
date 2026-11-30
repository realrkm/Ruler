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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Size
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
import com.ruler.ar.domain.math.AutoDimensionSolver
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.ArTool
import com.ruler.ar.domain.model.AutoScannedWall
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
import com.ruler.ar.ui.theme.RulerSummaryViolet
import com.ruler.ar.ui.theme.RulerTapeYellow
import com.ruler.ar.ui.theme.RulerWallScanBlue
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class BadgePillTheme {
    EDGE_YELLOW,
    DARK_GLASS
}

data class ProjectedBadge(
    val key: String,
    val itemId: String?,
    val xPx: Float,
    val yPx: Float,
    val text: String,
    val pillTheme: BadgePillTheme = BadgePillTheme.EDGE_YELLOW,
    val showInlineDelete: Boolean = false
)

/**
 * Stacked Violet-Indigo `P=`, `S=`, `H=`, `V=` + `🗑` summary block matching AR Ruler 3D videos.
 */
data class ProjectedSummaryStack(
    val key: String,
    val itemId: String?, // non-null for pinned scene items (enables 🗑 button)
    val anchorXPx: Float,
    val anchorYPx: Float,
    val lines: List<String>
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
        if (ndcX < -1.8f || ndcX > 1.8f || ndcY < -1.8f || ndcY > 1.8f) return null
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
        val badges: List<ProjectedBadge>,
        val summaryStacks: List<ProjectedSummaryStack>
    )

    fun build(
        projector: WorldScreenProjector?,
        uiState: ArStudioUiState
    ): OverlayRenderData {
        if (projector == null) {
            return OverlayRenderData(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        }

        val fills = mutableListOf<ProjectedPolygonFill2D>()
        val segs = mutableListOf<ProjectedSegment2D>()
        val pins = mutableListOf<DraggablePin2D>()
        val badges = mutableListOf<ProjectedBadge>()
        val stacks = mutableListOf<ProjectedSummaryStack>()
        val settings = uiState.settings

        // 1. Committed Scene Items
        for (item in uiState.sceneItems) {
            val selected = item.id == uiState.selectedItemId
            val baseColor = if (selected) RulerEmerald else Color(item.colorHex.toInt())
            appendSceneItemOverlay(
                projector = projector,
                item = item,
                isCommitted = true,
                selected = selected,
                baseColor = baseColor,
                settings = settings,
                fills = fills,
                segs = segs,
                pins = pins,
                badges = badges,
                stacks = stacks
            )
        }

        // 2. Zero-Tap Live Auto-Detected 3D Object Overlay (appears automatically without clicking!)
        val autoObj = uiState.liveAutoObject
        if (uiState.activeTool == ArTool.AUTO_OBJECT && autoObj != null) {
            val autoColor = Color(settings.beamColor.hex.toInt())
            appendSceneItemOverlay(
                projector = projector,
                item = autoObj.previewItem,
                isCommitted = false,
                selected = false,
                baseColor = autoColor,
                settings = settings,
                fills = fills,
                segs = segs,
                pins = pins,
                badges = badges,
                stacks = stacks
            )
        }

        // 3. Live Manual / Smooth / Extrusion Draft Preview
        val draftColor = Color(settings.beamColor.hex.toInt())
        val reticle = uiState.reticleWorldPoint
        val draftPts = uiState.draftPoints

        if (uiState.draftPhase == DraftPhase.EXTRUDING_HEIGHT && draftPts.isNotEmpty()) {
            val h = uiState.liveExtrudedHeightMeters
            when (uiState.activeTool) {
                ArTool.HEIGHT -> {
                    val base = draftPts.first()
                    val top = base.copy(y = base.y + h)
                    addSegmentWithYellowBadge(
                        projector, segs, badges, null, base, top, draftColor,
                        label = ProUnitFormatter.formatLength(abs(h), settings),
                        dashed = true, keySuffix = "_draft_h", showTicks = settings.showRulerTicks
                    )
                }
                ArTool.BOX_VOLUME -> if (draftPts.size >= 4) {
                    val draftBox = SceneItem.BoxVolume(baseCorners = draftPts, heightMeters = abs(h), colorHex = settings.beamColor.hex)
                    appendSceneItemOverlay(projector, draftBox, false, false, draftColor, settings, fills, segs, pins, badges, stacks)
                }
                ArTool.CYLINDER_VOLUME -> if (draftPts.size >= 2) {
                    val draftCyl = SceneItem.CylinderVolume(center = draftPts[0], edgePoint = draftPts[1], heightMeters = abs(h), colorHex = settings.beamColor.hex)
                    appendSceneItemOverlay(projector, draftCyl, false, false, draftColor, settings, fills, segs, pins, badges, stacks)
                }
                ArTool.EXTRUDED_POLY_VOLUME, ArTool.ROOM_PLAN -> if (draftPts.size >= 3) {
                    val draftVol = SceneItem.ExtrudedPolygonVolume(baseVertices = draftPts, heightMeters = abs(h), colorHex = settings.beamColor.hex)
                    appendSceneItemOverlay(projector, draftVol, false, false, draftColor, settings, fills, segs, pins, badges, stacks)
                }
                else -> Unit
            }
        } else if (draftPts.isNotEmpty() && reticle != null) {
            when (uiState.activeTool) {
                ArTool.RECTANGLE, ArTool.BOX_VOLUME -> {
                    if (draftPts.size == 1) {
                        addSegmentWithYellowBadge(
                            projector, segs, badges, null, draftPts[0], reticle, draftColor,
                            label = ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(draftPts[0], reticle), settings),
                            dashed = true, keySuffix = "_dr1", showTicks = settings.showRulerTicks
                        )
                    } else {
                        val corners = SpatialGeometryEngine.buildOrthogonalRectangle(
                            draftPts[0], draftPts[1], reticle, uiState.draftPlaneNormal
                        )
                        val draftRect = SceneItem.Rectangle(corners = corners, planeNormal = uiState.draftPlaneNormal)
                        appendSceneItemOverlay(projector, draftRect, false, false, draftColor, settings, fills, segs, pins, badges, stacks)
                    }
                }
                ArTool.CIRCLE, ArTool.CYLINDER_VOLUME -> {
                    val draftCirc = SceneItem.Circle(center = draftPts[0], edgePoint = reticle, planeNormal = uiState.draftPlaneNormal)
                    appendSceneItemOverlay(projector, draftCirc, false, false, draftColor, settings, fills, segs, pins, badges, stacks)
                }
                else -> {
                    for (i in 0 until draftPts.size - 1) {
                        addProjectedSegmentOnly(projector, segs, draftPts[i], draftPts[i + 1], draftColor, showTicks = settings.showRulerTicks)
                    }
                    val last = draftPts.last()
                    addSegmentWithYellowBadge(
                        projector, segs, badges, null, last, reticle, draftColor,
                        label = ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(last, reticle), settings),
                        dashed = true, keySuffix = "_dr_live", showTicks = settings.showRulerTicks
                    )
                    if ((uiState.activeTool == ArTool.POLYGON_AREA ||
                            uiState.activeTool == ArTool.POLY_SMOOTH ||
                            uiState.activeTool == ArTool.EXTRUDED_POLY_VOLUME ||
                            uiState.activeTool == ArTool.ROOM_PLAN) && draftPts.size >= 2
                    ) {
                        addPolygonOverlay(projector, fills, segs, draftPts + reticle, draftColor, showTicks = false, dashed = true)
                    }
                }
            }
        } else if (uiState.activeTool != ArTool.AUTO_OBJECT && reticle != null) {
            // Subtle zero-length readiness pill next to reticle before first point (`0.00m` in videos)
            projector.project(reticle)?.let { rPos ->
                badges.add(
                    ProjectedBadge(
                        key = "reticle_ready",
                        itemId = null,
                        xPx = rPos.x + 42f,
                        yPx = rPos.y - 12f,
                        text = ProUnitFormatter.formatLength(0f, settings)
                    )
                )
            }
        }

        return OverlayRenderData(fills, segs, pins, badges, stacks)
    }

    private fun appendSceneItemOverlay(
        projector: WorldScreenProjector,
        item: SceneItem,
        isCommitted: Boolean,
        selected: Boolean,
        baseColor: Color,
        settings: UserSettings,
        fills: MutableList<ProjectedPolygonFill2D>,
        segs: MutableList<ProjectedSegment2D>,
        pins: MutableList<DraggablePin2D>,
        badges: MutableList<ProjectedBadge>,
        stacks: MutableList<ProjectedSummaryStack>
    ) {
        val committedId = if (isCommitted) item.id else null

        item.anchorPoints().forEach { pt ->
            projector.project(pt)?.let { pos ->
                pins.add(DraggablePin2D(item.id, pt.id, pos, baseColor, selected))
            }
        }

        when (item) {
            is SceneItem.Line -> {
                addSegmentWithYellowBadge(
                    projector, segs, badges, committedId, item.start, item.end, baseColor,
                    label = ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(item.start, item.end), settings),
                    showInlineDelete = isCommitted,
                    showTicks = settings.showRulerTicks
                )
            }
            is SceneItem.RangefinderPin -> {
                addSegmentWithYellowBadge(
                    projector, segs, badges, committedId, item.cameraOrigin, item.targetPoint, RulerCyan,
                    label = ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(item.cameraOrigin, item.targetPoint), settings),
                    showInlineDelete = isCommitted,
                    showTicks = false
                )
            }
            is SceneItem.Height -> {
                addSegmentWithYellowBadge(
                    projector, segs, badges, committedId, item.basePoint, item.topPoint, baseColor,
                    label = ProUnitFormatter.formatLength(SpatialGeometryEngine.verticalHeight(item.basePoint, item.topPoint), settings),
                    showInlineDelete = isCommitted,
                    showTicks = settings.showRulerTicks
                )
            }
            is SceneItem.Polyline -> {
                for (i in 0 until item.points.size - 1) {
                    val a = item.points[i]
                    val b = item.points[i + 1]
                    addSegmentWithYellowBadge(
                        projector, segs, badges, committedId, a, b, baseColor,
                        label = ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(a, b), settings),
                        keySuffix = "_$i",
                        showInlineDelete = isCommitted && i == item.points.size - 2,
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
                            itemId = committedId,
                            xPx = vPos.x,
                            yPx = vPos.y - 36f,
                            text = ProUnitFormatter.formatAngle(deg),
                            showInlineDelete = isCommitted
                        )
                    )
                }
            }
            is SceneItem.Rectangle -> {
                addPolygonOverlay(projector, fills, segs, item.corners, baseColor, settings.showRulerTicks)
                // Show yellow edge capsules on all 4 rectangle edges (just like 80cm x 102cm in yt_hq.jpg & vid_2.mp4!)
                for (i in item.corners.indices) {
                    val a = item.corners[i]
                    val b = item.corners[(i + 1) % item.corners.size]
                    addEdgeMidYellowBadge(
                        projector, badges, committedId, "${item.id}_re$i", a, b,
                        ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(a, b), settings)
                    )
                }
                appendSummaryStackForShape(projector, stacks, item, committedId, item.corners.lastOrNull(), settings)
            }
            is SceneItem.Circle -> {
                val ring = SpatialGeometryEngine.sampleCirclePoints3D(item.center, item.edgePoint, item.planeNormal, 36)
                addPolygonOverlay(projector, fills, segs, ring, baseColor, showTicks = false)
                addSegmentWithYellowBadge(
                    projector, segs, badges, committedId, item.center, item.edgePoint, baseColor,
                    label = ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(item.center, item.edgePoint), settings),
                    showTicks = false
                )
                appendSummaryStackForShape(projector, stacks, item, committedId, item.edgePoint, settings)
            }
            is SceneItem.PolygonArea -> {
                addPolygonOverlay(projector, fills, segs, item.vertices, baseColor, settings.showRulerTicks)
                for (i in item.vertices.indices) {
                    val a = item.vertices[i]
                    val b = item.vertices[(i + 1) % item.vertices.size]
                    addEdgeMidYellowBadge(
                        projector, badges, committedId, "${item.id}_pe$i", a, b,
                        ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(a, b), settings)
                    )
                }
                appendSummaryStackForShape(projector, stacks, item, committedId, item.vertices.lastOrNull(), settings)
            }
            is SceneItem.BoxVolume -> {
                val topCorners = item.baseCorners.map { it.copy(y = it.y + item.heightMeters) }
                // Shaded translucent side & top faces matching AR Ruler 3D golden volume box
                addPolygonOverlay(projector, fills, segs, item.baseCorners, baseColor, showTicks = false)
                addPolygonOverlay(projector, fills, segs, topCorners, baseColor, showTicks = false)
                for (i in item.baseCorners.indices) {
                    val next = (i + 1) % item.baseCorners.size
                    val sideQuad = listOf(item.baseCorners[i], item.baseCorners[next], topCorners[next], topCorners[i])
                    val pts2D = sideQuad.mapNotNull { projector.project(it) }
                    if (pts2D.size == 4) {
                        fills.add(ProjectedPolygonFill2D(pts2D, baseColor.copy(alpha = 0.10f)))
                    }
                    addProjectedSegmentOnly(projector, segs, item.baseCorners[i], topCorners[i], baseColor, showTicks = false)
                }

                // Yellow edge capsules along all 4 top rim edges + 1 vertical height edge (matches real_pin_2.jpg & vid_2.mp4!)
                for (i in topCorners.indices) {
                    val a = topCorners[i]
                    val b = topCorners[(i + 1) % topCorners.size]
                    addEdgeMidYellowBadge(
                        projector, badges, committedId, "${item.id}_bte$i", a, b,
                        ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(a, b), settings)
                    )
                }
                if (item.baseCorners.size >= 2) {
                    addEdgeMidYellowBadge(
                        projector, badges, committedId, "${item.id}_bh",
                        item.baseCorners[1], topCorners[1],
                        ProUnitFormatter.formatLength(item.heightMeters, settings)
                    )
                }
                val stackAnchor = SpatialGeometryEngine.midpoint(topCorners.first(), topCorners.getOrElse(1) { topCorners.first() })
                appendSummaryStackForShape(projector, stacks, item, committedId, stackAnchor, settings)
            }
            is SceneItem.CylinderVolume -> {
                val baseRing = SpatialGeometryEngine.sampleCirclePoints3D(item.center, item.edgePoint, Vector3D.UP, 36)
                val topRing = baseRing.map { it.copy(y = it.y + item.heightMeters) }
                val topCenter = item.center.copy(y = item.center.y + item.heightMeters)
                val topEdge = item.edgePoint.copy(y = item.edgePoint.y + item.heightMeters)

                addPolygonOverlay(projector, fills, segs, baseRing, baseColor, showTicks = false)
                addPolygonOverlay(projector, fills, segs, topRing, baseColor, showTicks = false)
                addProjectedSegmentOnly(projector, segs, item.center, item.edgePoint, baseColor, showTicks = false)
                addSegmentWithYellowBadge(
                    projector, segs, badges, committedId, topCenter, topEdge, baseColor,
                    label = ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(item.center, item.edgePoint), settings),
                    keySuffix = "_rad", showTicks = false
                )

                // 12 vertical generator ribs (matching real_pin_3.jpg & vid_3.mp4!)
                val step = (baseRing.size / 12).coerceAtLeast(1)
                for (i in baseRing.indices step step) {
                    addProjectedSegmentOnly(projector, segs, baseRing[i], topRing[i], baseColor, showTicks = false)
                }

                val stackAnchor = topRing.firstOrNull()?.let { it.copy(y = item.center.y + item.heightMeters * 0.65f) } ?: topCenter
                appendSummaryStackForShape(projector, stacks, item, committedId, stackAnchor, settings)
            }
            is SceneItem.ExtrudedPolygonVolume -> {
                val topPts = item.baseVertices.map { it.copy(y = it.y + item.heightMeters) }
                addPolygonOverlay(projector, fills, segs, item.baseVertices, baseColor, showTicks = false)
                addPolygonOverlay(projector, fills, segs, topPts, baseColor, showTicks = false)
                for (i in item.baseVertices.indices) {
                    addProjectedSegmentOnly(projector, segs, item.baseVertices[i], topPts[i], baseColor, showTicks = false)
                }
                appendSummaryStackForShape(projector, stacks, item, committedId, topPts.firstOrNull(), settings)
            }
            is SceneItem.RoomPlan -> {
                val topPts = item.floorCorners.map { it.copy(y = it.y + item.ceilingHeightMeters) }
                addPolygonOverlay(projector, fills, segs, item.floorCorners, baseColor, showTicks = false)
                addPolygonOverlay(projector, fills, segs, topPts, baseColor, showTicks = false)
                for (i in item.floorCorners.indices) {
                    val a = item.floorCorners[i]
                    val b = item.floorCorners[(i + 1) % item.floorCorners.size]
                    addProjectedSegmentOnly(projector, segs, a, topPts[i], baseColor, showTicks = false)
                    addEdgeMidYellowBadge(
                        projector, badges, committedId, "${item.id}_rw$i", a, b,
                        ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(a, b), settings)
                    )
                }
                appendSummaryStackForShape(projector, stacks, item, committedId, centroid3D(item.floorCorners), settings)
            }
        }
    }

    private fun appendSummaryStackForShape(
        projector: WorldScreenProjector,
        stacks: MutableList<ProjectedSummaryStack>,
        item: SceneItem,
        committedId: String?,
        anchor3D: Point3D?,
        settings: UserSettings
    ) {
        val anchor = anchor3D ?: return
        val pos = projector.project(anchor) ?: return
        val telemetry = AutoDimensionSolver.computeTelemetry(item) ?: return

        val lines = buildList {
            add("P=${ProUnitFormatter.formatLength(telemetry.perimeterMeters, settings)}")
            add("S=${ProUnitFormatter.formatArea(telemetry.surfaceAreaSqMeters, settings.lengthUnit)}")
            telemetry.heightMeters?.let { h ->
                add("H=${ProUnitFormatter.formatLength(h, settings)}")
            }
            telemetry.volumeCubicMeters?.let { v ->
                add("V=${ProUnitFormatter.formatVolume(v, settings.volumeUnit)}")
            }
        }
        stacks.add(
            ProjectedSummaryStack(
                key = "stack_${item.id}",
                itemId = committedId,
                anchorXPx = pos.x,
                anchorYPx = pos.y + 32f,
                lines = lines
            )
        )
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

    private fun addSegmentWithYellowBadge(
        projector: WorldScreenProjector,
        segs: MutableList<ProjectedSegment2D>,
        badges: MutableList<ProjectedBadge>,
        itemId: String?,
        a: Point3D,
        b: Point3D,
        color: Color,
        label: String,
        dashed: Boolean = false,
        keySuffix: String = "",
        showInlineDelete: Boolean = false,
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
                showInlineDelete = showInlineDelete
            )
        )
    }

    private fun addEdgeMidYellowBadge(
        projector: WorldScreenProjector,
        badges: MutableList<ProjectedBadge>,
        itemId: String?,
        badgeKey: String,
        a: Point3D,
        b: Point3D,
        label: String
    ) {
        val pa = projector.project(a) ?: return
        val pb = projector.project(b) ?: return
        if (hypot((pb.x - pa.x).toDouble(), (pb.y - pa.y).toDouble()) < 34.0) return
        badges.add(
            ProjectedBadge(
                key = badgeKey,
                itemId = itemId,
                xPx = (pa.x + pb.x) * 0.5f,
                yPx = (pa.y + pb.y) * 0.5f,
                text = label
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

    private fun centroid3D(pts: List<Point3D>): Point3D {
        if (pts.isEmpty()) return Point3D(0f, 0f, 0f)
        val n = pts.size.toFloat()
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
    onDeleteBadgeItem: (String) -> Unit,
    onStartPinDrag: (itemId: String, pointId: String, screenX: Float, screenY: Float) -> Unit,
    onDragPin: (screenX: Float, screenY: Float) -> Unit,
    onStopPinDrag: () -> Unit,
    modifier: Modifier = Modifier
) {
    val renderData = remember(
        projector,
        uiState.sceneItems,
        uiState.liveAutoObject,
        uiState.selectedItemId,
        uiState.activeTool,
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
            // 0. Blue Architectural Wall Grid Overlay during Auto-Wall Room Scan (matches vid_1.mp4!)
            if (uiState.activeTool == ArTool.ROOM_PLAN && projector != null) {
                drawAutoScannedWallGrids(projector, uiState.autoScannedWalls)
            }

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

            // 2. Crisp wireframe beams + perspective 3D graduation ticks
            renderData.segments.forEach { seg ->
                drawLine(
                    color = seg.color.copy(alpha = 0.28f),
                    start = seg.startPx,
                    end = seg.endPx,
                    strokeWidth = 10f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = seg.color,
                    start = seg.startPx,
                    end = seg.endPx,
                    strokeWidth = 4.2f,
                    cap = StrokeCap.Round,
                    pathEffect = if (seg.dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null
                )

                if (seg.drawTicks && projector != null) {
                    drawPerspectiveRulerTicks(projector, seg, uiState.settings)
                }
            }

            // 3. Golden/Emerald vertex dots
            renderData.pins.forEach { pin ->
                drawCircle(
                    color = pin.color,
                    radius = if (pin.isSelected) 11f else 7.5f,
                    center = pin.screenPos
                )
            }

            // 4. 4-Arc Broken White Surface Reticle + Dotted Surface Matrix (matches vid_2.mp4!)
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            if (uiState.reticleWorldPoint != null) {
                // Subtle dotted surface lock matrix
                val dotSpacing = 18f
                for (gy in -3..3) {
                    for (gx in -3..3) {
                        if (gx * gx + gy * gy in 3..14) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.28f),
                                radius = 1.6f,
                                center = Offset(center.x + gx * dotSpacing, center.y + gy * dotSpacing)
                            )
                        }
                    }
                }
            }
            val reticleR = 26f
            val arcColor = if (uiState.activeSnapType != SnapType.NONE) RulerEmerald else Color.White.copy(alpha = 0.90f)
            for (quadrant in 0..3) {
                drawArc(
                    color = arcColor,
                    startAngle = quadrant * 90f + 12f,
                    sweepAngle = 66f,
                    useCenter = false,
                    topLeft = Offset(center.x - reticleR, center.y - reticleR),
                    size = Size(reticleR * 2f, reticleR * 2f),
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                )
            }
            drawCircle(
                color = if (uiState.reticleWorldPoint != null) RulerTapeYellow else Color.White.copy(alpha = 0.6f),
                radius = 4.5f,
                center = center
            )
        }

        // 5. Vibrant Yellow Edge Dimension Capsules (with bold dark text, matching AR Ruler 3D videos!)
        renderData.badges.forEach { badge ->
            var badgeSize by remember(badge.key) { mutableStateOf(IntSize.Zero) }
            Surface(
                shape = RoundedCornerShape(50),
                color = RulerTapeYellow,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .onSizeChanged { badgeSize = it }
                    .offset {
                        IntOffset(
                            x = (badge.xPx - badgeSize.width * 0.5f).roundToInt(),
                            y = (badge.yPx - badgeSize.height * 0.5f).roundToInt()
                        )
                    }
                    .then(
                        if (badge.itemId != null) {
                            Modifier.clickable { onSelectBadgeItem(badge.itemId) }
                        } else Modifier
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badge.text,
                        color = Color(0xFF111827),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (badge.showInlineDelete && badge.itemId != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete",
                            tint = Color(0xFF111827),
                            modifier = Modifier
                                .size(13.dp)
                                .clickable { onDeleteBadgeItem(badge.itemId) }
                        )
                    }
                }
            }
        }

        // 6. Stacked Violet-Indigo `P=`, `S=`, `H=`, `V=` + `🗑` Summary Capsules (matches vid_2/3/4!)
        renderData.summaryStacks.forEach { stack ->
            var stackSize by remember(stack.key) { mutableStateOf(IntSize.Zero) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .onSizeChanged { stackSize = it }
                    .offset {
                        IntOffset(
                            x = (stack.anchorXPx - stackSize.width * 0.5f).roundToInt(),
                            y = stack.anchorYPx.roundToInt()
                        )
                    }
            ) {
                stack.lines.forEach { line ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = RulerSummaryViolet.copy(alpha = 0.92f),
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = line,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.5.dp)
                        )
                    }
                }
                if (stack.itemId != null) {
                    Surface(
                        shape = CircleShape,
                        color = RulerSummaryViolet.copy(alpha = 0.94f),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(28.dp)
                            .clickable { onDeleteBadgeItem(stack.itemId) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Remove Item",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawAutoScannedWallGrids(
    projector: WorldScreenProjector,
    walls: List<AutoScannedWall>
) {
    for (wall in walls) {
        if (wall.corners3D.size < 4) continue
        val c = wall.corners3D
        val sPts = c.mapNotNull { projector.project(it) }
        if (sPts.size == 4) {
            val fillPath = Path().apply {
                moveTo(sPts[0].x, sPts[0].y)
                lineTo(sPts[1].x, sPts[1].y)
                lineTo(sPts[2].x, sPts[2].y)
                lineTo(sPts[3].x, sPts[3].y)
                close()
            }
            drawPath(fillPath, color = RulerWallScanBlue.copy(alpha = 0.22f))
            drawPath(
                fillPath,
                color = Color.White.copy(alpha = 0.85f),
                style = Stroke(
                    width = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
                )
            )
            // Internal architectural grid lines
            val cols = 6
            val rows = 8
            for (ix in 1 until cols) {
                val t = ix / cols.toFloat()
                val topPt = Point3D(c[0].x + (c[1].x - c[0].x) * t, c[0].y + (c[1].y - c[0].y) * t, c[0].z + (c[1].z - c[0].z) * t)
                val botPt = Point3D(c[3].x + (c[2].x - c[3].x) * t, c[3].y + (c[2].y - c[3].y) * t, c[3].z + (c[2].z - c[3].z) * t)
                val p1 = projector.project(topPt)
                val p2 = projector.project(botPt)
                if (p1 != null && p2 != null) {
                    drawLine(Color.White.copy(alpha = 0.30f), p1, p2, strokeWidth = 1.2f)
                }
            }
            for (iy in 1 until rows) {
                val t = iy / rows.toFloat()
                val leftPt = Point3D(c[0].x + (c[3].x - c[0].x) * t, c[0].y + (c[3].y - c[0].y) * t, c[0].z + (c[3].z - c[0].z) * t)
                val rightPt = Point3D(c[1].x + (c[2].x - c[1].x) * t, c[1].y + (c[2].y - c[1].y) * t, c[1].z + (c[2].z - c[1].z) * t)
                val p1 = projector.project(leftPt)
                val p2 = projector.project(rightPt)
                if (p1 != null && p2 != null) {
                    drawLine(Color.White.copy(alpha = 0.30f), p1, p2, strokeWidth = 1.2f)
                }
            }
        }
    }
}

/**
 * Miniature live 3D Room Maquette floating above the bottom bar during Auto-Wall Room Scan (matches vid_1.mp4!).
 */
@Composable
fun Mini3DRoomMaquette(
    walls: List<AutoScannedWall>,
    modifier: Modifier = Modifier
) {
    if (walls.isEmpty()) return
    Canvas(modifier = modifier.size(110.dp)) {
        val allPts = walls.flatMap { it.corners3D }
        if (allPts.isEmpty()) return@Canvas
        val cx = allPts.sumOf { it.x.toDouble() }.toFloat() / allPts.size
        val cz = allPts.sumOf { it.z.toDouble() }.toFloat() / allPts.size
        val span = maxOf(
            (allPts.maxOf { it.x } - allPts.minOf { it.x }),
            (allPts.maxOf { it.z } - allPts.minOf { it.z }),
            1.5f
        )
        val scale = (size.minDimension * 0.62f) / span

        for (w in walls) {
            if (w.corners3D.size < 4) continue
            val iso = w.corners3D.map { p ->
                val rx = p.x - cx
                val rz = p.z - cz
                val ix = (rx - rz) * 0.707f
                val iy = (rx + rz) * 0.35f - p.y * 0.55f
                Offset(size.width * 0.5f + ix * scale, size.height * 0.65f + iy * scale)
            }
            val p = Path().apply {
                moveTo(iso[0].x, iso[0].y)
                lineTo(iso[1].x, iso[1].y)
                lineTo(iso[2].x, iso[2].y)
                lineTo(iso[3].x, iso[3].y)
                close()
            }
            drawPath(p, color = Color.White.copy(alpha = 0.78f))
            drawPath(p, color = RulerWallScanBlue, style = Stroke(width = 1.6f))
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
    if (lenM < 0.04f || pxSpan < 54f) return

    val spec = ProUnitFormatter.tickSpacingForSegment(lenM, settings.lengthUnit)
    val maxTicks = 70
    val step = maxOf(spec.minorStepMeters, lenM / maxTicks)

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
            val halfTick = if (isMajor) 7f else 4f
            drawLine(
                color = Color.White.copy(alpha = if (isMajor) 0.85f else 0.55f),
                start = Offset(p2D.x - nx * halfTick, p2D.y - ny * halfTick),
                end = Offset(p2D.x + nx * halfTick, p2D.y + ny * halfTick),
                strokeWidth = if (isMajor) 2f else 1.2f,
                cap = StrokeCap.Round
            )
        }
        d += step
        idx++
    }
}

@Composable
fun PrecisionCornerLoupe(
    uiState: ArStudioUiState,
    modifier: Modifier = Modifier
) {
    val active = uiState.settings.zoomLoupeEnabled &&
        (uiState.draggingItemAndPoint != null || uiState.activeSnapType != SnapType.NONE)
    if (!active) return

    val accent = if (uiState.activeSnapType != SnapType.NONE) RulerEmerald else RulerTapeYellow
    Surface(
        shape = CircleShape,
        color = RulerObsidian.copy(alpha = 0.88f),
        border = BorderStroke(2.dp, accent),
        shadowElevation = 8.dp,
        modifier = modifier.size(86.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                drawCircle(accent.copy(alpha = 0.35f), radius = 16f, center = c, style = Stroke(2f))
                drawLine(accent, Offset(c.x - 24f, c.y), Offset(c.x + 24f, c.y), 2f)
                drawLine(accent, Offset(c.x, c.y - 24f), Offset(c.x, c.y + 24f), 2f)
                drawCircle(Color.White, radius = 3.5f, center = c)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(RulerGlassSurface)
                    .border(0.5.dp, accent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = if (uiState.activeSnapType != SnapType.NONE) uiState.activeSnapType.label else "DRAG PIN",
                    color = accent,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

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

        val canvas = android.graphics.Canvas(rawBitmap)
        val renderData = ArOverlayGeometryBuilder.build(projector, uiState)

        val yellowPillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#FFD600")
            style = android.graphics.Paint.Style.FILL
        }
        val darkTextPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#111827")
            textSize = 26f
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
        val violetPillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#6366F1")
            style = android.graphics.Paint.Style.FILL
        }
        val whiteTextPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 26f
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }

        for (seg in renderData.segments) {
            val linePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(
                    245,
                    (seg.color.red * 255).roundToInt(),
                    (seg.color.green * 255).roundToInt(),
                    (seg.color.blue * 255).roundToInt()
                )
                strokeWidth = 5.5f
                strokeCap = android.graphics.Paint.Cap.ROUND
            }
            canvas.drawLine(seg.startPx.x, seg.startPx.y, seg.endPx.x, seg.endPx.y, linePaint)
        }

        for (badge in renderData.badges) {
            val tw = darkTextPaint.measureText(badge.text)
            val halfW = tw * 0.5f + 20f
            val rect = android.graphics.RectF(badge.xPx - halfW, badge.yPx - 20f, badge.xPx + halfW, badge.yPx + 20f)
            canvas.drawRoundRect(rect, 20f, 20f, yellowPillPaint)
            canvas.drawText(badge.text, badge.xPx, badge.yPx + 9f, darkTextPaint)
        }

        for (stack in renderData.summaryStacks) {
            var cy = stack.anchorYPx + 18f
            for (line in stack.lines) {
                val tw = whiteTextPaint.measureText(line)
                val halfW = tw * 0.5f + 22f
                val rect = android.graphics.RectF(stack.anchorXPx - halfW, cy - 18f, stack.anchorXPx + halfW, cy + 20f)
                canvas.drawRoundRect(rect, 20f, 20f, violetPillPaint)
                canvas.drawText(line, stack.anchorXPx, cy + 9f, whiteTextPaint)
                cy += 44f
            }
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
