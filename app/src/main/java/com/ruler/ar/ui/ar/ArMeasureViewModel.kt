package com.ruler.ar.ui.ar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ruler.ar.data.sensor.ImuLevelMonitor
import com.ruler.ar.domain.format.UnitFormatter
import com.ruler.ar.domain.math.GeometryCalculator
import com.ruler.ar.domain.model.LevelReading
import com.ruler.ar.domain.model.MeasurementMode
import com.ruler.ar.domain.model.MeasurementSegment
import com.ruler.ar.domain.model.MeasurementSession
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SnapMode
import com.ruler.ar.domain.model.TrackingQuality
import com.ruler.ar.domain.model.UnitSystem
import com.ruler.ar.domain.repository.MeasurementRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

data class ProjectedPoint(
    val id: String,
    val screenX: Float,
    val screenY: Float,
    val worldPoint: Point3D
)

data class ArMeasureUiState(
    val mode: MeasurementMode = MeasurementMode.TAPE,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val snapMode: SnapMode = SnapMode.EDGE_CORNER,
    val trackingQuality: TrackingQuality = TrackingQuality.INITIALIZING,
    val isDepthSupported: Boolean = false,
    val placedPoints: List<Point3D> = emptyList(),
    val projectedPoints: List<ProjectedPoint> = emptyList(),
    val reticleWorldPoint: Point3D? = null,
    val activeSnapIndicator: SnapMode = SnapMode.NONE,
    val draggingPointId: String? = null,
    val levelReading: LevelReading = LevelReading(),
    val statusMessage: String? = null,
    val arErrorMessage: String? = null
) {
    val segments: List<MeasurementSegment>
        get() {
            if (placedPoints.size < 2) return emptyList()
            val list = mutableListOf<MeasurementSegment>()
            for (i in 0 until placedPoints.size - 1) {
                val a = placedPoints[i]
                val b = placedPoints[i + 1]
                list.add(MeasurementSegment(start = a, end = b, lengthMeters = GeometryCalculator.distance(a, b)))
            }
            if (mode == MeasurementMode.AREA && placedPoints.size >= 3) {
                val a = placedPoints.last()
                val b = placedPoints.first()
                list.add(MeasurementSegment(start = a, end = b, lengthMeters = GeometryCalculator.distance(a, b)))
            }
            return list
        }

    val livePreviewDistanceMeters: Float?
        get() {
            val anchor = placedPoints.lastOrNull() ?: return null
            val target = reticleWorldPoint ?: return null
            return GeometryCalculator.distance(anchor, target)
        }

    val primaryHeadline: String
        get() = when (mode) {
            MeasurementMode.TAPE -> {
                val total = GeometryCalculator.totalPathLength(placedPoints, closed = false)
                if (total > 0f) UnitFormatter.formatLength(total, unitSystem)
                else livePreviewDistanceMeters?.let { UnitFormatter.formatLength(it, unitSystem) } ?: "0 cm"
            }
            MeasurementMode.AREA -> {
                val area = GeometryCalculator.polygonArea3D(placedPoints)
                if (placedPoints.size >= 3) {
                    "${UnitFormatter.formatArea(area, unitSystem)}  •  Perim ${
                        UnitFormatter.formatLength(
                            GeometryCalculator.totalPathLength(placedPoints, closed = true),
                            unitSystem
                        )
                    }"
                } else {
                    "Place ${3 - placedPoints.size} more corner(s)"
                }
            }
            MeasurementMode.HEIGHT -> {
                if (placedPoints.size >= 2) {
                    val h = GeometryCalculator.verticalHeight(placedPoints.first(), placedPoints.last())
                    "H: ${UnitFormatter.formatLength(h, unitSystem)}"
                } else if (placedPoints.size == 1 && reticleWorldPoint != null) {
                    val h = GeometryCalculator.verticalHeight(placedPoints.first(), reticleWorldPoint)
                    "H: ${UnitFormatter.formatLength(h, unitSystem)}"
                } else {
                    "Tap floor, then top"
                }
            }
            MeasurementMode.RECTANGLE -> {
                if (placedPoints.size >= 2) {
                    val (w, h) = GeometryCalculator.rectangleDimensions(placedPoints.first(), placedPoints.last())
                    "${UnitFormatter.formatLength(w, unitSystem)} × ${UnitFormatter.formatLength(h, unitSystem)}"
                } else if (placedPoints.size == 1 && reticleWorldPoint != null) {
                    val (w, h) = GeometryCalculator.rectangleDimensions(placedPoints.first(), reticleWorldPoint)
                    "${UnitFormatter.formatLength(w, unitSystem)} × ${UnitFormatter.formatLength(h, unitSystem)}"
                } else {
                    "Tap 2 opposite corners"
                }
            }
            MeasurementMode.LEVEL -> {
                val roll = levelReading.rollDegrees
                val pitch = levelReading.pitchDegrees
                String.format(java.util.Locale.US, "Roll %.1f°  •  Pitch %.1f°", roll, pitch)
            }
        }
}

