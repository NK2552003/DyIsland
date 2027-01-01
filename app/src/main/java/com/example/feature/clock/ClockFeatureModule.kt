package com.example.feature.clock

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandSignal
import com.example.domain.statemachine.IslandStateMachine
import com.example.feature.IslandFeatureModule
import dagger.hilt.android.qualifiers.ApplicationContext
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
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Live ticking Clock & Date Dynamic Island module with one-tap Android Alarms launcher.
 * Automatically pauses its 1-second ticker when the Clock event is dismissed or screen is off.
 */
@Singleton
class ClockFeatureModule @Inject constructor(
    @ApplicationContext private val context: Context,
    private val stateMachine: IslandStateMachine
) : IslandFeatureModule {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _signals = MutableSharedFlow<IslandSignal>(extraBufferCapacity = 16)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    private var tickerJob: Job? = null
    private var active = false

    override fun start() = Unit

    override fun stop() {
        closeClock()
    }

    fun toggleClockPill() {
        val alreadyOpen = stateMachine.state.value.activeEvents.any { it.id == EVENT_ID }
        if (alreadyOpen && active) {
            closeClock()
        } else {
            openClockPill()
        }
    }

    fun openClockPill() {
        active = true
        emitCurrentTime(autoExpand = true)
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && active) {
                delay(1000L)
                val ui = stateMachine.state.value
                val stillPresent = ui.activeEvents.any { it.id == EVENT_ID }
                if (!stillPresent) {
                    active = false
                    break
                }
                if (ui.isScreenOn) {
                    emitCurrentTime(autoExpand = false)
                }
            }
        }
    }

    fun closeClock() {
        active = false
        tickerJob?.cancel()
        tickerJob = null
        _signals.tryEmit(IslandSignal.Remove(EVENT_ID))
    }

    fun openSystemAlarms() {
        runCatching {
            val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            stateMachine.collapse()
        }.onFailure {
            Timber.w(it, "No system Alarms app handled ACTION_SHOW_ALARMS")
        }
    }

    private fun emitCurrentTime(autoExpand: Boolean) {
        val now = Date()
        val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        val secondsText = SimpleDateFormat("ss", Locale.getDefault()).format(now)
        val dateText = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now)
        _signals.tryEmit(
            IslandSignal.Upsert(
                event = IslandEvent.Clock(
                    id = EVENT_ID,
                    timeText = timeText,
                    secondsText = secondsText,
                    dateText = dateText
                ),
                autoExpand = autoExpand
            )
        )
    }

    companion object {
        const val EVENT_ID = "live_clock_pill"
    }
}
