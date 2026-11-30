package com.ruler.ar.ui.ar

import androidx.compose.ui.graphics.Color
import com.google.android.filament.Engine
import com.google.android.filament.MaterialInstance
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.ArTool
import com.ruler.ar.domain.model.BeamColorPreset
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.QuaternionData
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.Vector3D
import com.ruler.ar.domain.model.WallOpening
import com.ruler.ar.ui.theme.RulerAmber
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import dev.romainguy.kotlin.math.Float3
import dev.romainguy.kotlin.math.Quaternion
import dev.romainguy.kotlin.math.cross
import dev.romainguy.kotlin.math.dot
import dev.romainguy.kotlin.math.normalize
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.node.CylinderNode
import io.github.sceneview.node.Node
import io.github.sceneview.node.SphereNode
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.sqrt

class ArMaterialPalette(materialLoader: MaterialLoader) {
    val pinDefault: MaterialInstance = materialLoader.createColorInstance(
        color = RulerAmber,
        metallic = 0.2f,
        roughness = 0.35f,
        reflectance = 0.5f
    )
    val pinSelected: MaterialInstance = materialLoader.createColorInstance(
        color = RulerEmerald,
        metallic = 0.15f,
        roughness = 0.25f,
        reflectance = 0.6f
    )
    val reticleNormal: MaterialInstance = materialLoader.createColorInstance(
        color = RulerCyan,
        metallic = 0.1f,
        roughness = 0.3f,
        reflectance = 0.5f
    )
    val reticleSnapped: MaterialInstance = materialLoader.createColorInstance(
        color = RulerEmerald,
        metallic = 0.1f,
        roughness = 0.25f,
        reflectance = 0.6f
    )
    val openingMaterial: MaterialInstance = materialLoader.createColorInstance(
        color = RulerCyan,
        metallic = 0.1f,
        roughness = 0.35f,
        reflectance = 0.5f
    )

    private val beamMaterials: Map<Long, MaterialInstance> = BeamColorPreset.entries.associate { preset ->
        preset.hex to materialLoader.createColorInstance(
            color = Color(preset.hex.toInt()),
            metallic = 0.1f,
            roughness = 0.35f,
            reflectance = 0.5f
        )
    }

    fun beamForHex(hex: Long): MaterialInstance =
        beamMaterials[hex] ?: beamMaterials.getValue(BeamColorPreset.ORANGE.hex)
}

object ArScene3DRenderer {

    fun createReticleAssembly(engine: Engine, palette: ArMaterialPalette): Pair<Node, CylinderNode> {
        val root = Node(engine).apply { isVisible = false }
        val outerDisc = CylinderNode(
            engine = engine,
            radius = 0.022f,
            height = 0.0018f,
            materialInstance = palette.reticleNormal
        )
        val centerDot = SphereNode(
            engine = engine,
            radius = 0.0045f,
            materialInstance = palette.pinDefault
        )
        root.addChildNode(outerDisc)
        root.addChildNode(centerDot)
        return root to outerDisc
    }

    fun updateReticleTransform(
        reticleRoot: Node,
        outerDisc: CylinderNode,
        point: Point3D?,
        quat: QuaternionData,
        isSnapped: Boolean,
        palette: ArMaterialPalette
    ) {
        if (point == null) {
            reticleRoot.isVisible = false
            return
        }
        reticleRoot.position = Float3(point.x, point.y, point.z)
        reticleRoot.quaternion = Quaternion(quat.x, quat.y, quat.z, quat.w)
        outerDisc.materialInstance = if (isSnapped) palette.reticleSnapped else palette.reticleNormal
        reticleRoot.isVisible = true
    }

