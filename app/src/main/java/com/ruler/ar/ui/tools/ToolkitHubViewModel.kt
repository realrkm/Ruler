package com.ruler.ar.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ruler.ar.data.preferences.UserPreferencesRepository
import com.ruler.ar.data.sensor.ImuLevelMonitor
import com.ruler.ar.data.vision.ArObjectAutoScanner
import com.ruler.ar.domain.model.LevelReading
import com.ruler.ar.domain.model.SavedScene
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SceneSourceType
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.domain.model.UtilityTool
import com.ruler.ar.domain.repository.ProjectRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

data class ToolkitUiState(
    val activeTool: UtilityTool = UtilityTool.AUTO_CAMERA_OBJECT,
    val settings: UserSettings = UserSettings(),
    val activeProjectId: String? = null,
    val levelReading: LevelReading = LevelReading(),
    val isLevelHoldLocked: Boolean = false,
    val statusMessage: String? = null
)

@HiltViewModel
class ToolkitHubViewModel @Inject constructor(
    private val projectRepository: ProjectRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val imuLevelMonitor: ImuLevelMonitor,
    val autoScanner: ArObjectAutoScanner
) : ViewModel() {

    private val _state = MutableStateFlow(ToolkitUiState())
    val uiState: StateFlow<ToolkitUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val def = projectRepository.ensureDefaultProject()
            _state.update { if (it.activeProjectId == null) it.copy(activeProjectId = def.id) else it }
        }

        viewModelScope.launch {
            combine(
                preferencesRepository.settingsFlow,
                preferencesRepository.activeProjectIdFlow
            ) { settings, projId -> settings to projId }
                .collect { (settings, projId) ->
                    _state.update {
                        it.copy(
                            settings = settings,
                            activeProjectId = projId ?: it.activeProjectId
                        )
                    }
                }
        }

        viewModelScope.launch {
            imuLevelMonitor.observeOrientation().collect { imu ->
                _state.update { curr ->
                    if (curr.isLevelHoldLocked) return@update curr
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

    fun selectUtilityTool(tool: UtilityTool) {
        _state.update { it.copy(activeTool = tool) }
    }

    fun cycleQuickUnit() {
        viewModelScope.launch { preferencesRepository.cycleQuickLengthUnit() }
    }

    fun saveDpiCalibration(scaleFactor: Float) {
        viewModelScope.launch {
            preferencesRepository.setScreenDpiScaleFactor(scaleFactor)
            _state.update { it.copy(statusMessage = "Screen ruler calibrated") }
        }
    }

    fun setCameraEyeHeight(meters: Float) {
        viewModelScope.launch { preferencesRepository.setCameraEyeHeightMeters(meters) }
    }

    fun toggleLevelHold() {
        _state.update { it.copy(isLevelHoldLocked = !it.isLevelHoldLocked) }
    }

    fun tareSpiritLevel() {
        _state.update { curr ->
            curr.copy(
                levelReading = curr.levelReading.copy(
                    tarePitchDegrees = curr.levelReading.pitchDegrees,
                    tareRollDegrees = curr.levelReading.rollDegrees
                ),
                statusMessage = "Zeroed reference angle (0.0°)"
            )
        }
    }

    fun resetSpiritLevelTare() {
        _state.update { curr ->
            curr.copy(
                levelReading = curr.levelReading.copy(tarePitchDegrees = 0f, tareRollDegrees = 0f),
                statusMessage = "Reset to true gravity level"
            )
        }
    }

    fun saveUtilityScene(
        title: String,
        sourceType: SceneSourceType,
        items: List<SceneItem>,
        sourcePhotoPath: String? = null,
        referenceMetersPerNormUnit: Float? = null
    ) {
        if (items.isEmpty()) {
            _state.update { it.copy(statusMessage = "Add at least one measurement first") }
            return
        }
        viewModelScope.launch {
            val targetProjectId = _state.value.activeProjectId ?: projectRepository.ensureDefaultProject().id
            projectRepository.saveScene(
                SavedScene(
                    projectId = targetProjectId,
                    title = title,
                    sourceType = sourceType,
                    items = items,
                    sourcePhotoPath = sourcePhotoPath,
                    referenceMetersPerNormUnit = referenceMetersPerNormUnit
                )
            )
            _state.update { it.copy(statusMessage = "Saved \"$title\"") }
        }
    }

    fun clearStatus() {
        _state.update { it.copy(statusMessage = null) }
    }
}
