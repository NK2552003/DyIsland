package com.example.feature.timer

import android.os.SystemClock
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandSignal
import com.example.domain.statemachine.IslandStateMachine
import com.example.feature.IslandFeatureModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Drift-free Timer and Stopwatch module using SystemClock.elapsedRealtime().
 * Suspends UI tick emissions automatically when the Island is hidden or the screen is off.
 */
@Singleton
class TimerStopwatchModule @Inject constructor(
    private val stateMachine: IslandStateMachine
) : IslandFeatureModule {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _signals = MutableSharedFlow<IslandSignal>(extraBufferCapacity = 32)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    // Timer state
    private var timerJob: Job? = null
    private var timerLabel: String = "Timer"
    private var timerTotalMs: Long = 0L
    private var timerRemainingMs: Long = 0L
    private var timerEndElapsedMs: Long = 0L
    private var timerRunning: Boolean = false

    // Stopwatch state
    private var stopwatchJob: Job? = null
    private var stopwatchAccumulatedMs: Long = 0L
    private var stopwatchStartElapsedMs: Long = 0L
    private var stopwatchRunning: Boolean = false
    private var stopwatchLaps: Int = 0

    override fun start() = Unit

    override fun stop() {
        timerJob?.cancel()
        stopwatchJob?.cancel()
    }

    fun startTimer(durationMs: Long, label: String = "Timer") {
        if (durationMs <= 0L) return
        timerLabel = label.ifBlank { "Timer" }
        timerTotalMs = durationMs
        timerRemainingMs = durationMs
        timerEndElapsedMs = SystemClock.elapsedRealtime() + durationMs
        timerRunning = true
        emitTimer(autoExpand = true)
        launchTimerTicker()
    }

    fun toggleTimerPlayPause() {
        if (timerTotalMs <= 0L) {
            startTimer(5 * 60_000L, "Focus Timer")
            return
        }
        if (timerRunning) {
            timerRemainingMs = (timerEndElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            timerRunning = false
            timerJob?.cancel()
            emitTimer(autoExpand = false)
        } else {
            if (timerRemainingMs <= 0L) timerRemainingMs = timerTotalMs
            timerEndElapsedMs = SystemClock.elapsedRealtime() + timerRemainingMs
            timerRunning = true
            emitTimer(autoExpand = false)
            launchTimerTicker()
        }
    }

    fun resetTimer() {
        timerJob?.cancel()
        timerRunning = false
        timerTotalMs = 0L
        timerRemainingMs = 0L
        _signals.tryEmit(IslandSignal.Remove(TIMER_EVENT_ID))
    }

    fun toggleStopwatch() {
        if (stopwatchRunning) {
            stopwatchAccumulatedMs += (SystemClock.elapsedRealtime() - stopwatchStartElapsedMs).coerceAtLeast(0L)
            stopwatchRunning = false
            stopwatchJob?.cancel()
            emitStopwatch(autoExpand = false)
        } else {
            stopwatchStartElapsedMs = SystemClock.elapsedRealtime()
            stopwatchRunning = true
            emitStopwatch(autoExpand = stopwatchAccumulatedMs == 0L)
            launchStopwatchTicker()
        }
    }

    fun recordLap() {
        if (!stopwatchRunning && stopwatchAccumulatedMs == 0L) return
        stopwatchLaps += 1
        emitStopwatch(autoExpand = false)
    }

    fun resetStopwatch() {
        stopwatchJob?.cancel()
        stopwatchRunning = false
        stopwatchAccumulatedMs = 0L
        stopwatchLaps = 0
        _signals.tryEmit(IslandSignal.Remove(STOPWATCH_EVENT_ID))
    }

    private fun launchTimerTicker() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && timerRunning) {
                delay(500L)
                val rem = (timerEndElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                timerRemainingMs = rem
                if (rem <= 0L) {
                    timerRunning = false
                    _signals.emit(
                        IslandSignal.Upsert(
                            event = IslandEvent.Timer(
                                id = TIMER_EVENT_ID,
                                label = "$timerLabel • Done",
                                totalDurationMs = timerTotalMs,
                                remainingMs = 0L,
                                isRunning = false,
                                isCompleted = true,
                                autoCollapseMs = 8000L
                            ),
                            autoExpand = true
                        )
                    )
                    break
                }
                if (stateMachine.state.value.shouldAnimate) {
                    emitTimer(autoExpand = false)
                }
            }
        }
    }

    private fun launchStopwatchTicker() {
        stopwatchJob?.cancel()
        stopwatchJob = scope.launch {
            while (isActive && stopwatchRunning) {
                delay(1000L)
                if (stateMachine.state.value.shouldAnimate) {
                    emitStopwatch(autoExpand = false)
                }
            }
        }
    }

    private fun emitTimer(autoExpand: Boolean) {
        _signals.tryEmit(
            IslandSignal.Upsert(
                event = IslandEvent.Timer(
                    id = TIMER_EVENT_ID,
                    label = timerLabel,
                    totalDurationMs = timerTotalMs,
                    remainingMs = timerRemainingMs,
                    isRunning = timerRunning,
                    isCompleted = false
                ),
                autoExpand = autoExpand
            )
        )
    }

    private fun emitStopwatch(autoExpand: Boolean) {
        val elapsed = if (stopwatchRunning) {
            stopwatchAccumulatedMs + (SystemClock.elapsedRealtime() - stopwatchStartElapsedMs).coerceAtLeast(0L)
        } else {
            stopwatchAccumulatedMs
        }
        _signals.tryEmit(
            IslandSignal.Upsert(
                event = IslandEvent.Stopwatch(
                    id = STOPWATCH_EVENT_ID,
                    elapsedMs = elapsed,
                    isRunning = stopwatchRunning,
                    lapCount = stopwatchLaps
                ),
                autoExpand = autoExpand
            )
        )
    }

    companion object {
        const val TIMER_EVENT_ID = "timer_primary"
        const val STOPWATCH_EVENT_ID = "stopwatch_primary"
    }
}
