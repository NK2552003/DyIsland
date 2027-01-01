package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "notification_history",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["packageName"])
    ]
)
data class NotificationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val notificationKey: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val body: String,
    val category: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val wasReplied: Boolean = false
)
