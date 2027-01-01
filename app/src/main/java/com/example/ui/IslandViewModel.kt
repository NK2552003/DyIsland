package com.example.ui

import android.os.Debug
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.cutout.CutoutDetector
import com.example.core.haptics.IslandHaptics
import com.example.core.memory.BitmapCacheManager
import com.example.core.permissions.PermissionSnapshot
import com.example.core.permissions.PermissionStatusChecker
import com.example.data.local.NotificationHistoryEntity
import com.example.data.local.NotificationHistoryRepository
import com.example.data.preferences.IslandSettingsRepository
import com.example.domain.model.CameraPlacementMode
import com.example.domain.model.GestureAction
import com.example.domain.model.GestureType
import com.example.domain.model.IdlePillStyle
import com.example.domain.model.IslandBorderStyle
import com.example.domain.model.IslandConfig
import com.example.domain.model.IslandUiState
import com.example.domain.model.MusicVisualizerStyle
import com.example.domain.model.NotchShape
import com.example.domain.model.SystemPopupSuppressionMode
import com.example.domain.model.TrayTool
import com.example.domain.statemachine.IslandStateMachine
import com.example.feature.IslandFeatureCoordinator
import com.example.feature.battery.BatteryFeatureModule
import com.example.feature.shortcuts.InstalledAppEntry
import com.example.feature.shortcuts.QuickActionsModule
import com.example.overlay.IslandActionBridge
import com.example.overlay.IslandCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class PerformanceHudState(
    val totalFrames: Long = 0L,
    val jankyFrames: Long = 0L,
    val pssOrHeapMb: Float = 0f,
    val bitmapCacheKb: Int = 0
) {
    val smoothPercent: Int
        get() = if (totalFrames <= 0L) 100 else (((totalFrames - jankyFrames) * 100L) / totalFrames).toInt()
}

