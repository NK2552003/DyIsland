package com.example.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.worker.HistoryPruneWorker
import timber.log.Timber

/**
 * Handles BOOT_COMPLETED and MY_PACKAGE_REPLACED to re-enqueue WorkManager Room pruning
 * and restart Island's persistent keep-alive service when configured.
 */
class IslandBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            Timber.i("IslandBootReceiver received %s; scheduling maintenance & keep-alive", action)
            runCatching {
                HistoryPruneWorker.schedule(context.applicationContext)
            }
            runCatching {
                IslandKeepAliveService.sync(context.applicationContext, enabled = true)
            }
        }
    }
}