    /**
     * Builds 3D Filament nodes for all placed [SceneItem]s plus any active draft geometry.
     */
    fun buildSceneNodes(
        engine: Engine,
        palette: ArMaterialPalette,
        items: List<SceneItem>,
        liveAutoItem: SceneItem?,
        selectedItemId: String?,
        activeTool: ArTool,
        draftPoints: List<Point3D>,
        draftPhase: DraftPhase,
        draftPlaneNormal: Vector3D,
        liveExtrudedHeight: Float,
        activeBeamHex: Long
    ): List<Node> {
        val nodes = mutableListOf<Node>()

        for (item in items) {
            val isSelected = item.id == selectedItemId
            val beamMat = if (isSelected) palette.pinSelected else palette.beamForHex(item.colorHex)
            val pinMat = if (isSelected) palette.pinSelected else palette.pinDefault
            appendItemNodes(engine, nodes, item, beamMat, pinMat, palette.openingMaterial)
        }

        // Zero-Tap Live Auto-Detected 3D Object Wireframe
        if (activeTool == ArTool.AUTO_OBJECT && liveAutoItem != null) {
            val autoMat = palette.beamForHex(activeBeamHex)
            appendItemNodes(engine, nodes, liveAutoItem, autoMat, palette.pinDefault, palette.openingMaterial)
        }

        // Render active multi-point or extruded 3D draft preview
        if (draftPoints.isNotEmpty()) {
            val draftBeam = palette.beamForHex(activeBeamHex)
            draftPoints.forEach { pt ->
                nodes.add(createPinSphere(engine, pt, palette.pinDefault, radius = 0.011f))
            }
            if (draftPhase == DraftPhase.EXTRUDING_HEIGHT) {
                val h = liveExtrudedHeight
                when (activeTool) {
                    ArTool.HEIGHT -> {
                        val base = draftPoints.first()
                        val top = base.copy(y = base.y + h)
                        createBeam(engine, base, top, draftBeam, radius = 0.0045f)?.let(nodes::add)
                        nodes.add(createPinSphere(engine, top, palette.pinSelected, radius = 0.011f))
                    }
                    ArTool.BOX_VOLUME -> if (draftPoints.size >= 4) {
                        appendExtrudedPolygonWireframe(engine, nodes, draftPoints, h, draftBeam)
                    }
                    ArTool.CYLINDER_VOLUME -> if (draftPoints.size >= 2) {
                        appendCylinderWireframe(engine, nodes, draftPoints[0], draftPoints[1], h, draftBeam)
                    }
                    ArTool.EXTRUDED_POLY_VOLUME, ArTool.ROOM_PLAN -> if (draftPoints.size >= 3) {
                        appendExtrudedPolygonWireframe(engine, nodes, draftPoints, h, draftBeam)
                    }
                    else -> Unit
                }
            } else if (draftPoints.size >= 2) {
                for (i in 0 until draftPoints.size - 1) {
                    createBeam(engine, draftPoints[i], draftPoints[i + 1], draftBeam)?.let(nodes::add)
                }
            }
        }

        return nodes
    }

    private fun appendItemNodes(
        engine: Engine,
        out: MutableList<Node>,
        item: SceneItem,
        beamMat: MaterialInstance,
        pinMat: MaterialInstance,
        openingMat: MaterialInstance
    ) {
        item.anchorPoints().forEach { pt ->
            out.add(createPinSphere(engine, pt, pinMat))
        }

        when (item) {
            is SceneItem.Line -> {
                createBeam(engine, item.start, item.end, beamMat)?.let(out::add)
            }
            is SceneItem.RangefinderPin -> {
                createBeam(engine, item.cameraOrigin, item.targetPoint, beamMat, radius = 0.0028f)?.let(out::add)
            }
            is SceneItem.Height -> {
                createBeam(engine, item.basePoint, item.topPoint, beamMat, radius = 0.0045f)?.let(out::add)
            }
            is SceneItem.Polyline -> {
                for (i in 0 until item.points.size - 1) {
                    createBeam(engine, item.points[i], item.points[i + 1], beamMat)?.let(out::add)
                }
            }
            is SceneItem.Angle -> {
                createBeam(engine, item.vertex, item.armA, beamMat)?.let(out::add)
                createBeam(engine, item.vertex, item.armB, beamMat)?.let(out::add)
                val arc = SpatialGeometryEngine.angleArcPoints3D(item.armA, item.vertex, item.armB, steps = 14)
                for (i in 0 until arc.size - 1) {
                    createBeam(engine, arc[i], arc[i + 1], beamMat, radius = 0.0025f)?.let(out::add)
                }
            }
            is SceneItem.Rectangle -> {
                appendClosedLoop(engine, out, item.corners, beamMat)
            }
            is SceneItem.Circle -> {
                createBeam(engine, item.center, item.edgePoint, beamMat, radius = 0.0028f)?.let(out::add)
                val ring = SpatialGeometryEngine.sampleCirclePoints3D(
                    item.center, item.edgePoint, item.planeNormal, segments = 32
                )
                appendClosedLoop(engine, out, ring, beamMat, radius = 0.0032f)
            }
            is SceneItem.PolygonArea -> {
                appendClosedLoop(engine, out, item.vertices, beamMat)
            }
            is SceneItem.BoxVolume -> {
                appendExtrudedPolygonWireframe(engine, out, item.baseCorners, item.heightMeters, beamMat)
            }
            is SceneItem.CylinderVolume -> {
                appendCylinderWireframe(engine, out, item.center, item.edgePoint, item.heightMeters, beamMat)
            }
            is SceneItem.ExtrudedPolygonVolume -> {
                appendExtrudedPolygonWireframe(engine, out, item.baseVertices, item.heightMeters, beamMat)
            }
            is SceneItem.RoomPlan -> {
                appendExtrudedPolygonWireframe(
                    engine, out, item.floorCorners, item.ceilingHeightMeters, beamMat
                )
                appendWallOpenings3D(engine, out, item.floorCorners, item.openings, openingMat)
            }
        }
    }

