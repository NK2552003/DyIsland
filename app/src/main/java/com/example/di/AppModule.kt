package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.data.local.IslandDatabase
import com.example.data.local.NotificationHistoryDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideIslandDatabase(@ApplicationContext context: Context): IslandDatabase {
        return Room.databaseBuilder(
            context,
            IslandDatabase::class.java,
            "island_history.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }

    @Provides
    @Singleton
    fun provideNotificationHistoryDao(db: IslandDatabase): NotificationHistoryDao {
        return db.notificationHistoryDao()
    }
}
