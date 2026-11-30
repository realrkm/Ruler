package com.ruler.ar.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ruler.ar.domain.model.BeamColorPreset
import com.ruler.ar.domain.model.SceneSourceType
import com.ruler.ar.domain.serialization.SceneJsonCodec

@Database(
    entities = [ProjectEntity::class, SavedSceneEntity::class],
    version = 2,
    exportSchema = false
)
abstract class RulerDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao

    companion object {
        const val DEFAULT_PROJECT_ID = "default_project"
        const val LEGACY_PROJECT_ID = "legacy_v1_project"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `projects` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `accentColorHex` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_scenes` (
                        `id` TEXT NOT NULL,
                        `projectId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `sourceTypeName` TEXT NOT NULL,
                        `itemsJson` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `snapshotPath` TEXT,
                        `sourcePhotoPath` TEXT,
                        `referenceMetersPerNormUnit` REAL,
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_saved_scenes_projectId` ON `saved_scenes` (`projectId`)"
                )

                val now = System.currentTimeMillis()
                val defaultValues = ContentValues().apply {
                    put("id", DEFAULT_PROJECT_ID)
                    put("name", "My Measurements")
                    put("notes", "Default workspace project")
                    put("accentColorHex", BeamColorPreset.ORANGE.hex)
                    put("createdAtMillis", now)
                    put("updatedAtMillis", now)
                }
                db.insert("projects", SQLiteDatabase.CONFLICT_IGNORE, defaultValues)

                runCatching {
                    db.query(
                        "SELECT id, name, modeName, pointsJson, createdAtMillis, snapshotPath FROM measurement_sessions"
                    ).use { cursor ->
                        if (cursor.moveToFirst()) {
                            val legacyFolder = ContentValues().apply {
                                put("id", LEGACY_PROJECT_ID)
                                put("name", "Legacy Measurements")
                                put("notes", "Automatically migrated from Ruler AR v1")
                                put("accentColorHex", BeamColorPreset.CYAN.hex)
                                put("createdAtMillis", now)
                                put("updatedAtMillis", now)
                            }
                            db.insert("projects", SQLiteDatabase.CONFLICT_IGNORE, legacyFolder)

                            do {
                                val id = cursor.getString(0) ?: continue
                                val name = cursor.getString(1) ?: "Measurement"
                                val modeName = cursor.getString(2) ?: "TAPE"
                                val pointsJson = cursor.getString(3) ?: "[]"
                                val createdAt = cursor.getLong(4)
                                val snapshotPath = if (cursor.isNull(5)) null else cursor.getString(5)

                                val items = SceneJsonCodec.migrateLegacyV1Points(
                                    name = name,
                                    modeName = modeName,
                                    pointsJson = pointsJson,
                                    createdAtMillis = createdAt
                                )
                                val sceneValues = ContentValues().apply {
                                    put("id", id)
                                    put("projectId", LEGACY_PROJECT_ID)
                                    put("title", name)
                                    put("sourceTypeName", SceneSourceType.LEGACY_V1.name)
                                    put("itemsJson", SceneJsonCodec.encodeItems(items))
                                    put("notes", "Migrated v1 $modeName measurement")
                                    put("snapshotPath", snapshotPath)
                                    putNull("sourcePhotoPath")
                                    putNull("referenceMetersPerNormUnit")
                                    put("createdAtMillis", createdAt)
                                }
                                db.insert("saved_scenes", SQLiteDatabase.CONFLICT_REPLACE, sceneValues)
                            } while (cursor.moveToNext())
                        }
                    }
                }

                db.execSQL("DROP TABLE IF EXISTS `measurement_sessions`")
            }
        }
    }
}