    private fun appendClosedLoop(
        engine: Engine,
        out: MutableList<Node>,
        pts: List<Point3D>,
        mat: MaterialInstance,
        radius: Float = 0.0038f
    ) {
        if (pts.size < 2) return
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            createBeam(engine, a, b, mat, radius)?.let(out::add)
        }
    }

    private fun appendExtrudedPolygonWireframe(
        engine: Engine,
        out: MutableList<Node>,
        basePts: List<Point3D>,
        heightMeters: Float,
        mat: MaterialInstance
    ) {
        if (basePts.size < 3) return
        val topPts = basePts.map { it.copy(y = it.y + heightMeters) }
        appendClosedLoop(engine, out, basePts, mat, radius = 0.0038f)
        appendClosedLoop(engine, out, topPts, mat, radius = 0.0032f)
        for (i in basePts.indices) {
            createBeam(engine, basePts[i], topPts[i], mat, radius = 0.0032f)?.let(out::add)
        }
    }

    private fun appendCylinderWireframe(
        engine: Engine,
        out: MutableList<Node>,
        center: Point3D,
        edgePoint: Point3D,
        heightMeters: Float,
        mat: MaterialInstance
    ) {
        val baseRing = SpatialGeometryEngine.sampleCirclePoints3D(center, edgePoint, Vector3D.UP, segments = 36)
        if (baseRing.isEmpty()) return
        val topRing = baseRing.map { it.copy(y = it.y + heightMeters) }
        val topCenter = center.copy(y = center.y + heightMeters)
        val topEdge = edgePoint.copy(y = edgePoint.y + heightMeters)
        createBeam(engine, center, edgePoint, mat, radius = 0.0028f)?.let(out::add)
        createBeam(engine, topCenter, topEdge, mat, radius = 0.0028f)?.let(out::add)
        appendClosedLoop(engine, out, baseRing, mat, radius = 0.0034f)
        appendClosedLoop(engine, out, topRing, mat, radius = 0.0034f)

        // 12 vertical generator ribs around the circumference (matches AR Ruler 3D cylinder cage)
        val step = (baseRing.size / 12).coerceAtLeast(1)
        for (i in baseRing.indices step step) {
            createBeam(engine, baseRing[i], topRing[i], mat, radius = 0.0022f)?.let(out::add)
        }
    }

    private fun appendWallOpenings3D(
        engine: Engine,
        out: MutableList<Node>,
        floorCorners: List<Point3D>,
        openings: List<WallOpening>,
        openingMat: MaterialInstance
    ) {
        if (floorCorners.size < 2 || openings.isEmpty()) return
        for (op in openings) {
            if (op.wallIndex !in floorCorners.indices) continue
            val wallStart = floorCorners[op.wallIndex]
            val wallEnd = floorCorners[(op.wallIndex + 1) % floorCorners.size]
            val wallLen = SpatialGeometryEngine.distance(wallStart, wallEnd)
            if (wallLen < 0.1f) continue

            val ux = (wallEnd.x - wallStart.x) / wallLen
            val uy = (wallEnd.y - wallStart.y) / wallLen
            val uz = (wallEnd.z - wallStart.z) / wallLen

            val s0 = op.offsetFromWallStartMeters.coerceIn(0f, wallLen)
            val s1 = (op.offsetFromWallStartMeters + op.widthMeters).coerceIn(0f, wallLen)
            val y0 = op.sillHeightMeters
            val y1 = op.sillHeightMeters + op.heightMeters

            val b0 = Point3D(wallStart.x + ux * s0, wallStart.y + uy * s0 + y0, wallStart.z + uz * s0)
            val b1 = Point3D(wallStart.x + ux * s1, wallStart.y + uy * s1 + y0, wallStart.z + uz * s1)
            val t1 = Point3D(wallStart.x + ux * s1, wallStart.y + uy * s1 + y1, wallStart.z + uz * s1)
            val t0 = Point3D(wallStart.x + ux * s0, wallStart.y + uy * s0 + y1, wallStart.z + uz * s0)

            appendClosedLoop(engine, out, listOf(b0, b1, t1, t0), openingMat, radius = 0.0030f)
        }
    }

    private fun createPinSphere(
        engine: Engine,
        pt: Point3D,
        mat: MaterialInstance,
        radius: Float = 0.0115f
    ): SphereNode = SphereNode(
        engine = engine,
        radius = radius,
        materialInstance = mat
    ).apply {
        name = pt.id
        position = Float3(pt.x, pt.y, pt.z)
    }

    private fun createBeam(
        engine: Engine,
        a: Point3D,
        b: Point3D,
        mat: MaterialInstance,
        radius: Float = 0.0038f
    ): CylinderNode? {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dz = b.z - a.z
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 0.002f) return null

        val dir = normalize(Float3(dx, dy, dz))
        val up = Float3(0f, 1f, 0f)
        val dotVal = dot(up, dir).coerceIn(-1f, 1f)
        val quat = when {
            dotVal > 0.9999f -> Quaternion()
            dotVal < -0.9999f -> Quaternion.fromAxisAngle(Float3(1f, 0f, 0f), 180f)
            else -> {
                val axis = normalize(cross(up, dir))
                val angleDeg = (acos(dotVal.toDouble()) * (180.0 / PI)).toFloat()
                Quaternion.fromAxisAngle(axis, angleDeg)
            }
        }

        return CylinderNode(
            engine = engine,
            radius = radius,
            height = len,
            materialInstance = mat
        ).apply {
            position = Float3((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f, (a.z + b.z) * 0.5f)
            quaternion = quat
        }
    }
}
