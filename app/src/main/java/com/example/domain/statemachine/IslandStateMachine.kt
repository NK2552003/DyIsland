package com.example.domain.statemachine

import com.example.domain.model.CutoutGeometry
import com.example.domain.model.GestureAction
import com.example.domain.model.GestureType
import com.example.domain.model.IslandConfig
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandMode
import com.example.domain.model.IslandSignal
import com.example.domain.model.IslandUiState
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single authoritative state machine for Island overlay.
 * Manages modes: Hidden, Idle, Compact, Expanded, Split.
 * Enforces priority queue: call > timer > navigation > music > charging > notification.
 * Properly auto-collapses expanded views on inactivity or outside-tap and auto-closes transient alerts cleanly.
 */
@Singleton
class IslandStateMachine @Inject constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var dispatcher: CoroutineDispatcher = Dispatchers.Default
    private var autoCollapseJob: Job? = null
    private val transientJobs = mutableMapOf<String, Job>()

    private val eventMap = LinkedHashMap<String, IslandEvent>()
    private val lock = Any()

    private val _state = MutableStateFlow(IslandUiState())
    val state: StateFlow<IslandUiState> = _state.asStateFlow()

    internal fun setDispatcherForTest(testDispatcher: CoroutineDispatcher) {
        dispatcher = testDispatcher
    }

    fun updateConfig(config: IslandConfig) {
        synchronized(lock) {
            val iterator = eventMap.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (!isEventEnabled(entry.value, config)) {
                    transientJobs.remove(entry.key)?.cancel()
                    iterator.remove()
                }
            }
            _state.update { current ->
                recomputeState(current.copy(config = config), requestedMode = current.mode)
            }
        }
    }

    fun updateCutout(cutout: CutoutGeometry) {
        synchronized(lock) {
            _state.update { current ->
                recomputeState(current.copy(cutout = cutout), requestedMode = current.mode)
            }
        }
    }

    fun setScreenOn(isOn: Boolean) {
        synchronized(lock) {
            if (!isOn) {
                autoCollapseJob?.cancel()
            }
            _state.update { current ->
                val next = current.copy(
                    isScreenOn = isOn,
                    isInlineReplyActive = if (!isOn) false else current.isInlineReplyActive,
                    inlineReplyEventId = if (!isOn) null else current.inlineReplyEventId
                )
                recomputeState(next, requestedMode = if (!isOn) IslandMode.Hidden else current.mode)
            }
        }
    }

    fun setFullscreenApp(isFullscreen: Boolean) {
        synchronized(lock) {
            _state.update { current ->
                recomputeState(
                    current.copy(isFullscreenApp = isFullscreen),
                    requestedMode = current.mode
                )
            }
        }
    }

    fun setServiceConnectionStatus(
        overlayConnected: Boolean? = null,
        notificationListenerConnected: Boolean? = null
    ) {
        _state.update { current ->
            current.copy(
                isOverlayServiceConnected = overlayConnected ?: current.isOverlayServiceConnected,
                isNotificationListenerConnected = notificationListenerConnected
                    ?: current.isNotificationListenerConnected
            )
        }
    }

    fun dispatchSignal(signal: IslandSignal) {
        when (signal) {
            is IslandSignal.Upsert -> upsertEvent(signal.event, signal.autoExpand)
            is IslandSignal.Remove -> removeEvent(signal.eventId)
        }
    }

    fun upsertEvent(event: IslandEvent, autoExpand: Boolean = false) {
        synchronized(lock) {
            val current = _state.value
            if (!isEventEnabled(event, current.config)) return

            val previous = eventMap[event.id]
            val isNewEvent = previous == null
            val transitionedToPaused = isPausedTransition(previous, event)
            eventMap[event.id] = event
            enforceQueueBound()

            val collapseDelay = transientDurationMs(event, current.config)
            if (collapseDelay != null && collapseDelay > 0L) {
                scheduleTransientCleanup(event.id, collapseDelay.coerceAtLeast(1500L))
            } else {
                transientJobs.remove(event.id)?.cancel()
            }

            // Prevent jarring auto-expand on notifications unless explicitly enabled
            val shouldActuallyExpand = when (event) {
                is IslandEvent.Notification -> autoExpand && current.config.autoExpandNotifications && current.isScreenOn
                else -> autoExpand && current.isScreenOn
            }

            val targetMode = when {
                shouldActuallyExpand -> IslandMode.Expanded
                current.mode == IslandMode.Expanded && !isNewEvent -> IslandMode.Expanded
                else -> null
            }

            val hasActiveCall = eventMap.values.any { it is IslandEvent.Call }
            val selectId = when {
                shouldActuallyExpand -> event.id
                event is IslandEvent.Notification &&
                    !hasActiveCall &&
                    current.config.sneakPeekNotifications &&
                    current.mode != IslandMode.Expanded -> event.id
                else -> null
            }

            _state.update { st ->
                recomputeState(st, requestedMode = targetMode, selectEventId = selectId)
            }

            val latest = _state.value
            when {
                transitionedToPaused &&
                    latest.mode == IslandMode.Expanded &&
                    latest.primaryEvent?.id == event.id -> {
                    scheduleAutoCollapseIfAllowed(overrideDelayMs = PAUSED_AUTO_COLLAPSE_MS)
                }
                shouldActuallyExpand -> {
                    scheduleAutoCollapseIfAllowed()
                }
            }
        }
    }

    fun removeEvent(eventId: String) {
        synchronized(lock) {
            transientJobs.remove(eventId)?.cancel()
            val removed = eventMap.remove(eventId) ?: return
            _state.update { current ->
                val clearReply = current.inlineReplyEventId == removed.id
                val base = if (clearReply) {
                    current.copy(isInlineReplyActive = false, inlineReplyEventId = null)
                } else current
                val nextMode = if (eventMap.isEmpty() || base.primaryEvent?.id == removed.id) null else base.mode
                recomputeState(base, requestedMode = nextMode)
            }
        }
    }

    /**
     * Purges active events belonging to a package that was uninstalled from the device.
     */
    fun removeEventsForPackage(packageName: String) {
        if (packageName.isBlank()) return
        synchronized(lock) {
            val matchingIds = eventMap.values
                .filter { it.packageName == packageName }
                .map { it.id }
            if (matchingIds.isEmpty()) return
            matchingIds.forEach { id ->
                transientJobs.remove(id)?.cancel()
                eventMap.remove(id)
            }
            _state.update { current ->
                val clearReply = current.inlineReplyEventId in matchingIds
                val base = if (clearReply) {
                    current.copy(isInlineReplyActive = false, inlineReplyEventId = null)
                } else current
                val nextMode = if (eventMap.isEmpty()) null else base.mode
                recomputeState(base, requestedMode = nextMode)
            }
        }
    }

    fun expand(eventId: String? = null) {
        synchronized(lock) {
            autoCollapseJob?.cancel()
            _state.update { current ->
                if (!current.config.masterEnabled || !current.isScreenOn) return@update current
                if (current.activeEvents.isEmpty()) return@update current
                recomputeState(
                    current,
                    requestedMode = IslandMode.Expanded,
                    selectEventId = eventId
                )
            }
            scheduleAutoCollapseIfAllowed()
        }
    }

    fun collapse() {
        synchronized(lock) {
            autoCollapseJob?.cancel()
            val previousPrimary = _state.value.primaryEvent
            _state.update { current ->
                val base = current.copy(isInlineReplyActive = false, inlineReplyEventId = null)
                recomputeState(base, requestedMode = IslandMode.Compact)
            }
            // Ensure transient events (like notifications or quick actions) auto-close cleanly after collapsing
            if (previousPrimary != null) {
                val cfg = _state.value.config
                val transientMs = transientDurationMs(previousPrimary, cfg)
                if (transientMs != null) {
                    scheduleTransientCleanup(previousPrimary.id, 2200L)
                } else if (previousPrimary is IslandEvent.QuickActions) {
                    removeEvent(previousPrimary.id)
                }
            }
        }
    }

    /**
     * Resets the expanded inactivity timer whenever the user interacts with controls inside the expanded pill.
     */
    fun notifyUserInteraction() {
        synchronized(lock) {
            if (_state.value.mode == IslandMode.Expanded && !_state.value.isInlineReplyActive) {
                scheduleAutoCollapseIfAllowed()
            }
        }
    }

    /**
     * Called when the user taps outside the expanded overlay window.
     */
    fun onOutsideTouch() {
        val current = _state.value
        if (current.mode == IslandMode.Expanded) {
            if (current.primaryEvent is IslandEvent.QuickActions) {
                dismissCurrent()
            } else {
                collapse()
            }
        }
    }

    fun toggleExpandCollapse() {
        val currentMode = _state.value.mode
        if (currentMode == IslandMode.Expanded) {
            collapse()
        } else {
            expand()
        }
    }

    fun cycleActivity(forward: Boolean) {
        synchronized(lock) {
            _state.update { current ->
                val size = current.activeEvents.size
                if (size <= 1) return@update current
                val nextIdx = if (forward) {
                    (current.selectedIndex + 1) % size
                } else {
                    (current.selectedIndex - 1 + size) % size
                }
                val primary = current.activeEvents[nextIdx]
                val secondary = current.activeEvents.firstOrNull { it.id != primary.id }
                current.copy(
                    selectedIndex = nextIdx,
                    primaryEvent = primary,
                    secondaryEvent = secondary
                )
            }
            notifyUserInteraction()
        }
    }

    fun dismissCurrent() {
        val primary = _state.value.primaryEvent ?: return
        if (primary.isDismissible) {
            removeEvent(primary.id)
        } else {
            collapse()
        }
    }

    fun setInlineReplyActive(active: Boolean, eventId: String? = null) {
        synchronized(lock) {
            if (active) {
                autoCollapseJob?.cancel()
            }
            _state.update { current ->
                current.copy(
                    isInlineReplyActive = active,
                    inlineReplyEventId = if (active) eventId ?: current.primaryEvent?.id else null,
                    mode = if (active) IslandMode.Expanded else current.mode
                )
            }
            if (!active) {
                scheduleAutoCollapseIfAllowed()
            }
        }
    }

    fun onBackPressed(): Boolean {
        val current = _state.value
        return when {
            current.isInlineReplyActive -> {
                setInlineReplyActive(false)
                true
            }
            current.mode == IslandMode.Expanded -> {
                collapse()
                true
            }
            else -> false
        }
    }

    fun resolveGesture(gesture: GestureType): GestureAction {
        return _state.value.config.actionFor(gesture)
    }

    fun clearAllTransient() {
        synchronized(lock) {
            autoCollapseJob?.cancel()
            transientJobs.values.forEach { it.cancel() }
            transientJobs.clear()
            val iterator = eventMap.entries.iterator()
            while (iterator.hasNext()) {
                if (iterator.next().value.isDismissible) {
                    iterator.remove()
                }
            }
            _state.update { current ->
                recomputeState(
                    current.copy(isInlineReplyActive = false, inlineReplyEventId = null),
                    requestedMode = null
                )
            }
        }
    }

    private fun transientDurationMs(event: IslandEvent, config: IslandConfig): Long? = when (event) {
        is IslandEvent.Notification -> config.autoCollapseDelayMs.coerceIn(2000L, 12000L)
        else -> event.autoCollapseMs
    }

    private fun isPausedTransition(previous: IslandEvent?, next: IslandEvent): Boolean = when {
        previous is IslandEvent.Music && next is IslandEvent.Music -> previous.isPlaying && !next.isPlaying
        previous is IslandEvent.Timer && next is IslandEvent.Timer ->
            previous.isRunning && !next.isRunning && !next.isCompleted
        previous is IslandEvent.Stopwatch && next is IslandEvent.Stopwatch ->
            previous.isRunning && !next.isRunning
        previous is IslandEvent.VoiceRecording && next is IslandEvent.VoiceRecording ->
            !previous.isPaused && next.isPaused
        else -> false
    }

    private fun scheduleAutoCollapseIfAllowed(overrideDelayMs: Long? = null) {
        autoCollapseJob?.cancel()
        val current = _state.value
        if (!current.config.autoCollapseExpanded) return
        if (current.isInlineReplyActive) return
        if (current.primaryEvent is IslandEvent.Call) return
        val delayMs = overrideDelayMs ?: current.config.autoCollapseDelayMs.coerceIn(2200L, 12000L)
        autoCollapseJob = scope.launch(dispatcher) {
            delay(delayMs)
            val latest = _state.value
            if (latest.mode == IslandMode.Expanded &&
                !latest.isInlineReplyActive &&
                latest.primaryEvent !is IslandEvent.Call
            ) {
                collapse()
            }
        }
    }

    private fun scheduleTransientCleanup(eventId: String, delayMs: Long) {
        transientJobs.remove(eventId)?.cancel()
        transientJobs[eventId] = scope.launch(dispatcher) {
            delay(delayMs)
            val current = _state.value
            // If user is expanded on this exact event, postpone dismissal rather than dropping cleanup forever
            if (current.mode == IslandMode.Expanded && current.primaryEvent?.id == eventId) {
                if (current.isInlineReplyActive) {
                    return@launch
                }
                scheduleTransientCleanup(eventId, 3000L)
                return@launch
            }
            removeEvent(eventId)
        }
    }

    private fun enforceQueueBound() {
        while (eventMap.size > MAX_ACTIVE_EVENTS) {
            val victim = eventMap.values
                .filter { it.isDismissible }
                .minWithOrNull(compareBy<IslandEvent> { it.priority }.thenBy { it.timestampMs })
                ?: break
            transientJobs.remove(victim.id)?.cancel()
            eventMap.remove(victim.id)
        }
    }

    private fun recomputeState(
        base: IslandUiState,
        requestedMode: IslandMode?,
        selectEventId: String? = null
    ): IslandUiState {
        val sorted = eventMap.values
            .sortedWith(compareByDescending<IslandEvent> { it.priority }.thenByDescending { it.timestampMs })
            .toImmutableList()

        val shouldHide = !base.config.masterEnabled ||
            !base.isScreenOn ||
            (base.isFullscreenApp && base.config.hideInFullscreen) ||
            (base.cutout.isLandscape && base.config.hideInLandscape)

        if (shouldHide) {
            return base.copy(
                mode = IslandMode.Hidden,
                activeEvents = sorted,
                primaryEvent = sorted.firstOrNull(),
                secondaryEvent = sorted.getOrNull(1),
                selectedIndex = 0
            )
        }

        if (sorted.isEmpty()) {
            val idleOrHidden = if (base.config.effectiveIdleVisible) IslandMode.Idle else IslandMode.Hidden
            return base.copy(
                mode = idleOrHidden,
                activeEvents = sorted,
                primaryEvent = null,
                secondaryEvent = null,
                selectedIndex = 0,
                isInlineReplyActive = false,
                inlineReplyEventId = null
            )
        }

        val resolvedIndex = when {
            selectEventId != null -> sorted.indexOfFirst { it.id == selectEventId }.takeIf { it >= 0 } ?: 0
            base.primaryEvent != null -> sorted.indexOfFirst { it.id == base.primaryEvent.id }
                .takeIf { it >= 0 && base.mode == IslandMode.Expanded } ?: 0
            else -> 0
        }

        val primary = sorted[resolvedIndex]
        val secondary = sorted.firstOrNull { it.id != primary.id }

        val resolvedMode = when {
            requestedMode == IslandMode.Expanded -> IslandMode.Expanded
            base.isInlineReplyActive -> IslandMode.Expanded
            primary is IslandEvent.Notification -> IslandMode.Compact
            secondary != null && base.config.splitPillEnabled -> IslandMode.Split
            else -> IslandMode.Compact
        }

        return base.copy(
            mode = resolvedMode,
            activeEvents = sorted,
            primaryEvent = primary,
            secondaryEvent = secondary,
            selectedIndex = resolvedIndex
        )
    }

    private fun isEventEnabled(event: IslandEvent, config: IslandConfig): Boolean = when (event) {
        is IslandEvent.Call -> config.callsEnabled
        is IslandEvent.Timer, is IslandEvent.Stopwatch -> config.timerEnabled
        is IslandEvent.Navigation -> config.navigationEnabled
        is IslandEvent.Download -> config.downloadsEnabled
        is IslandEvent.Music -> config.musicEnabled
        is IslandEvent.Charging -> config.chargingEnabled
        is IslandEvent.Bluetooth -> config.bluetoothEnabled
        is IslandEvent.RingerMode -> config.ringerEnabled
        is IslandEvent.Flashlight -> config.flashlightEnabled
        is IslandEvent.Notification -> config.notificationsEnabled
        is IslandEvent.VoiceRecording,
        is IslandEvent.ScreenRecording,
        is IslandEvent.Clock,
        is IslandEvent.QuickActions -> config.quickActionsEnabled
    }

    companion object {
        const val MAX_ACTIVE_EVENTS = 16
        const val PAUSED_AUTO_COLLAPSE_MS = 2200L
    }
}
