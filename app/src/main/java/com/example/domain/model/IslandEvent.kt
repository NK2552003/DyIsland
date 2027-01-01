package com.example.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Priority constants enforcing strict ordering:
 * call > timer > navigation > music > charging > notification
 */
object IslandPriority {
    const val CALL = 100
    const val RECORDING = 94
    const val TIMER = 90
    const val STOPWATCH = 88
    const val NAVIGATION = 80
    const val DOWNLOAD = 75
    const val MUSIC = 70
    const val CLOCK = 65
    const val CHARGING = 60
    const val BLUETOOTH = 58
    const val SYSTEM_TOGGLE = 55
    const val NOTIFICATION = 50
    const val QUICK_ACTIONS = 45
}

@Immutable
data class IslandNotificationAction(
    val id: String,
    val title: String,
    val hasRemoteInput: Boolean = false,
    val remoteInputKey: String? = null
)

@Immutable
data class QuickShortcutItem(
    val packageName: String,
    val label: String,
    val iconCacheKey: String
)

enum class CallState {
    RINGING,
    ACTIVE,
    DIALING,
    ENDED
}

enum class RingerStatus {
    NORMAL,
    VIBRATE,
    SILENT
}

/**
 * Immutable event emitted by each independent feature module via Flow<IslandEvent>.
 */
@Immutable
sealed interface IslandEvent {
    val id: String
    val priority: Int
    val timestampMs: Long
    val isDismissible: Boolean
    val packageName: String?
    val autoCollapseMs: Long?

    @Immutable
    data class Call(
        override val id: String = "call_active",
        val callerName: String,
        val callerNumber: String = "",
        val state: CallState,
        val startedAtElapsedMs: Long = 0L,
        val canAnswer: Boolean = true,
        val notificationKey: String? = null,
        val accentArgb: Int = 0xFF34D399.toInt(),
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.CALL,
        override val isDismissible: Boolean = false,
        override val autoCollapseMs: Long? = null
    ) : IslandEvent

