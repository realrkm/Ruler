package com.ruler.ar.data.repository

import com.ruler.ar.data.local.ProjectDao
import com.ruler.ar.data.local.ProjectEntity
import com.ruler.ar.data.local.ProjectWithCountRow
import com.ruler.ar.data.local.RulerDatabase
import com.ruler.ar.data.local.SavedSceneEntity
import com.ruler.ar.domain.model.BeamColorPreset
import com.ruler.ar.domain.model.ProjectFolder
import com.ruler.ar.domain.model.SavedScene
import com.ruler.ar.domain.model.SceneSourceType
import com.ruler.ar.domain.repository.ProjectRepository
import com.ruler.ar.domain.serialization.SceneJsonCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProjectRepositoryImpl @Inject constructor(
    private val dao: ProjectDao
) : ProjectRepository {

    override fun observeProjects(): Flow<List<ProjectFolder>> {
        return dao.observeProjectsWithCounts().map { rows ->
            rows.map { it.toDomain() }
        }
    }

    override fun observeScenesForProject(projectId: String): Flow<List<SavedScene>> {
        return dao.observeScenesByProject(projectId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeAllScenes(): Flow<List<SavedScene>> {
        return dao.observeAllScenes().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun ensureDefaultProject(): ProjectFolder {
        val existing = dao.getAllProjects()
        if (existing.isNotEmpty()) {
            val first = existing.first()
            val count = dao.countScenesInProject(first.id)
            return first.toDomain(count)
        }
        val now = System.currentTimeMillis()
        val defaultFolder = ProjectFolder(
            id = RulerDatabase.DEFAULT_PROJECT_ID,
            name = "My Measurements",
            notes = "Default measurement workspace",
            accentColorHex = BeamColorPreset.ORANGE.hex,
            sceneCount = 0,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        dao.upsertProject(defaultFolder.toEntity())
        return defaultFolder
    }

    override suspend fun getProjectById(projectId: String): ProjectFolder? {
        val entity = dao.getProjectById(projectId) ?: return null
        val count = dao.countScenesInProject(projectId)
        return entity.toDomain(count)
    }

    override suspend fun createOrUpdateProject(project: ProjectFolder) {
        dao.upsertProject(project.copy(updatedAtMillis = System.currentTimeMillis()).toEntity())
    }

    override suspend fun deleteProject(projectId: String) {
        dao.deleteProjectById(projectId)
    }

    override suspend fun getSceneById(sceneId: String): SavedScene? {
        return dao.getSceneById(sceneId)?.toDomain()
    }

    override suspend fun saveScene(scene: SavedScene) {
        if (dao.getProjectById(scene.projectId) == null) {
            ensureDefaultProject()
        }
        val targetProjectId = if (dao.getProjectById(scene.projectId) != null) {
            scene.projectId
        } else {
            ensureDefaultProject().id
        }
        dao.upsertScene(scene.copy(projectId = targetProjectId).toEntity())
        dao.touchProject(targetProjectId, System.currentTimeMillis())
    }

    override suspend fun deleteScene(sceneId: String) {
        dao.deleteSceneById(sceneId)
    }

    private fun ProjectWithCountRow.toDomain(): ProjectFolder = ProjectFolder(
        id = id,
        name = name,
        notes = notes,
        accentColorHex = accentColorHex,
        sceneCount = sceneCount,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    private fun ProjectEntity.toDomain(sceneCount: Int): ProjectFolder = ProjectFolder(
        id = id,
        name = name,
        notes = notes,
        accentColorHex = accentColorHex,
        sceneCount = sceneCount,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    private fun ProjectFolder.toEntity(): ProjectEntity = ProjectEntity(
        id = id,
        name = name,
        notes = notes,
        accentColorHex = accentColorHex,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    private fun SavedSceneEntity.toDomain(): SavedScene {
        val sourceType = runCatching { SceneSourceType.valueOf(sourceTypeName) }
            .getOrDefault(SceneSourceType.AR_MULTI_SCENE)
        return SavedScene(
            id = id,
            projectId = projectId,
            title = title,
            sourceType = sourceType,
            items = SceneJsonCodec.decodeItems(itemsJson),
            notes = notes,
            snapshotPath = snapshotPath,
            sourcePhotoPath = sourcePhotoPath,
            referenceMetersPerNormUnit = referenceMetersPerNormUnit,
            createdAtMillis = createdAtMillis
        )
    }

    private fun SavedScene.toEntity(): SavedSceneEntity = SavedSceneEntity(
        id = id,
        projectId = projectId,
        title = title,
        sourceTypeName = sourceType.name,
        itemsJson = SceneJsonCodec.encodeItems(items),
        notes = notes,
        snapshotPath = snapshotPath,
        sourcePhotoPath = sourcePhotoPath,
        referenceMetersPerNormUnit = referenceMetersPerNormUnit,
        createdAtMillis = createdAtMillis
    )
}
