package com.ruler.ar.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [MeasurementEntity::class],
    version = 1,
    exportSchema = false
)
abstract class RulerDatabase : RoomDatabase() {
    abstract fun measurementDao(): MeasurementDao
}
