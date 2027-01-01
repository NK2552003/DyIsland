package com.example.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.NotificationHistoryRepository
import com.example.data.preferences.IslandSettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.util.concurrent.TimeUnit

@HiltWorker
class HistoryPruneWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val historyRepository: NotificationHistoryRepository,
    private val settingsRepository: IslandSettingsRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val config = settingsRepository.configFlow.first()
            val pruned = historyRepository.prune(
                maxRows = config.maxHistoryEntries,
                retentionDays = config.historyRetentionDays
            )
            Timber.d("HistoryPruneWorker pruned %d stale notification rows", pruned)
            Result.success()
        }.getOrElse {
            Timber.w(it, "HistoryPruneWorker failed")
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "island_history_prune_periodic"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<HistoryPruneWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
