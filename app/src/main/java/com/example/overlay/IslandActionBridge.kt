package com.example.overlay

import android.content.Context
import android.content.Intent
import com.example.domain.model.GestureAction
import com.example.domain.model.GestureType
import com.example.domain.statemachine.IslandStateMachine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decoupled command bus between the Island overlay/preview UI and concrete feature controllers.
 */
sealed interface IslandCommand {
    data object MediaPlayPause : IslandCommand
    data object MediaNext : IslandCommand
    data object MediaPrevious : IslandCommand
    data class MediaSeekTo(val positionMs: Long) : IslandCommand
    data class SendInlineReply(val notificationKey: String, val text: String) : IslandCommand
    data class TriggerNotificationAction(val notificationKey: String, val actionId: String) : IslandCommand
    data class DismissNotification(val notificationKey: String, val eventId: String) : IslandCommand
    data class OpenNotification(val notificationKey: String, val packageName: String?) : IslandCommand
    data object AnswerCall : IslandCommand
    data object DeclineCall : IslandCommand
    data object TimerTogglePlayPause : IslandCommand
    data object TimerReset : IslandCommand
    data class TimerStartPreset(val durationMs: Long, val label: String) : IslandCommand
    data object StopwatchToggle : IslandCommand
    data object StopwatchLap : IslandCommand
    data object StopwatchReset : IslandCommand
    data object ToggleFlashlight : IslandCommand
    data object CycleRingerMode : IslandCommand
    data object OpenQuickActions : IslandCommand
    data object VoiceRecordToggle : IslandCommand
    data object VoiceRecordPauseResume : IslandCommand
    data object VoiceRecordStop : IslandCommand
    data object ScreenRecordToggle : IslandCommand
    data object ScreenRecordStop : IslandCommand
    data object ToggleClockPill : IslandCommand
    data object OpenSystemAlarms : IslandCommand
    data object AccessibilityScreenshot : IslandCommand
    data object AccessibilityLockScreen : IslandCommand
    data object AccessibilityQuickSettings : IslandCommand
    data object AccessibilityNotificationsShade : IslandCommand
    data object AccessibilityPowerDialog : IslandCommand
    data class LaunchPackage(val packageName: String) : IslandCommand
}

@Singleton
class IslandActionBridge @Inject constructor(
    @ApplicationContext private val context: Context,
    private val stateMachine: IslandStateMachine
) {
    private val _commands = MutableSharedFlow<IslandCommand>(extraBufferCapacity = 32)
    val commands: SharedFlow<IslandCommand> = _commands.asSharedFlow()

    fun send(command: IslandCommand) {
        when (command) {
            is IslandCommand.LaunchPackage -> launchApp(command.packageName)
            else -> {
                stateMachine.notifyUserInteraction()
                _commands.tryEmit(command)
            }
        }
    }

    fun handleGesture(gesture: GestureType) {
        val ui = stateMachine.state.value
        val resolvedAction = stateMachine.resolveGesture(gesture)

        // Touching the idle dot/notch pill opens the Favorite Feature & Accessibility Tray
        if (ui.mode == com.example.domain.model.IslandMode.Idle &&
            ui.primaryEvent == null &&
            ui.config.idleTapOpensTray &&
            (resolvedAction == GestureAction.EXPAND_OR_COLLAPSE ||
                resolvedAction == GestureAction.OPEN_QUICK_ACTIONS ||
                gesture == GestureType.TAP ||
                gesture == GestureType.SWIPE_DOWN)
        ) {
            send(IslandCommand.OpenQuickActions)
            return
        }

        when (resolvedAction) {
            GestureAction.EXPAND_OR_COLLAPSE -> {
                if (ui.mode == com.example.domain.model.IslandMode.Expanded &&
                    ui.primaryEvent is com.example.domain.model.IslandEvent.QuickActions
                ) {
                    stateMachine.dismissCurrent()
                } else {
                    stateMachine.toggleExpandCollapse()
                }
            }
            GestureAction.OPEN_APP -> {
                val primary = ui.primaryEvent
                val pkg = primary?.packageName
                if (primary is com.example.domain.model.IslandEvent.Notification) {
                    send(IslandCommand.OpenNotification(primary.notificationKey, pkg))
                } else if (!pkg.isNullOrBlank()) {
                    launchApp(pkg)
                } else if (primary == null && ui.config.idleTapOpensTray) {
                    send(IslandCommand.OpenQuickActions)
                } else {
                    stateMachine.toggleExpandCollapse()
                }
            }
            GestureAction.DISMISS_CURRENT -> {
                val primary = ui.primaryEvent
                if (primary is com.example.domain.model.IslandEvent.Notification) {
                    send(IslandCommand.DismissNotification(primary.notificationKey, primary.id))
                } else {
                    stateMachine.dismissCurrent()
                }
            }
            GestureAction.CYCLE_NEXT -> stateMachine.cycleActivity(forward = true)
            GestureAction.CYCLE_PREVIOUS -> stateMachine.cycleActivity(forward = false)
            GestureAction.TOGGLE_MEDIA_PLAY_PAUSE -> send(IslandCommand.MediaPlayPause)
            GestureAction.MEDIA_NEXT -> send(IslandCommand.MediaNext)
            GestureAction.MEDIA_PREVIOUS -> send(IslandCommand.MediaPrevious)
            GestureAction.TOGGLE_FLASHLIGHT -> send(IslandCommand.ToggleFlashlight)
            GestureAction.CYCLE_RINGER -> send(IslandCommand.CycleRingerMode)
            GestureAction.OPEN_QUICK_ACTIONS -> send(IslandCommand.OpenQuickActions)
            GestureAction.NONE -> Unit
        }
    }

    private fun launchApp(packageName: String) {
        runCatching {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                stateMachine.collapse()
            }
        }.onFailure {
            Timber.w(it, "Failed to launch package %s", packageName)
        }
    }
}
