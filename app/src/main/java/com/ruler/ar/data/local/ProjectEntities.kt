package com.ruler.ar.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val notes: String,
    val accentColorHex: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "saved_scenes",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"])]
)
data class SavedSceneEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val sourceTypeName: String,
    val itemsJson: String,
    val notes: String,
    val snapshotPath: String?,
    val sourcePhotoPath: String?,
    val referenceMetersPerNormUnit: Float?,
    val createdAtMillis: Long
)

data class ProjectWithCountRow(
    val id: String,
    val name: String,
    val notes: String,
    val accentColorHex: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val sceneCount: Int
)
