package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationHistoryDao {

    @Query("SELECT * FROM notification_history ORDER BY timestampMs DESC LIMIT :limit")
    fun observeHistory(limit: Int = 200): Flow<List<NotificationHistoryEntity>>

    @Query(
        "SELECT * FROM notification_history " +
            "WHERE appName LIKE '%' || :query || '%' OR title LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' " +
            "ORDER BY timestampMs DESC LIMIT :limit"
    )
    fun searchHistory(query: String, limit: Int = 200): Flow<List<NotificationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: NotificationHistoryEntity): Long

    @Query("UPDATE notification_history SET wasReplied = 1 WHERE notificationKey = :key")
    suspend fun markReplied(key: String)

    @Query("DELETE FROM notification_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notification_history")
    suspend fun clearAll()

    @Query("DELETE FROM notification_history WHERE timestampMs < :cutoffMs")
    suspend fun pruneOlderThan(cutoffMs: Long): Int

    @Query(
        "DELETE FROM notification_history WHERE id NOT IN " +
            "(SELECT id FROM notification_history ORDER BY timestampMs DESC LIMIT :maxRows)"
    )
    suspend fun pruneExceedingCount(maxRows: Int): Int

    @Query("SELECT COUNT(*) FROM notification_history")
    suspend fun count(): Int
}
