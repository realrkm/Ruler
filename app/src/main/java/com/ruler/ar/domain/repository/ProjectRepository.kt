package com.ruler.ar.domain.repository

import com.ruler.ar.domain.model.ProjectFolder
import com.ruler.ar.domain.model.SavedScene
import kotlinx.coroutines.flow.Flow

interface ProjectRepository {
    fun observeProjects(): Flow<List<ProjectFolder>>
    fun observeScenesForProject(projectId: String): Flow<List<SavedScene>>
    fun observeAllScenes(): Flow<List<SavedScene>>
    suspend fun ensureDefaultProject(): ProjectFolder
    suspend fun getProjectById(projectId: String): ProjectFolder?
    suspend fun createOrUpdateProject(project: ProjectFolder)
    suspend fun deleteProject(projectId: String)
    suspend fun getSceneById(sceneId: String): SavedScene?
    suspend fun saveScene(scene: SavedScene)
    suspend fun deleteScene(sceneId: String)
}
