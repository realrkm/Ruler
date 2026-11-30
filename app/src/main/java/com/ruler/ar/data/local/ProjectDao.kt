package com.ruler.ar.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {

    @Query(
        """
        SELECT p.id, p.name, p.notes, p.accentColorHex, p.createdAtMillis, p.updatedAtMillis,
               COUNT(s.id) AS sceneCount
        FROM projects p
        LEFT JOIN saved_scenes s ON s.projectId = p.id
        GROUP BY p.id
        ORDER BY p.updatedAtMillis DESC
        """
    )
    fun observeProjectsWithCounts(): Flow<List<ProjectWithCountRow>>

    @Query("SELECT * FROM projects ORDER BY updatedAtMillis DESC")
    suspend fun getAllProjects(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: ProjectEntity)

    @Query("UPDATE projects SET updatedAtMillis = :updatedAtMillis WHERE id = :projectId")
    suspend fun touchProject(projectId: String, updatedAtMillis: Long)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)

    @Query("SELECT * FROM saved_scenes WHERE projectId = :projectId ORDER BY createdAtMillis DESC")
    fun observeScenesByProject(projectId: String): Flow<List<SavedSceneEntity>>

    @Query("SELECT * FROM saved_scenes ORDER BY createdAtMillis DESC")
    fun observeAllScenes(): Flow<List<SavedSceneEntity>>

    @Query("SELECT * FROM saved_scenes WHERE id = :sceneId LIMIT 1")
    suspend fun getSceneById(sceneId: String): SavedSceneEntity?

    @Query("SELECT COUNT(*) FROM saved_scenes WHERE projectId = :projectId")
    suspend fun countScenesInProject(projectId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScene(entity: SavedSceneEntity)

    @Query("DELETE FROM saved_scenes WHERE id = :sceneId")
    suspend fun deleteSceneById(sceneId: String)
}
