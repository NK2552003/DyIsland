package com.example.feature

import android.content.Context
import com.example.data.local.NotificationHistoryRepository
import com.example.data.preferences.IslandSettingsRepository
import com.example.domain.statemachine.IslandStateMachine
import com.example.feature.battery.BatteryFeatureModule
import com.example.feature.bluetooth.BluetoothFeatureModule
import com.example.feature.calls.CallFeatureModule
import com.example.feature.clock.ClockFeatureModule
import com.example.feature.music.MusicFeatureModule
import com.example.feature.notifications.NotificationEventBridge
import com.example.feature.recording.ScreenRecordController
import com.example.feature.recording.VoiceRecorderModule
import com.example.feature.shortcuts.QuickActionsModule
import com.example.feature.system.RingerFlashlightModule
import com.example.feature.timer.TimerStopwatchModule
import com.example.overlay.IslandActionBridge
import com.example.overlay.IslandCommand
import com.example.system.AccessibilityActionsBridge
import com.example.system.IslandKeepAliveService
import com.example.system.SystemPopupSuppressor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates every independent feature module's Flow<IslandSignal> into the single
 * IslandStateMachine and routes overlay commands back to concrete controllers.
 */
@Singleton
class IslandFeatureCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val stateMachine: IslandStateMachine,
    private val settingsRepository: IslandSettingsRepository,
    private val historyRepository: NotificationHistoryRepository,
    private val actionBridge: IslandActionBridge,
    private val systemPopupSuppressor: SystemPopupSuppressor,
    private val accessibilityActionsBridge: AccessibilityActionsBridge,
    private val musicModule: MusicFeatureModule,
    private val notificationBridge: NotificationEventBridge,
    private val callModule: CallFeatureModule,
    private val timerModule: TimerStopwatchModule,
    private val clockModule: ClockFeatureModule,
    private val voiceRecorderModule: VoiceRecorderModule,
    private val screenRecordController: ScreenRecordController,
    private val batteryModule: BatteryFeatureModule,
    private val bluetoothModule: BluetoothFeatureModule,
    private val ringerFlashlightModule: RingerFlashlightModule,
    private val quickActionsModule: QuickActionsModule
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    private val _isConfigLoaded = MutableStateFlow(false)
    val isConfigLoaded: StateFlow<Boolean> = _isConfigLoaded.asStateFlow()

    private val modules: List<IslandFeatureModule> = listOf(
        musicModule,
        notificationBridge,
        callModule,
        timerModule,
        clockModule,
        voiceRecorderModule,
        screenRecordController,
        batteryModule,
        bluetoothModule,
        ringerFlashlightModule,
        quickActionsModule
    )

    fun start() {
        if (started) {
            musicModule.start()
            callModule.start()
            return
        }
        started = true
        Timber.i("IslandFeatureCoordinator starting %d modules", modules.size)

        modules.forEach { it.start() }

        // Keep IslandStateMachine, keep-alive persistence, and OS popup suppression synced with DataStore
        scope.launch {
            settingsRepository.configFlow.collect { config ->
                stateMachine.updateConfig(config)
                systemPopupSuppressor.sync(config)
                IslandKeepAliveService.sync(
                    context = context,
                    enabled = config.masterEnabled && config.keepAliveAfterClose
                )
                if (!_isConfigLoaded.value) {
                    _isConfigLoaded.value = true
                }
            }
        }

        // Merge all feature module Flows into the single state machine
        scope.launch {
            merge(*modules.map { it.signals }.toTypedArray()).collect { signal ->
                stateMachine.dispatchSignal(signal)
            }
        }

        // Route UI commands to real system/hardware controllers
        scope.launch {
            actionBridge.commands.collect { cmd ->
                handleCommand(cmd)
            }
        }
    }

    fun refreshPermissionGatedModules() {
        musicModule.start()
        callModule.start()
        systemPopupSuppressor.sync(stateMachine.state.value.config)
    }

    private suspend fun handleCommand(cmd: IslandCommand) {
        when (cmd) {
            IslandCommand.MediaPlayPause -> musicModule.togglePlayPause()
            IslandCommand.MediaNext -> musicModule.skipNext()
            IslandCommand.MediaPrevious -> musicModule.skipPrevious()
            is IslandCommand.MediaSeekTo -> musicModule.seekTo(cmd.positionMs)
            is IslandCommand.SendInlineReply -> {
                if (notificationBridge.sendInlineReply(cmd.notificationKey, cmd.text)) {
                    historyRepository.markReplied(cmd.notificationKey)
                }
            }
            is IslandCommand.TriggerNotificationAction -> {
                notificationBridge.triggerAction(cmd.notificationKey, cmd.actionId)
            }
            is IslandCommand.DismissNotification -> {
                notificationBridge.dismissNotification(cmd.notificationKey, cmd.eventId)
            }
            is IslandCommand.OpenNotification -> {
                notificationBridge.openNotification(cmd.notificationKey, cmd.packageName)
                stateMachine.collapse()
            }
            IslandCommand.AnswerCall -> callModule.answerCall()
            IslandCommand.DeclineCall -> callModule.declineOrEndCall()
            IslandCommand.TimerTogglePlayPause -> timerModule.toggleTimerPlayPause()
            IslandCommand.TimerReset -> timerModule.resetTimer()
            is IslandCommand.TimerStartPreset -> timerModule.startTimer(cmd.durationMs, cmd.label)
            IslandCommand.StopwatchToggle -> timerModule.toggleStopwatch()
            IslandCommand.StopwatchLap -> timerModule.recordLap()
            IslandCommand.StopwatchReset -> timerModule.resetStopwatch()
            IslandCommand.ToggleFlashlight -> ringerFlashlightModule.toggleFlashlight()
            IslandCommand.CycleRingerMode -> ringerFlashlightModule.cycleRingerMode()
            IslandCommand.OpenQuickActions -> quickActionsModule.openQuickActionsHub()
            IslandCommand.VoiceRecordToggle -> voiceRecorderModule.toggleRecording()
            IslandCommand.VoiceRecordPauseResume -> voiceRecorderModule.togglePauseResume()
            IslandCommand.VoiceRecordStop -> voiceRecorderModule.stopRecording()
            IslandCommand.ScreenRecordToggle -> screenRecordController.toggleScreenRecording()
            IslandCommand.ScreenRecordStop -> screenRecordController.stopScreenRecording()
            IslandCommand.ToggleClockPill -> clockModule.toggleClockPill()
            IslandCommand.OpenSystemAlarms -> clockModule.openSystemAlarms()
            IslandCommand.AccessibilityScreenshot -> accessibilityActionsBridge.takeScreenshot()
            IslandCommand.AccessibilityLockScreen -> accessibilityActionsBridge.lockScreen()
            IslandCommand.AccessibilityQuickSettings -> accessibilityActionsBridge.openQuickSettings()
            IslandCommand.AccessibilityNotificationsShade -> accessibilityActionsBridge.openNotificationsShade()
            IslandCommand.AccessibilityPowerDialog -> accessibilityActionsBridge.openPowerDialog()
            is IslandCommand.LaunchPackage -> Unit // Handled directly in ActionBridge
        }
    }
}
