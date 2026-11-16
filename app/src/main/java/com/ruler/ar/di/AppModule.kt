package com.ruler.ar.di

import android.content.Context
import androidx.room.Room
import com.ruler.ar.data.local.MeasurementDao
import com.ruler.ar.data.local.RulerDatabase
import com.ruler.ar.data.repository.MeasurementRepositoryImpl
import com.ruler.ar.domain.repository.MeasurementRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindMeasurementRepository(
        impl: MeasurementRepositoryImpl
    ): MeasurementRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideRulerDatabase(
        @ApplicationContext context: Context
    ): RulerDatabase {
        return Room.databaseBuilder(
            context,
            RulerDatabase::class.java,
            "ruler_ar.db"
        ).build()
    }

    @Provides
    fun provideMeasurementDao(database: RulerDatabase): MeasurementDao {
        return database.measurementDao()
    }
}