    @Immutable
    data class Timer(
        override val id: String = "timer_primary",
        val label: String,
        val totalDurationMs: Long,
        val remainingMs: Long,
        val isRunning: Boolean,
        val isCompleted: Boolean = false,
        val accentArgb: Int = 0xFFFBBF24.toInt(),
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.TIMER,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = null
    ) : IslandEvent {
        val progress: Float
            get() = if (totalDurationMs > 0L) {
                (remainingMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
    }

    @Immutable
    data class Stopwatch(
        override val id: String = "stopwatch_primary",
        val elapsedMs: Long,
        val isRunning: Boolean,
        val lapCount: Int = 0,
        val accentArgb: Int = 0xFF38BDF8.toInt(),
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.STOPWATCH,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = null
    ) : IslandEvent

    @Immutable
    data class Navigation(
        override val id: String = "nav_active",
        val instruction: String,
        val distanceText: String,
        val etaText: String,
        val appName: String,
        val notificationKey: String? = null,
        val accentArgb: Int = 0xFF34D399.toInt(),
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.NAVIGATION,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = null
    ) : IslandEvent

    @Immutable
    data class Download(
        override val id: String,
        val title: String,
        val statusText: String,
        val progress: Int,
        val maxProgress: Int,
        val indeterminate: Boolean,
        val notificationKey: String? = null,
        val accentArgb: Int = 0xFF38BDF8.toInt(),
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.DOWNLOAD,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = null
    ) : IslandEvent {
        val fraction: Float
            get() = if (maxProgress > 0) (progress.toFloat() / maxProgress.toFloat()).coerceIn(0f, 1f) else 0f
    }

    @Immutable
    data class Music(
        override val id: String = "music_session",
        val title: String,
        val artist: String,
        val album: String = "",
        val isPlaying: Boolean,
        val positionMs: Long,
        val durationMs: Long,
        val artCacheKey: String? = null,
        val accentArgb: Int = 0xFF38BDF8.toInt(),
        val canSkipNext: Boolean = true,
        val canSkipPrevious: Boolean = true,
        val canSeek: Boolean = true,
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.MUSIC,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = null
    ) : IslandEvent {
        val progressFraction: Float
            get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    }

    @Immutable
    data class Charging(
        override val id: String = "battery_status",
        val levelPercent: Int,
        val isCharging: Boolean,
        val isFastCharging: Boolean = false,
        val isLowBattery: Boolean = false,
        val powerWattsEstimate: String = "",
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.CHARGING,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = 4500L
    ) : IslandEvent

    @Immutable
    data class Bluetooth(
        override val id: String = "bluetooth_device",
        val deviceName: String,
        val batteryPercent: Int? = null,
        val isConnected: Boolean,
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.BLUETOOTH,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = 4500L
    ) : IslandEvent

    @Immutable
    data class RingerMode(
        override val id: String = "ringer_mode",
        val status: RingerStatus,
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.SYSTEM_TOGGLE,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = 3200L
    ) : IslandEvent

    @Immutable
    data class Flashlight(
        override val id: String = "flashlight_state",
        val isOn: Boolean,
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.SYSTEM_TOGGLE,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = if (isOn) null else 2500L
    ) : IslandEvent

    @Immutable
    data class Notification(
        override val id: String,
        val notificationKey: String,
        val appName: String,
        val title: String,
        val body: String,
        val iconCacheKey: String? = null,
        val avatarCacheKey: String? = null,
        val accentArgb: Int = 0xFF818CF8.toInt(),
        val actions: ImmutableList<IslandNotificationAction> = persistentListOf(),
        val supportsInlineReply: Boolean = false,
        override val packageName: String,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.NOTIFICATION,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = 4200L
    ) : IslandEvent

    @Immutable
    data class VoiceRecording(
        override val id: String = "voice_recording_active",
        val elapsedMs: Long,
        val isRecording: Boolean,
        val isPaused: Boolean = false,
        val amplitudeNormalized: Float = 0.2f,
        val waveformLevels: ImmutableList<Float> = persistentListOf(),
        val fileName: String = "",
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.RECORDING,
        override val isDismissible: Boolean = false,
        override val autoCollapseMs: Long? = null
    ) : IslandEvent

    @Immutable
    data class ScreenRecording(
        override val id: String = "screen_recording_active",
        val elapsedMs: Long,
        val isRecording: Boolean,
        val outputLabel: String = "Screen",
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.RECORDING + 1,
        override val isDismissible: Boolean = false,
        override val autoCollapseMs: Long? = null
    ) : IslandEvent

    @Immutable
    data class Clock(
        override val id: String = "live_clock_pill",
        val timeText: String,
        val secondsText: String,
        val dateText: String,
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.CLOCK,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = null
    ) : IslandEvent

    @Immutable
    data class QuickActions(
        override val id: String = "quick_actions_hub",
        val isFlashlightOn: Boolean = false,
        val isVoiceRecording: Boolean = false,
        val isScreenRecording: Boolean = false,
        val ringerStatus: RingerStatus = RingerStatus.NORMAL,
        val favoriteTools: ImmutableList<TrayTool> = persistentListOf(),
        val shortcuts: ImmutableList<QuickShortcutItem> = persistentListOf(),
        override val packageName: String? = null,
        override val timestampMs: Long = System.currentTimeMillis(),
        override val priority: Int = IslandPriority.QUICK_ACTIONS,
        override val isDismissible: Boolean = true,
        override val autoCollapseMs: Long? = null
    ) : IslandEvent
}

/**
 * Signal emitted by feature modules to publish or remove an event cleanly.
 */
@Immutable
sealed interface IslandSignal {
    data class Upsert(val event: IslandEvent, val autoExpand: Boolean = false) : IslandSignal
    data class Remove(val eventId: String) : IslandSignal
}
