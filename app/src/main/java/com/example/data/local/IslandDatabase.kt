package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [NotificationHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class IslandDatabase : RoomDatabase() {
    abstract fun notificationHistoryDao(): NotificationHistoryDao
}
