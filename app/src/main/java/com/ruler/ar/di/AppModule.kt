package com.ruler.ar.di

import android.content.Context
import androidx.room.Room
import com.ruler.ar.data.local.ProjectDao
import com.ruler.ar.data.local.RulerDatabase
import com.ruler.ar.data.repository.ProjectRepositoryImpl
import com.ruler.ar.domain.repository.ProjectRepository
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
    abstract fun bindProjectRepository(
        impl: ProjectRepositoryImpl
    ): ProjectRepository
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
        )
            .addMigrations(RulerDatabase.MIGRATION_1_2)
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }

    @Provides
    fun provideProjectDao(database: RulerDatabase): ProjectDao {
        return database.projectDao()
    }
}
