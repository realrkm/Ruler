package com.ruler.ar.ui.ar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ruler.ar.data.preferences.UserPreferencesRepository
import com.ruler.ar.data.sensor.ImuLevelMonitor
import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.ArTool
import com.ruler.ar.domain.model.BeamColorPreset
import com.ruler.ar.domain.model.InchFractionPrecision
import com.ruler.ar.domain.model.LengthUnit
import com.ruler.ar.domain.model.LevelReading
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.ProjectFolder
import com.ruler.ar.domain.model.QuaternionData
import com.ruler.ar.domain.model.SavedScene
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SceneSourceType
import com.ruler.ar.domain.model.SnapType
import com.ruler.ar.domain.model.TrackingQuality
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.domain.model.Vector3D
import com.ruler.ar.domain.model.VolumeUnit
import com.ruler.ar.domain.model.WallOpening
import com.ruler.ar.domain.repository.ProjectRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

data class ScreenProjectedPoint(
    val id: String,
    val xPx: Float,
    val yPx: Float,
    val world: Point3D
)

enum class DraftPhase {
    PLACING_BASE_POINTS,
    EXTRUDING_HEIGHT
}

data class ArStudioUiState(
    val activeTool: ArTool = ArTool.LINE,
    val settings: UserSettings = UserSettings(),
    val projects: List<ProjectFolder> = emptyList(),
    val activeProjectId: String? = null,
    val trackingQuality: TrackingQuality = TrackingQuality.INITIALIZING,
    val isDepthSupported: Boolean = false,
    val sceneItems: List<SceneItem> = emptyList(),
    val redoStack: List<SceneItem> = emptyList(),
    val selectedItemId: String? = null,
    val draftPoints: List<Point3D> = emptyList(),
    val draftPhase: DraftPhase = DraftPhase.PLACING_BASE_POINTS,
    val draftPlaneNormal: Vector3D = Vector3D.UP,
    val liveExtrudedHeightMeters: Float = 0f,
    val cameraWorldOrigin: Point3D = Point3D(0f, 0f, 0f),
    val cameraRayDirection: Vector3D = Vector3D(0f, 0f, -1f),
    val reticleWorldPoint: Point3D? = null,
    val reticleSurfaceNormal: Vector3D = Vector3D.UP,
    val reticleQuaternion: QuaternionData = QuaternionData(0f, 0f, 0f, 1f),
    val activeSnapType: SnapType = SnapType.NONE,
    val draggingItemAndPoint: Pair<String, String>? = null, // itemId to pointId
    val dragScreenPositionPx: Pair<Float, Float>? = null,
    val levelReading: LevelReading = LevelReading(),
    val statusMessage: String? = null,
    val arErrorMessage: String? = null,
    val latestRoomPlanId: String? = null
) {
    val activeProjectName: String
        get() = projects.firstOrNull { it.id == activeProjectId }?.name ?: "My Measurements"

    val selectedItem: SceneItem?
        get() = sceneItems.firstOrNull { it.id == selectedItemId }

    val canCompleteDraftShape: Boolean
        get() = draftPhase == DraftPhase.PLACING_BASE_POINTS && when (activeTool) {
            ArTool.POLYLINE -> draftPoints.size >= 2
            ArTool.POLYGON_AREA, ArTool.EXTRUDED_POLY_VOLUME, ArTool.ROOM_PLAN -> draftPoints.size >= 3
            else -> false
        }

    val liveHeadline: String
        get() {
            // If an existing item is selected and no draft is in progress, display its summary
            if (draftPoints.isEmpty() && selectedItem != null && activeTool != ArTool.RANGEFINDER) {
                val item = selectedItem!!
                return "${item.label}: ${ProUnitFormatter.summarizeItem(item, settings)}"
            }

            val target = reticleWorldPoint
            return when (activeTool) {
                ArTool.RANGEFINDER -> {
                    if (target != null) {
                        val d = SpatialGeometryEngine.distance(cameraWorldOrigin, target)
                        ProUnitFormatter.formatLength(d, settings)
                    } else "Aim at surface"
                }
                ArTool.LINE -> {
                    if (draftPoints.size == 1 && target != null) {
                        ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(draftPoints[0], target), settings)
                    } else if (sceneItems.isNotEmpty()) {
                        ProUnitFormatter.summarizeItem(sceneItems.last(), settings)
                    } else "0 ${settings.lengthUnit.symbol}"
                }
                ArTool.POLYLINE -> {
                    if (draftPoints.isEmpty()) "Tap + to start path"
                    else {
                        val previewPts = if (target != null) draftPoints + target else draftPoints
                        val total = SpatialGeometryEngine.totalPathLength(previewPts, closed = false)
                        "Total ${ProUnitFormatter.formatLength(total, settings)}"
                    }
                }
                ArTool.HEIGHT -> {
                    if (draftPhase == DraftPhase.EXTRUDING_HEIGHT && draftPoints.isNotEmpty()) {
                        "H: ${ProUnitFormatter.formatLength(abs(liveExtrudedHeightMeters), settings)}"
                    } else "Tap + on base surface"
                }
                ArTool.ANGLE -> {
                    when (draftPoints.size) {
                        0 -> "Tap 1st ray point"
                        1 -> "Tap corner vertex"
                        else -> if (target != null) {
                            ProUnitFormatter.formatAngle(
                                SpatialGeometryEngine.angleDegrees(draftPoints[0], draftPoints[1], target)
                            )
                        } else "Aim 2nd ray"
                    }
                }
                ArTool.RECTANGLE -> {
                    when (draftPoints.size) {
                        0 -> "Tap 1st corner"
                        1 -> if (target != null) {
                            "W: ${ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(draftPoints[0], target), settings)}"
                        } else "Aim 2nd corner"
                        else -> if (target != null) {
                            val corners = SpatialGeometryEngine.buildOrthogonalRectangle(
                                draftPoints[0], draftPoints[1], target, draftPlaneNormal
                            )
                            val m = SpatialGeometryEngine.rectangleMetrics(corners)
                            "${ProUnitFormatter.formatLength(m.widthMeters, settings)} × ${ProUnitFormatter.formatLength(m.depthMeters, settings)} • ${ProUnitFormatter.formatArea(m.areaSqMeters, settings.lengthUnit)}"
                        } else "Extend rectangle"
                    }
                }
                ArTool.CIRCLE -> {
                    if (draftPoints.size == 1 && target != null) {
                        val c = SpatialGeometryEngine.circleMetrics(draftPoints[0], target)
                        "Ø ${ProUnitFormatter.formatLength(c.diameterMeters, settings)} • ${ProUnitFormatter.formatArea(c.areaSqMeters, settings.lengthUnit)}"
                    } else "Tap circle center"
                }
                ArTool.POLYGON_AREA -> {
                    val pts = if (target != null) draftPoints + target else draftPoints
                    if (pts.size >= 3) {
                        val area = SpatialGeometryEngine.polygonArea3D(pts)
                        "${ProUnitFormatter.formatArea(area, settings.lengthUnit)} (${draftPoints.size} pts)"
                    } else "Tap ${3 - draftPoints.size} more corner(s)"
                }
                ArTool.BOX_VOLUME -> {
                    if (draftPhase == DraftPhase.EXTRUDING_HEIGHT && draftPoints.size >= 4) {
                        val vol = SpatialGeometryEngine.boxVolumeMetrics(draftPoints, liveExtrudedHeightMeters)
                        "H ${ProUnitFormatter.formatLength(vol.heightMeters, settings)} • ${ProUnitFormatter.formatVolume(vol.volumeCubicMeters, settings.volumeUnit)}"
                    } else {
                        when (draftPoints.size) {
                            0 -> "Tap box base corner 1"
                            1 -> if (target != null) "W: ${ProUnitFormatter.formatLength(SpatialGeometryEngine.distance(draftPoints[0], target), settings)}" else "Aim corner 2"
                            else -> if (target != null) {
                                val corners = SpatialGeometryEngine.buildOrthogonalRectangle(
                                    draftPoints[0], draftPoints[1], target, draftPlaneNormal
                                )
                                val m = SpatialGeometryEngine.rectangleMetrics(corners)
                                "Base ${ProUnitFormatter.formatArea(m.areaSqMeters, settings.lengthUnit)}"
                            } else "Extend base"
                        }
                    }
                }
                ArTool.CYLINDER_VOLUME -> {
                    if (draftPhase == DraftPhase.EXTRUDING_HEIGHT && draftPoints.size >= 2) {
                        val vol = SpatialGeometryEngine.cylinderVolumeMetrics(
                            draftPoints[0], draftPoints[1], liveExtrudedHeightMeters
                        )
                        "H ${ProUnitFormatter.formatLength(vol.heightMeters, settings)} • ${ProUnitFormatter.formatVolume(vol.volumeCubicMeters, settings.volumeUnit)}"
                    } else if (draftPoints.size == 1 && target != null) {
                        val c = SpatialGeometryEngine.circleMetrics(draftPoints[0], target)
                        "Base Ø ${ProUnitFormatter.formatLength(c.diameterMeters, settings)}"
                    } else "Tap cylinder base center"
                }
                ArTool.EXTRUDED_POLY_VOLUME -> {
                    if (draftPhase == DraftPhase.EXTRUDING_HEIGHT && draftPoints.size >= 3) {
                        val vol = SpatialGeometryEngine.extrudedPolygonVolumeMetrics(
                            draftPoints, liveExtrudedHeightMeters
                        )
                        "H ${ProUnitFormatter.formatLength(vol.heightMeters, settings)} • ${ProUnitFormatter.formatVolume(vol.volumeCubicMeters, settings.volumeUnit)}"
                    } else {
                        "Base polygon (${draftPoints.size} pts)"
                    }
                }
                ArTool.ROOM_PLAN -> {
                    if (draftPhase == DraftPhase.EXTRUDING_HEIGHT && draftPoints.size >= 3) {
                        val rm = SpatialGeometryEngine.roomPlanMetrics(
                            draftPoints, liveExtrudedHeightMeters, emptyList()
                        )
                        "Ceiling ${ProUnitFormatter.formatLength(rm.ceilingHeightMeters, settings)} • Floor ${ProUnitFormatter.formatArea(rm.floorAreaSqMeters, settings.lengthUnit)}"
                    } else if (draftPoints.size >= 2 && target != null) {
                        val perim = SpatialGeometryEngine.totalPathLength(draftPoints + target, closed = false)
                        "Walls (${draftPoints.size} corners) • ${ProUnitFormatter.formatLength(perim, settings)}"
                    } else {
                        "Tap floor-to-wall corners (${draftPoints.size})"
                    }
                }
            }
        }
}

