package com.example.feature.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.local.NotificationHistoryEntity
import com.example.data.local.NotificationHistoryRepository
import com.example.domain.model.SystemPopupSuppressionMode
import com.example.domain.statemachine.IslandStateMachine
import com.example.feature.music.MusicFeatureModule
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * Real Android NotificationListenerService.
 * Runs parsing and Room history persistence strictly off the main thread,
 * enforces per-app notification filtering, suppresses duplicate system popups
 * when configured, and bootstraps MediaSessionManager.
 */
@AndroidEntryPoint
class IslandNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var bridge: NotificationEventBridge
    @Inject lateinit var historyRepository: NotificationHistoryRepository
    @Inject lateinit var stateMachine: IslandStateMachine
    @Inject lateinit var musicModule: MusicFeatureModule

    private var serviceScope: CoroutineScope? = null
    private val suppressedPopupKeys = ConcurrentHashMap<String, Long>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        Timber.i("IslandNotificationListenerService connected")
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        stateMachine.setServiceConnectionStatus(notificationListenerConnected = true)
        bridge.attachCancelHandler { key ->
            suppressedPopupKeys.remove(key)
            runCatching { cancelNotification(key) }
        }
        musicModule.onNotificationListenerConnected()

        // Hydrate any currently active navigation/download/call notifications
        serviceScope?.launch {
            runCatching { activeNotifications }.getOrNull()?.forEach { sbn ->
                val cfg = stateMachine.state.value.config
                if (sbn.packageName != packageName && sbn.packageName !in cfg.blockedNotificationPackages) {
                    bridge.onNotificationPosted(sbn, autoExpandAlerts = false)
                }
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val cfg = stateMachine.state.value.config
        if (!cfg.masterEnabled || sbn.packageName in cfg.blockedNotificationPackages) return

        serviceScope?.launch {
            val meta = bridge.onNotificationPosted(sbn, autoExpandAlerts = true)
            if (meta != null && cfg.notificationsEnabled) {
                historyRepository.recordNotification(
                    entry = NotificationHistoryEntity(
                        notificationKey = sbn.key,
                        packageName = sbn.packageName,
                        appName = meta.appName,
                        title = meta.title,
                        body = meta.body,
                        category = meta.category,
                        timestampMs = sbn.postTime
                    ),
                    maxRows = cfg.maxHistoryEntries
                )

                // Immediately dismiss duplicate system heads-up popup when DISMISS_TO_ISLAND is enabled
                if (cfg.suppressSystemPopups &&
                    cfg.popupSuppressionMode == SystemPopupSuppressionMode.DISMISS_TO_ISLAND &&
                    !sbn.isOngoing &&
                    sbn.isClearable
                ) {
                    suppressedPopupKeys[sbn.key] = System.currentTimeMillis()
                    runCatching { cancelNotification(sbn.key) }
                }
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val suppressedAt = suppressedPopupKeys.remove(sbn.key)
        if (suppressedAt != null && (System.currentTimeMillis() - suppressedAt) < 4_000L) {
            // Cancelled by Island to hide the duplicate system popup — keep Island's live preview visible!
            return
        }
        bridge.onNotificationRemoved(sbn)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Timber.i("IslandNotificationListenerService disconnected")
        stateMachine.setServiceConnectionStatus(notificationListenerConnected = false)
        bridge.attachCancelHandler(null)
        serviceScope?.cancel()
        serviceScope = null
    }

    override fun onDestroy() {
        bridge.attachCancelHandler(null)
        serviceScope?.cancel()
        serviceScope = null
        super.onDestroy()
    }
}
