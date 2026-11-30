package com.ruler.ar.ui.projects

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ruler.ar.data.export.ProExportFormat
import com.ruler.ar.data.export.ProExporter
import com.ruler.ar.data.preferences.UserPreferencesRepository
import com.ruler.ar.domain.model.ProjectFolder
import com.ruler.ar.domain.model.SavedScene
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.domain.repository.ProjectRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class ProjectsUiState(
    val projects: List<ProjectFolder> = emptyList(),
    val selectedProjectId: String? = null, // null = All Projects
    val scenes: List<SavedScene> = emptyList(),
    val settings: UserSettings = UserSettings()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProjectsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val projectRepository: ProjectRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val exporter: ProExporter
) : ViewModel() {

    private val selectedProjectFilter = MutableStateFlow<String?>(null)

    private val filteredScenesFlow = selectedProjectFilter.flatMapLatest { projId ->
        if (projId == null) projectRepository.observeAllScenes()
        else projectRepository.observeScenesForProject(projId)
    }

    val uiState: StateFlow<ProjectsUiState> = combine(
        projectRepository.observeProjects(),
        selectedProjectFilter,
        filteredScenesFlow,
        preferencesRepository.settingsFlow
    ) { projects, selectedProjId, scenes, settings ->
        ProjectsUiState(
            projects = projects,
            selectedProjectId = selectedProjId,
            scenes = scenes,
            settings = settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ProjectsUiState()
    )

    init {
        viewModelScope.launch {
            projectRepository.ensureDefaultProject()
        }
    }

    fun selectProjectFilter(projectId: String?) {
        selectedProjectFilter.value = projectId
    }

    fun createProject(name: String, notes: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val folder = ProjectFolder(name = trimmed, notes = notes.trim())
            projectRepository.createOrUpdateProject(folder)
            selectedProjectFilter.value = folder.id
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            projectRepository.deleteProject(projectId)
            if (selectedProjectFilter.value == projectId) {
                selectedProjectFilter.value = null
            }
        }
    }

    fun renameScene(scene: SavedScene, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            projectRepository.saveScene(scene.copy(title = trimmed))
        }
    }

    fun deleteScene(sceneId: String) {
        viewModelScope.launch {
            projectRepository.deleteScene(sceneId)
        }
    }

    fun exportAndShare(scene: SavedScene, format: ProExportFormat) {
        val settings = uiState.value.settings
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                exporter.exportScene(scene, format, settings)
            }
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "${scene.title} (${format.label})")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Export ${format.label}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(chooser)
        }
    }
}
