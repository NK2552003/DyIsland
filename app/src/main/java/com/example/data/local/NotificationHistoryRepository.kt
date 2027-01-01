package com.example.data.local

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHistoryRepository @Inject constructor(
    private val dao: NotificationHistoryDao
) {
    fun observeHistory(limit: Int = 200): Flow<List<NotificationHistoryEntity>> =
        dao.observeHistory(limit)

    fun searchHistory(query: String, limit: Int = 200): Flow<List<NotificationHistoryEntity>> =
        if (query.isBlank()) dao.observeHistory(limit) else dao.searchHistory(query.trim(), limit)

    suspend fun recordNotification(
        entry: NotificationHistoryEntity,
        maxRows: Int
    ) {
        dao.insert(entry)
        dao.pruneExceedingCount(maxRows.coerceIn(50, 1000))
    }

    suspend fun markReplied(notificationKey: String) {
        dao.markReplied(notificationKey)
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    suspend fun prune(maxRows: Int, retentionDays: Int): Int {
        val cutoffMs = System.currentTimeMillis() - retentionDays.coerceAtLeast(1) * 86_400_000L
        val byAge = dao.pruneOlderThan(cutoffMs)
        val byCount = dao.pruneExceedingCount(maxRows.coerceIn(50, 1000))
        return byAge + byCount
    }
}