@HiltViewModel
class ArMeasureViewModel @Inject constructor(
    private val repository: MeasurementRepository,
    private val imuLevelMonitor: ImuLevelMonitor
) : ViewModel() {

    private val _uiState = MutableStateFlow(ArMeasureUiState())
    val uiState: StateFlow<ArMeasureUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            imuLevelMonitor.observeOrientation().collect { imu ->
                _uiState.update { state ->
                    val isLevel = ImuLevelMonitor.isWithinLevel(imu.rollDegrees) &&
                        ImuLevelMonitor.isWithinLevel(imu.pitchDegrees)
                    val isPlumb = abs(abs(imu.pitchDegrees) - 90f) <= ImuLevelMonitor.LEVEL_TOLERANCE_DEGREES
                    state.copy(
                        levelReading = state.levelReading.copy(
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

    fun selectMode(mode: MeasurementMode) {
        _uiState.update {
            it.copy(
                mode = mode,
                placedPoints = emptyList(),
                projectedPoints = emptyList(),
                draggingPointId = null,
                statusMessage = null
            )
        }
    }

    fun toggleUnitSystem() {
        _uiState.update {
            val next = if (it.unitSystem == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC
            it.copy(unitSystem = next)
        }
    }

    fun cycleSnapMode() {
        _uiState.update {
            val entries = SnapMode.entries
            val next = entries[(entries.indexOf(it.snapMode) + 1) % entries.size]
            it.copy(snapMode = next)
        }
    }

    fun updateTracking(
        quality: TrackingQuality,
        depthSupported: Boolean,
        reticlePoint: Point3D?,
        planeSlopeDegrees: Float?,
        projected: List<ProjectedPoint>
    ) {
        _uiState.update { state ->
            val snapped = if (reticlePoint != null) {
                val anchor = state.placedPoints.lastOrNull()
                val prevAnchor = if (state.placedPoints.size >= 2) {
                    state.placedPoints[state.placedPoints.size - 2]
                } else null
                GeometryCalculator.applySnap(reticlePoint, anchor, prevAnchor, state.snapMode)
            } else null

            state.copy(
                trackingQuality = quality,
                isDepthSupported = depthSupported,
                reticleWorldPoint = snapped?.point ?: reticlePoint,
                activeSnapIndicator = snapped?.snappedTo ?: SnapMode.NONE,
                projectedPoints = projected,
                levelReading = state.levelReading.copy(planeSlopeDegrees = planeSlopeDegrees)
            )
        }
    }

    fun addPointAtReticle() {
        val current = _uiState.value
        val target = current.reticleWorldPoint ?: return
        if (current.mode == MeasurementMode.LEVEL) return

        val updated = when (current.mode) {
            MeasurementMode.HEIGHT, MeasurementMode.RECTANGLE -> {
                if (current.placedPoints.size >= 2) listOf(target) else current.placedPoints + target
            }
            else -> current.placedPoints + target
        }
        _uiState.update { it.copy(placedPoints = updated, statusMessage = null) }
    }

    fun startDraggingPoint(pointId: String) {
        _uiState.update { it.copy(draggingPointId = pointId) }
    }

    fun moveDraggingPoint(newWorldPoint: Point3D) {
        val dragId = _uiState.value.draggingPointId ?: return
        _uiState.update { state ->
            val updated = state.placedPoints.map { pt ->
                if (pt.id == dragId) newWorldPoint.copy(id = dragId) else pt
            }
            state.copy(placedPoints = updated)
        }
    }

    fun stopDraggingPoint() {
        _uiState.update { it.copy(draggingPointId = null) }
    }

    fun undoLastPoint() {
        _uiState.update { state ->
            if (state.placedPoints.isEmpty()) state
            else state.copy(placedPoints = state.placedPoints.dropLast(1))
        }
    }

    fun clearPoints() {
        _uiState.update { it.copy(placedPoints = emptyList(), projectedPoints = emptyList()) }
    }

    fun saveCurrentSession(customName: String? = null, snapshotPath: String? = null) {
        val state = _uiState.value
        if (state.placedPoints.isEmpty() && state.mode != MeasurementMode.LEVEL) {
            _uiState.update { it.copy(statusMessage = "Place at least one point before saving") }
            return
        }

        val name = customName?.takeIf { it.isNotBlank() }
            ?: "${state.mode.label} ${java.text.SimpleDateFormat("MMM dd HH:mm", java.util.Locale.US).format(java.util.Date())}"

        val totalLen = GeometryCalculator.totalPathLength(
            state.placedPoints,
            closed = state.mode == MeasurementMode.AREA
        )
        val area = if (state.mode == MeasurementMode.AREA) GeometryCalculator.polygonArea3D(state.placedPoints) else 0f
        val height = if (state.mode == MeasurementMode.HEIGHT && state.placedPoints.size >= 2) {
            GeometryCalculator.verticalHeight(state.placedPoints.first(), state.placedPoints.last())
        } else 0f
        val (rectW, rectH) = if (state.mode == MeasurementMode.RECTANGLE && state.placedPoints.size >= 2) {
            GeometryCalculator.rectangleDimensions(state.placedPoints.first(), state.placedPoints.last())
        } else 0f to 0f

        val session = MeasurementSession(
            name = name,
            mode = state.mode,
            points = state.placedPoints,
            segments = state.segments,
            totalLengthMeters = totalLen,
            areaSqMeters = area,
            heightMeters = height,
            rectWidthMeters = rectW,
            rectHeightMeters = rectH,
            snapshotPath = snapshotPath
        )

        viewModelScope.launch {
            repository.saveSession(session)
            _uiState.update { it.copy(statusMessage = "Saved \"$name\"") }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun onArSessionFailed(message: String) {
        _uiState.update {
            it.copy(
                trackingQuality = TrackingQuality.UNAVAILABLE,
                arErrorMessage = message
            )
        }
    }

    fun dismissArError() {
        _uiState.update { it.copy(arErrorMessage = null) }
    }

    fun saveFallbackSession(
        name: String,
        mode: MeasurementMode,
        points: List<Point3D>,
        totalLengthMeters: Float = 0f,
        areaSqMeters: Float = 0f,
        heightMeters: Float = 0f
    ) {
        val segments = if (points.size >= 2) {
            (0 until points.size - 1).map { i ->
                MeasurementSegment(
                    start = points[i],
                    end = points[i + 1],
                    lengthMeters = GeometryCalculator.distance(points[i], points[i + 1])
                )
            }
        } else emptyList()

        val session = MeasurementSession(
            name = name,
            mode = mode,
            points = points,
            segments = segments,
            totalLengthMeters = totalLengthMeters,
            areaSqMeters = areaSqMeters,
            heightMeters = heightMeters
        )
        viewModelScope.launch {
            repository.saveSession(session)
            _uiState.update { it.copy(statusMessage = "Saved \"$name\"") }
        }
    }
}