@HiltViewModel
class ArStudioViewModel @Inject constructor(
    private val projectRepository: ProjectRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val imuLevelMonitor: ImuLevelMonitor
) : ViewModel() {

    private val _state = MutableStateFlow(ArStudioUiState())
    val uiState: StateFlow<ArStudioUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val defaultProj = projectRepository.ensureDefaultProject()
            _state.update {
                if (it.activeProjectId == null) it.copy(activeProjectId = defaultProj.id) else it
            }
        }

        viewModelScope.launch {
            combine(
                preferencesRepository.settingsFlow,
                preferencesRepository.activeProjectIdFlow,
                projectRepository.observeProjects()
            ) { settings, savedProjId, projects ->
                Triple(settings, savedProjId, projects)
            }.collect { (settings, savedProjId, projects) ->
                _state.update { curr ->
                    val validProjId = savedProjId?.takeIf { id -> projects.any { it.id == id } }
                        ?: curr.activeProjectId?.takeIf { id -> projects.any { it.id == id } }
                        ?: projects.firstOrNull()?.id
                    curr.copy(
                        settings = settings,
                        projects = projects,
                        activeProjectId = validProjId
                    )
                }
            }
        }

        viewModelScope.launch {
            imuLevelMonitor.observeOrientation().collect { imu ->
                _state.update { curr ->
                    val adjPitch = imu.pitchDegrees - curr.levelReading.tarePitchDegrees
                    val adjRoll = imu.rollDegrees - curr.levelReading.tareRollDegrees
                    val isLevel = ImuLevelMonitor.isWithinLevel(adjPitch) && ImuLevelMonitor.isWithinLevel(adjRoll)
                    val isPlumb = abs(abs(adjPitch) - 90f) <= ImuLevelMonitor.LEVEL_TOLERANCE_DEGREES
                    curr.copy(
                        levelReading = curr.levelReading.copy(
                            pitchDegrees = imu.pitchDegrees,
                            rollDegrees = imu.rollDegrees,
                            cameraElevationDegrees = imu.cameraElevationDegrees,
                            isLevel = isLevel,
                            isPlumb = isPlumb
                        )
                    )
                }
            }
        }
    }

    fun selectTool(tool: ArTool) {
        _state.update {
            it.copy(
                activeTool = tool,
                draftPoints = emptyList(),
                draftPhase = DraftPhase.PLACING_BASE_POINTS,
                liveExtrudedHeightMeters = 0f,
                selectedItemId = null,
                statusMessage = null
            )
        }
    }

    fun selectProject(projectId: String) {
        viewModelScope.launch {
            preferencesRepository.setActiveProjectId(projectId)
        }
    }

    fun createQuickProject(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val folder = ProjectFolder(name = trimmed)
            projectRepository.createOrUpdateProject(folder)
            preferencesRepository.setActiveProjectId(folder.id)
            _state.update { it.copy(statusMessage = "Switched to project \"$trimmed\"") }
        }
    }

    fun cycleQuickUnit() {
        viewModelScope.launch {
            preferencesRepository.cycleQuickLengthUnit()
        }
    }

    fun setLengthUnit(unit: LengthUnit) {
        viewModelScope.launch { preferencesRepository.setLengthUnit(unit) }
    }

    fun setInchPrecision(precision: InchFractionPrecision) {
        viewModelScope.launch { preferencesRepository.setInchPrecision(precision) }
    }

    fun setVolumeUnit(unit: VolumeUnit) {
        viewModelScope.launch { preferencesRepository.setVolumeUnit(unit) }
    }

    fun setBeamColor(color: BeamColorPreset) {
        viewModelScope.launch { preferencesRepository.setBeamColor(color) }
    }

    fun updateFrameTracking(
        quality: TrackingQuality,
        depthSupported: Boolean,
        cameraOrigin: Point3D,
        cameraRayDir: Vector3D,
        rawHitPoint: Point3D?,
        rawSurfaceNormal: Vector3D?
    ) {
        _state.update { curr ->
            val surfaceNormal = rawSurfaceNormal ?: curr.reticleSurfaceNormal
            val allowLoopClose = curr.draftPhase == DraftPhase.PLACING_BASE_POINTS && (
                curr.activeTool == ArTool.POLYGON_AREA ||
                    curr.activeTool == ArTool.EXTRUDED_POLY_VOLUME ||
                    curr.activeTool == ArTool.ROOM_PLAN
                )

            val snapResult = if (rawHitPoint != null && curr.draftPhase == DraftPhase.PLACING_BASE_POINTS) {
                SpatialGeometryEngine.solveMagneticSnap(
                    candidate = rawHitPoint,
                    activePoints = curr.draftPoints,
                    existingItems = curr.sceneItems,
                    allowLoopClose = allowLoopClose,
                    magneticEnabled = true
                )
            } else null

            val effectiveReticle = snapResult?.point ?: rawHitPoint
            val quat = SpatialGeometryEngine.normalToUpQuaternion(surfaceNormal)
            val slopeDeg = rawSurfaceNormal?.let { SpatialGeometryEngine.planeSlopeDegrees(it) }

            // Live vertical axis extrusion during EXTRUDING_HEIGHT phase
            val extrudedHeight = if (curr.draftPhase == DraftPhase.EXTRUDING_HEIGHT && curr.draftPoints.isNotEmpty()) {
                val extrusionAnchor = when (curr.activeTool) {
                    ArTool.HEIGHT -> curr.draftPoints.first()
                    ArTool.CYLINDER_VOLUME -> curr.draftPoints.getOrElse(1) { curr.draftPoints.first() }
                    else -> curr.draftPoints.last()
                }
                SpatialGeometryEngine.extrudeAlongVerticalAxis(
                    baseAnchor = extrusionAnchor,
                    cameraOrigin = cameraOrigin,
                    cameraRayDirection = cameraRayDir
                ) ?: rawHitPoint?.let { it.y - extrusionAnchor.y } ?: curr.liveExtrudedHeightMeters
            } else 0f

            curr.copy(
                trackingQuality = quality,
                isDepthSupported = depthSupported,
                cameraWorldOrigin = cameraOrigin,
                cameraRayDirection = cameraRayDir,
                reticleWorldPoint = effectiveReticle,
                reticleSurfaceNormal = surfaceNormal,
                reticleQuaternion = quat,
                activeSnapType = snapResult?.snapType ?: SnapType.NONE,
                liveExtrudedHeightMeters = extrudedHeight,
                levelReading = curr.levelReading.copy(planeSlopeDegrees = slopeDeg)
            )
        }
    }

    /**
     * Triggered when the user taps the bottom-center `+` button.
     */
    fun onAddPointClicked(onRoomPlanCompleted: ((String) -> Unit)? = null) {
        val curr = _state.value

        // Handle completion of vertical extrusion tools
        if (curr.draftPhase == DraftPhase.EXTRUDING_HEIGHT) {
            val h = abs(curr.liveExtrudedHeightMeters).coerceAtLeast(0.01f)
            val signY = if (curr.liveExtrudedHeightMeters >= 0f) 1f else -1f
            val color = curr.settings.beamColor.hex
            val count = curr.sceneItems.count { it::class == itemClassFor(curr.activeTool) } + 1

            val newItem: SceneItem? = when (curr.activeTool) {
                ArTool.HEIGHT -> {
                    val base = curr.draftPoints.firstOrNull() ?: return
                    val top = base.copy(y = base.y + signY * h, id = java.util.UUID.randomUUID().toString())
                    SceneItem.Height(label = "Height $count", colorHex = color, basePoint = base, topPoint = top)
                }
                ArTool.BOX_VOLUME -> {
                    if (curr.draftPoints.size < 4) return
                    SceneItem.BoxVolume(
                        label = "Box $count",
                        colorHex = color,
                        baseCorners = curr.draftPoints,
                        heightMeters = h
                    )
                }
                ArTool.CYLINDER_VOLUME -> {
                    if (curr.draftPoints.size < 2) return
                    SceneItem.CylinderVolume(
                        label = "Cylinder $count",
                        colorHex = color,
                        center = curr.draftPoints[0],
                        edgePoint = curr.draftPoints[1],
                        heightMeters = h
                    )
                }
                ArTool.EXTRUDED_POLY_VOLUME -> {
                    if (curr.draftPoints.size < 3) return
                    SceneItem.ExtrudedPolygonVolume(
                        label = "3D Poly $count",
                        colorHex = color,
                        baseVertices = curr.draftPoints,
                        heightMeters = h
                    )
                }
                ArTool.ROOM_PLAN -> {
                    if (curr.draftPoints.size < 3) return
                    SceneItem.RoomPlan(
                        label = "Room Plan $count",
                        colorHex = color,
                        floorCorners = curr.draftPoints,
                        ceilingHeightMeters = h
                    )
                }
                else -> null
            }

            if (newItem != null) {
                commitItem(newItem)
                if (newItem is SceneItem.RoomPlan) {
                    _state.update { it.copy(latestRoomPlanId = newItem.id) }
                    onRoomPlanCompleted?.invoke(newItem.id)
                }
            }
            return
        }

        val target = curr.reticleWorldPoint ?: run {
            _state.update { it.copy(statusMessage = "Move phone slowly to lock onto a surface first") }
            return
        }
        val color = curr.settings.beamColor.hex

        when (curr.activeTool) {
            ArTool.RANGEFINDER -> {
                val idx = curr.sceneItems.filterIsInstance<SceneItem.RangefinderPin>().size + 1
                commitItem(
                    SceneItem.RangefinderPin(
                        label = "Range $idx",
                        colorHex = BeamColorPreset.CYAN.hex,
                        cameraOrigin = curr.cameraWorldOrigin,
                        targetPoint = target
                    )
                )
            }
            ArTool.LINE -> {
                if (curr.draftPoints.isEmpty()) {
                    _state.update { it.copy(draftPoints = listOf(target), selectedItemId = null) }
                } else {
                    val idx = curr.sceneItems.filterIsInstance<SceneItem.Line>().size + 1
                    commitItem(
                        SceneItem.Line(
                            label = "Line $idx",
                            colorHex = color,
                            start = curr.draftPoints[0],
                            end = target
                        )
                    )
                }
            }
            ArTool.POLYLINE -> {
                _state.update { it.copy(draftPoints = it.draftPoints + target, selectedItemId = null) }
            }
            ArTool.HEIGHT -> {
                _state.update {
                    it.copy(
                        draftPoints = listOf(target),
                        draftPhase = DraftPhase.EXTRUDING_HEIGHT,
                        liveExtrudedHeightMeters = 0f,
                        selectedItemId = null
                    )
                }
            }
            ArTool.ANGLE -> {
                val updated = curr.draftPoints + target
                if (updated.size < 3) {
                    _state.update { it.copy(draftPoints = updated, selectedItemId = null) }
                } else {
                    val idx = curr.sceneItems.filterIsInstance<SceneItem.Angle>().size + 1
                    commitItem(
                        SceneItem.Angle(
                            label = "Angle $idx",
                            colorHex = BeamColorPreset.YELLOW.hex,
                            armA = updated[0],
                            vertex = updated[1],
                            armB = updated[2]
                        )
                    )
                }
            }
            ArTool.RECTANGLE -> {
                when (curr.draftPoints.size) {
                    0 -> _state.update {
                        it.copy(
                            draftPoints = listOf(target),
                            draftPlaneNormal = curr.reticleSurfaceNormal,
                            selectedItemId = null
                        )
                    }
                    1 -> _state.update { it.copy(draftPoints = it.draftPoints + target) }
                    else -> {
                        val corners = SpatialGeometryEngine.buildOrthogonalRectangle(
                            curr.draftPoints[0], curr.draftPoints[1], target, curr.draftPlaneNormal
                        )
                        val idx = curr.sceneItems.filterIsInstance<SceneItem.Rectangle>().size + 1
                        commitItem(
                            SceneItem.Rectangle(
                                label = "Rect $idx",
                                colorHex = color,
                                corners = corners,
                                planeNormal = curr.draftPlaneNormal
                            )
                        )
                    }
                }
            }
            ArTool.CIRCLE -> {
                if (curr.draftPoints.isEmpty()) {
                    _state.update {
                        it.copy(
                            draftPoints = listOf(target),
                            draftPlaneNormal = curr.reticleSurfaceNormal,
                            selectedItemId = null
                        )
                    }
                } else {
                    val idx = curr.sceneItems.filterIsInstance<SceneItem.Circle>().size + 1
                    commitItem(
                        SceneItem.Circle(
                            label = "Circle $idx",
                            colorHex = color,
                            center = curr.draftPoints[0],
                            edgePoint = target,
                            planeNormal = curr.draftPlaneNormal
                        )
                    )
                }
            }
            ArTool.POLYGON_AREA -> {
                if (curr.draftPoints.size >= 3 && curr.activeSnapType == SnapType.CLOSE_LOOP) {
                    onCompleteDraftShape()
                } else {
                    _state.update { it.copy(draftPoints = it.draftPoints + target, selectedItemId = null) }
                }
            }
            ArTool.BOX_VOLUME -> {
                when (curr.draftPoints.size) {
                    0 -> _state.update {
                        it.copy(
                            draftPoints = listOf(target),
                            draftPlaneNormal = curr.reticleSurfaceNormal,
                            selectedItemId = null
                        )
                    }
                    1 -> _state.update { it.copy(draftPoints = it.draftPoints + target) }
                    else -> {
                        val corners = SpatialGeometryEngine.buildOrthogonalRectangle(
                            curr.draftPoints[0], curr.draftPoints[1], target, curr.draftPlaneNormal
                        )
                        _state.update {
                            it.copy(
                                draftPoints = corners,
                                draftPhase = DraftPhase.EXTRUDING_HEIGHT,
                                liveExtrudedHeightMeters = 0.05f
                            )
                        }
                    }
                }
            }
            ArTool.CYLINDER_VOLUME -> {
                if (curr.draftPoints.isEmpty()) {
                    _state.update {
                        it.copy(
                            draftPoints = listOf(target),
                            draftPlaneNormal = curr.reticleSurfaceNormal,
                            selectedItemId = null
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            draftPoints = listOf(curr.draftPoints[0], target),
                            draftPhase = DraftPhase.EXTRUDING_HEIGHT,
                            liveExtrudedHeightMeters = 0.05f
                        )
                    }
                }
            }
            ArTool.EXTRUDED_POLY_VOLUME, ArTool.ROOM_PLAN -> {
                if (curr.draftPoints.size >= 3 && curr.activeSnapType == SnapType.CLOSE_LOOP) {
                    onCompleteDraftShape()
                } else {
                    _state.update { it.copy(draftPoints = it.draftPoints + target, selectedItemId = null) }
                }
            }
        }
    }

    /**
     * Triggered when the user taps `✓` to finish a multi-vertex Polyline, Polygon, 3D Poly, or Room Plan.
     */
    fun onCompleteDraftShape() {
        val curr = _state.value
        val color = curr.settings.beamColor.hex
        when (curr.activeTool) {
            ArTool.POLYLINE -> {
                if (curr.draftPoints.size >= 2) {
                    val idx = curr.sceneItems.filterIsInstance<SceneItem.Polyline>().size + 1
                    commitItem(
                        SceneItem.Polyline(
                            label = "Polyline $idx",
                            colorHex = color,
                            points = curr.draftPoints
                        )
                    )
                }
            }
            ArTool.POLYGON_AREA -> {
                if (curr.draftPoints.size >= 3) {
                    val idx = curr.sceneItems.filterIsInstance<SceneItem.PolygonArea>().size + 1
                    commitItem(
                        SceneItem.PolygonArea(
                            label = "Area $idx",
                            colorHex = color,
                            vertices = curr.draftPoints
                        )
                    )
                }
            }
            ArTool.EXTRUDED_POLY_VOLUME -> {
                if (curr.draftPoints.size >= 3) {
                    _state.update {
                        it.copy(
                            draftPhase = DraftPhase.EXTRUDING_HEIGHT,
                            liveExtrudedHeightMeters = 0.05f
                        )
                    }
                }
            }
            ArTool.ROOM_PLAN -> {
                if (curr.draftPoints.size >= 3) {
                    _state.update {
                        it.copy(
                            draftPhase = DraftPhase.EXTRUDING_HEIGHT,
                            liveExtrudedHeightMeters = 2.40f
                        )
                    }
                }
            }
            else -> Unit
        }
    }

    private fun commitItem(item: SceneItem) {
        _state.update {
            it.copy(
                sceneItems = it.sceneItems + item,
                redoStack = emptyList(),
                draftPoints = emptyList(),
                draftPhase = DraftPhase.PLACING_BASE_POINTS,
                liveExtrudedHeightMeters = 0f,
                selectedItemId = item.id
            )
        }
    }

    fun selectSceneItem(itemId: String?) {
        _state.update { it.copy(selectedItemId = if (it.selectedItemId == itemId) null else itemId) }
    }

    fun renameSceneItem(itemId: String, newLabel: String) {
        val trimmed = newLabel.trim()
        if (trimmed.isEmpty()) return
        _state.update { curr ->
            curr.copy(
                sceneItems = curr.sceneItems.map { if (it.id == itemId) it.withUpdatedLabel(trimmed) else it }
            )
        }
    }

    fun updateRoomPlanOpenings(roomPlanId: String, openings: List<WallOpening>, ceilingHeight: Float? = null) {
        _state.update { curr ->
            curr.copy(
                sceneItems = curr.sceneItems.map { item ->
                    if (item is SceneItem.RoomPlan && item.id == roomPlanId) {
                        item.copy(
                            openings = openings,
                            ceilingHeightMeters = ceilingHeight ?: item.ceilingHeightMeters
                        )
                    } else item
                }
            )
        }
    }

    fun deleteSceneItem(itemId: String) {
        _state.update { curr ->
            curr.copy(
                sceneItems = curr.sceneItems.filterNot { it.id == itemId },
                selectedItemId = curr.selectedItemId?.takeIf { it != itemId },
                latestRoomPlanId = curr.latestRoomPlanId?.takeIf { it != itemId }
            )
        }
    }

    fun startPinDrag(itemId: String, pointId: String, screenX: Float, screenY: Float) {
        _state.update {
            it.copy(
                draggingItemAndPoint = itemId to pointId,
                dragScreenPositionPx = screenX to screenY,
                selectedItemId = itemId
            )
        }
    }

    fun updatePinDrag(newWorldPoint: Point3D?, screenX: Float, screenY: Float) {
        val pair = _state.value.draggingItemAndPoint ?: return
        _state.update { curr ->
            val updatedItems = if (newWorldPoint != null) {
                curr.sceneItems.map { item ->
                    if (item.id == pair.first) item.withMovedPoint(pair.second, newWorldPoint) else item
                }
            } else curr.sceneItems
            curr.copy(
                sceneItems = updatedItems,
                dragScreenPositionPx = screenX to screenY
            )
        }
    }

    fun stopPinDrag() {
        _state.update { it.copy(draggingItemAndPoint = null, dragScreenPositionPx = null) }
    }

    fun undo() {
        _state.update { curr ->
            when {
                curr.draftPhase == DraftPhase.EXTRUDING_HEIGHT -> {
                    // Step back to base placement or clear single-point height draft
                    if (curr.activeTool == ArTool.HEIGHT) {
                        curr.copy(draftPoints = emptyList(), draftPhase = DraftPhase.PLACING_BASE_POINTS)
                    } else {
                        curr.copy(draftPhase = DraftPhase.PLACING_BASE_POINTS, liveExtrudedHeightMeters = 0f)
                    }
                }
                curr.draftPoints.isNotEmpty() -> {
                    curr.copy(draftPoints = curr.draftPoints.dropLast(1))
                }
                curr.sceneItems.isNotEmpty() -> {
                    val popped = curr.sceneItems.last()
                    curr.copy(
                        sceneItems = curr.sceneItems.dropLast(1),
                        redoStack = curr.redoStack + popped,
                        selectedItemId = null
                    )
                }
                else -> curr
            }
        }
    }

    fun redo() {
        _state.update { curr ->
            if (curr.redoStack.isEmpty()) curr
            else {
                val restored = curr.redoStack.last()
                curr.copy(
                    sceneItems = curr.sceneItems + restored,
                    redoStack = curr.redoStack.dropLast(1),
                    selectedItemId = restored.id
                )
            }
        }
    }

    fun clearAll() {
        _state.update {
            it.copy(
                sceneItems = emptyList(),
                redoStack = emptyList(),
                draftPoints = emptyList(),
                draftPhase = DraftPhase.PLACING_BASE_POINTS,
                selectedItemId = null,
                latestRoomPlanId = null
            )
        }
    }

    fun loadSavedSceneIntoStudio(sceneId: String) {
        viewModelScope.launch {
            val saved = projectRepository.getSceneById(sceneId) ?: return@launch
            _state.update {
                it.copy(
                    activeProjectId = saved.projectId,
                    sceneItems = saved.items,
                    draftPoints = emptyList(),
                    draftPhase = DraftPhase.PLACING_BASE_POINTS,
                    selectedItemId = saved.items.lastOrNull()?.id,
                    latestRoomPlanId = saved.items.filterIsInstance<SceneItem.RoomPlan>().lastOrNull()?.id,
                    statusMessage = "Loaded \"${saved.title}\""
                )
            }
        }
    }

    fun saveCurrentScene(
        customTitle: String? = null,
        notes: String = "",
        snapshotPath: String? = null
    ) {
        val curr = _state.value
        if (curr.sceneItems.isEmpty()) {
            _state.update { it.copy(statusMessage = "Place at least one measurement before saving") }
            return
        }

        val timestamp = SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date())
        val hasRoomPlan = curr.sceneItems.any { it is SceneItem.RoomPlan }
        val defaultTitle = if (hasRoomPlan) "Room Plan $timestamp" else "AR Scene $timestamp"
        val finalTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: defaultTitle

        viewModelScope.launch {
            val targetProject = curr.activeProjectId
                ?: projectRepository.ensureDefaultProject().id
            val saved = SavedScene(
                projectId = targetProject,
                title = finalTitle,
                sourceType = if (hasRoomPlan) SceneSourceType.ROOM_FLOOR_PLAN else SceneSourceType.AR_MULTI_SCENE,
                items = curr.sceneItems,
                notes = notes.trim(),
                snapshotPath = snapshotPath
            )
            projectRepository.saveScene(saved)
            _state.update { it.copy(statusMessage = "Saved \"$finalTitle\" to ${curr.activeProjectName}") }
        }
    }

    fun showStatus(message: String) {
        _state.update { it.copy(statusMessage = message) }
    }

    fun clearStatus() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun onArSessionFailed(message: String) {
        _state.update {
            it.copy(
                trackingQuality = TrackingQuality.UNAVAILABLE,
                arErrorMessage = message
            )
        }
    }

    fun dismissArError() {
        _state.update { it.copy(arErrorMessage = null) }
    }

    private fun itemClassFor(tool: ArTool) = when (tool) {
        ArTool.LINE -> SceneItem.Line::class
        ArTool.POLYLINE -> SceneItem.Polyline::class
        ArTool.RANGEFINDER -> SceneItem.RangefinderPin::class
        ArTool.HEIGHT -> SceneItem.Height::class
        ArTool.ANGLE -> SceneItem.Angle::class
        ArTool.RECTANGLE -> SceneItem.Rectangle::class
        ArTool.CIRCLE -> SceneItem.Circle::class
        ArTool.POLYGON_AREA -> SceneItem.PolygonArea::class
        ArTool.BOX_VOLUME -> SceneItem.BoxVolume::class
        ArTool.CYLINDER_VOLUME -> SceneItem.CylinderVolume::class
        ArTool.EXTRUDED_POLY_VOLUME -> SceneItem.ExtrudedPolygonVolume::class
        ArTool.ROOM_PLAN -> SceneItem.RoomPlan::class
    }
}
