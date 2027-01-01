package com.example.system

import android.app.NotificationManager
import android.content.Context
import com.example.domain.model.IslandConfig
import com.example.domain.model.SystemPopupSuppressionMode
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Applies OS-level visual peeking suppression (SUPPRESSED_EFFECT_PEEK) via Android's
 * NotificationManager.Policy when enabled and DND Policy access is granted,
 * suppressing system & third-party heads-up banners globally while allowing
 * calls, alarms, media, and Island's own overlay to function normally.
 */
@Singleton
class SystemPopupSuppressor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var previousPolicy: NotificationManager.Policy? = null
    private var previousFilter: Int? = null
    private var appliedByIsland: Boolean = false

    fun sync(config: IslandConfig) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val shouldApplyFullDnd = config.masterEnabled &&
            config.suppressSystemPopups &&
            config.popupSuppressionMode == SystemPopupSuppressionMode.FULL_SYSTEM_DND

        if (shouldApplyFullDnd) {
            if (!nm.isNotificationPolicyAccessGranted) {
                Timber.d("DND Policy access not granted; skipping global SUPPRESSED_EFFECT_PEEK")
                return
            }
            if (!appliedByIsland) {
                runCatching {
                    previousPolicy = nm.notificationPolicy
                    previousFilter = nm.currentInterruptionFilter
                    val current = nm.notificationPolicy
                    val suppressedVisuals = current.suppressedVisualEffects or
                        NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK
                    val updatedPolicy = NotificationManager.Policy(
                        NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS or
                            NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA or
                            NotificationManager.Policy.PRIORITY_CATEGORY_SYSTEM or
                            NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or
                            NotificationManager.Policy.PRIORITY_CATEGORY_MESSAGES or
                            NotificationManager.Policy.PRIORITY_CATEGORY_EVENTS or
                            NotificationManager.Policy.PRIORITY_CATEGORY_REMINDERS or
                            NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS,
                        NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                        NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                        suppressedVisuals
                    )
                    nm.notificationPolicy = updatedPolicy
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    appliedByIsland = true
                    Timber.i("Applied global system heads-up popup suppression (SUPPRESSED_EFFECT_PEEK)")
                }.onFailure {
                    Timber.w(it, "Failed to apply global system popup suppression")
                }
            }
        } else if (appliedByIsland) {
            restore(nm)
        }
    }

    private fun restore(nm: NotificationManager) {
        if (!nm.isNotificationPolicyAccessGranted) {
            appliedByIsland = false
            return
        }
        runCatching {
            previousPolicy?.let { nm.notificationPolicy = it }
            previousFilter?.let { nm.setInterruptionFilter(it) }
            Timber.i("Restored previous Android notification policy")
        }.onFailure {
            Timber.w(it, "Failed to restore notification policy")
        }
        previousPolicy = null
        previousFilter = null
        appliedByIsland = false
    }
}
