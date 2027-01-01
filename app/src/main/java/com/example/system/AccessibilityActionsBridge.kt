package com.example.system

import android.accessibilityservice.AccessibilityService
import com.example.domain.statemachine.IslandStateMachine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cleanly routes real AccessibilityService global actions (Take Screenshot, Lock Screen,
 * Open Quick Settings, Open Notifications Shade, Power Dialog) from the Favorite Tray
 * to the connected IslandAccessibilityService without holding leaked Activity references.
 */
@Singleton
class AccessibilityActionsBridge @Inject constructor(
    private val stateMachine: IslandStateMachine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var actionExecutor: ((Int) -> Boolean)? = null

    fun attach(executor: ((Int) -> Boolean)?) {
        actionExecutor = executor
    }

    fun performGlobalAction(globalAction: Int, hideOverlayFirst: Boolean = false): Boolean {
        val exec = actionExecutor
        if (exec == null) {
            Timber.w("AccessibilityService not connected; cannot execute global action %d", globalAction)
            return false
        }
        if (hideOverlayFirst) {
            stateMachine.dismissCurrent()
            scope.launch {
                delay(240L)
                runCatching { exec(globalAction) }
            }
            return true
        }
        stateMachine.collapse()
        return runCatching { exec(globalAction) }.getOrDefault(false)
    }

    fun takeScreenshot(): Boolean =
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, hideOverlayFirst = true)

    fun lockScreen(): Boolean =
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)

    fun openQuickSettings(): Boolean =
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)

    fun openNotificationsShade(): Boolean =
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)

    fun openPowerDialog(): Boolean =
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)
}