@HiltViewModel
class IslandViewModel @Inject constructor(
    private val stateMachine: IslandStateMachine,
    private val settingsRepository: IslandSettingsRepository,
    private val historyRepository: NotificationHistoryRepository,
    private val permissionChecker: PermissionStatusChecker,
    private val cutoutDetector: CutoutDetector,
    private val featureCoordinator: IslandFeatureCoordinator,
    private val batteryModule: BatteryFeatureModule,
    private val quickActionsModule: QuickActionsModule,
    val actionBridge: IslandActionBridge,
    val bitmapCache: BitmapCacheManager,
    val haptics: IslandHaptics
) : ViewModel() {

    val islandState: StateFlow<IslandUiState> = stateMachine.state
    val isConfigLoaded: StateFlow<Boolean> = featureCoordinator.isConfigLoaded

    private val _permissions = MutableStateFlow(permissionChecker.checkAll())
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val history: StateFlow<ImmutableList<NotificationHistoryEntity>> = _historyQuery
        .flatMapLatest { q -> historyRepository.searchHistory(q) }
        .map { it.toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), persistentListOf())

    // Live installed apps flow automatically synced whenever any app is installed, updated, or uninstalled
    val installedApps: StateFlow<ImmutableList<InstalledAppEntry>> = quickActionsModule.installedApps

    private val _perfHud = MutableStateFlow(PerformanceHudState())
    val perfHud: StateFlow<PerformanceHudState> = _perfHud.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        quickActionsModule.ensureMonitoring()
        refreshSystemStatus()
        loadInstalledApps()
    }

    fun refreshSystemStatus() {
        val snap = permissionChecker.checkAll()
        _permissions.value = snap
        stateMachine.updateCutout(cutoutDetector.detect())
        featureCoordinator.refreshPermissionGatedModules()
        refreshMemorySnapshot()
    }

    fun refreshMemorySnapshot() {
        val runtime = Runtime.getRuntime()
        val jvmUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024f * 1024f)
        val nativeMb = Debug.getNativeHeapAllocatedSize() / (1024f * 1024f)
        _perfHud.update {
            it.copy(
                pssOrHeapMb = jvmUsedMb + nativeMb,
                bitmapCacheKb = bitmapCache.cacheSizeKb()
            )
        }
    }

    fun recordJankFrame(isJank: Boolean) {
        _perfHud.update { cur ->
            cur.copy(
                totalFrames = cur.totalFrames + 1L,
                jankyFrames = if (isJank) cur.jankyFrames + 1L else cur.jankyFrames
            )
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            quickActionsModule.refreshInstalledApps()
        }
    }

    fun updateConfig(transform: (IslandConfig) -> IslandConfig) {
        viewModelScope.launch {
            settingsRepository.updateConfig(transform)
        }
    }

    fun completeOnboarding() {
        updateConfig { it.copy(onboardingCompleted = true) }
    }

    /**
     * Mutually exclusive Auto vs Manual placement setter.
     * Turning Auto ON switches cameraPlacementMode to AUTO.
     * Turning Auto OFF switches to Manual using the current detected form factor (Attached or Floating).
     */
    fun setAutoDetectNotch(enabled: Boolean) {
        val currentlyAttached = islandState.value.useAttachedNotch
        updateConfig { cfg ->
            if (enabled) {
                cfg.copy(
                    autoDetectNotch = true,
                    cameraPlacementMode = CameraPlacementMode.AUTO
                )
            } else {
                cfg.copy(
                    autoDetectNotch = false,
                    cameraPlacementMode = if (currentlyAttached) {
                        CameraPlacementMode.ATTACHED_TOP_NOTCH
                    } else {
                        CameraPlacementMode.FLOATING_PILL
                    }
                )
            }
        }
    }

    fun setCameraPlacementMode(mode: CameraPlacementMode) {
        updateConfig { cfg ->
            cfg.copy(
                autoDetectNotch = (mode == CameraPlacementMode.AUTO),
                cameraPlacementMode = mode
            )
        }
    }

    fun setNotchShape(shape: NotchShape) {
        updateConfig { it.copy(notchShape = shape) }
    }

    fun setIdlePillStyle(style: IdlePillStyle) {
        updateConfig { cfg ->
            cfg.copy(
                idlePillStyle = style,
                keepIdlePillVisible = style != IdlePillStyle.HIDDEN
            )
        }
    }

    fun setBorderStyle(style: IslandBorderStyle) {
        updateConfig { cfg ->
            cfg.copy(
                borderStyle = style,
                liquidGlassSheen = style == IslandBorderStyle.LIQUID_GLASS,
                glowBorderEnabled = style == IslandBorderStyle.DYNAMIC_GLOW
            )
        }
    }

    fun setVisualizerStyle(style: MusicVisualizerStyle) {
        updateConfig { cfg ->
            cfg.copy(
                visualizerStyle = style,
                showEqualizer = style != MusicVisualizerStyle.OFF
            )
        }
    }

    fun setGestureMapping(gesture: GestureType, action: GestureAction) {
        updateConfig { cfg ->
            val updated = cfg.gestureMap.toMutableMap().apply { put(gesture, action) }
            cfg.copy(gestureMap = updated)
        }
    }

    fun toggleBlockedNotificationPackage(packageName: String) {
        updateConfig { cfg ->
            val next = cfg.blockedNotificationPackages.toMutableSet()
            if (!next.add(packageName)) next.remove(packageName)
            cfg.copy(blockedNotificationPackages = next)
        }
    }

    fun toggleQuickShortcutPackage(packageName: String) {
        updateConfig { cfg ->
            val next = cfg.quickShortcutPackages.toMutableList()
            if (packageName in next) {
                next.remove(packageName)
            } else if (next.size < 6) {
                next.add(packageName)
            }
            cfg.copy(quickShortcutPackages = next)
        }
    }

    fun toggleFavoriteTrayTool(tool: TrayTool) {
        updateConfig { cfg ->
            val current = cfg.favoriteTrayTools.ifEmpty { IslandConfig.defaultFavoriteTrayTools() }
            val next = current.toMutableList()
            if (tool in next) {
                if (next.size > 1) next.remove(tool)
            } else if (next.size < 8) {
                next.add(tool)
            }
            cfg.copy(favoriteTrayTools = next)
        }
    }

    fun setPopupSuppressionMode(mode: SystemPopupSuppressionMode) {
        updateConfig { cfg ->
            cfg.copy(
                suppressSystemPopups = mode != SystemPopupSuppressionMode.OFF,
                popupSuppressionMode = mode
            )
        }
    }

    fun resetConfigDefaults() {
        viewModelScope.launch {
            settingsRepository.resetDefaults()
            _statusBanner.value = "Restored monochrome default settings"
        }
    }

    suspend fun exportBackupJson(): String = settingsRepository.exportBackupJson()

    fun importBackupJson(raw: String) {
        viewModelScope.launch {
            val res = settingsRepository.importBackupJson(raw)
            _statusBanner.value = if (res.isSuccess) {
                "Backup restored successfully"
            } else {
                "Invalid backup file: ${res.exceptionOrNull()?.localizedMessage ?: "parse error"}"
            }
        }
    }

    fun setHistoryQuery(query: String) {
        _historyQuery.value = query
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { historyRepository.deleteById(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearAll()
            _statusBanner.value = "Notification history cleared"
        }
    }

    fun pruneHistoryNow() {
        viewModelScope.launch {
            val cfg = islandState.value.config
            val count = historyRepository.prune(cfg.maxHistoryEntries, cfg.historyRetentionDays)
            _statusBanner.value = "Pruned $count old entries"
        }
    }

    // Real hardware & live module triggers for Studio live stage
    fun startRealTimer(minutes: Int) {
        actionBridge.send(IslandCommand.TimerStartPreset(minutes * 60_000L, "${minutes}m Timer"))
    }

    fun toggleRealStopwatch() {
        actionBridge.send(IslandCommand.StopwatchToggle)
    }

    fun toggleRealFlashlight() {
        actionBridge.send(IslandCommand.ToggleFlashlight)
    }

    fun cycleRealRinger() {
        actionBridge.send(IslandCommand.CycleRingerMode)
    }

    fun inspectRealBattery() {
        batteryModule.emitBatterySnapshot(forceShow = true, lowAlert = false)
    }

    fun openRealQuickActions() {
        actionBridge.send(IslandCommand.OpenQuickActions)
    }

    fun togglePreviewExpand() {
        stateMachine.toggleExpandCollapse()
    }

    fun onSelectOverlayEvent(eventId: String) {
        stateMachine.expand(eventId)
    }

    fun onCollapseOverlay() {
        stateMachine.collapse()
    }

    fun onInlineReplyFocusChanged(focused: Boolean, eventId: String?) {
        stateMachine.setInlineReplyActive(focused, eventId)
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun permissionIntents() = permissionChecker
}
