package com.example.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.Serializable

@Serializable
enum class NotchShape {
    PILL,
    ATTACHED_NOTCH,
    HOLE_PUNCH_CENTER,
    HOLE_PUNCH_LEFT,
    HOLE_PUNCH_RIGHT,
    WATERDROP,
    LIQUID_GLASS_IOS27
}

@Serializable
enum class CameraPlacementMode {
    AUTO,
    FLOATING_PILL,
    ATTACHED_TOP_NOTCH
}

@Serializable
enum class IdlePillStyle {
    HIDDEN,
    MINIMAL_DOT,
    NOTCH_CAPSULE
}

@Serializable
enum class IslandBorderStyle {
    NONE,
    SUBTLE_HAIRLINE,
    LIQUID_GLASS,
    DYNAMIC_GLOW,
    SOLID_CUSTOM
}

@Serializable
enum class MusicVisualizerStyle {
    IOS27_FLUID_WAVE,
    SPECTRUM_BARS,
    MONOCHROME_PULSE,
    MINIMAL_DOTS,
    OFF
}

@Serializable
enum class GestureType {
    TAP,
    DOUBLE_TAP,
    LONG_PRESS,
    SWIPE_LEFT,
    SWIPE_RIGHT,
    SWIPE_UP,
    SWIPE_DOWN
}

@Serializable
enum class GestureAction {
    EXPAND_OR_COLLAPSE,
    OPEN_APP,
    DISMISS_CURRENT,
    CYCLE_NEXT,
    CYCLE_PREVIOUS,
    TOGGLE_MEDIA_PLAY_PAUSE,
    MEDIA_NEXT,
    MEDIA_PREVIOUS,
    TOGGLE_FLASHLIGHT,
    CYCLE_RINGER,
    OPEN_QUICK_ACTIONS,
    NONE
}

@Serializable
enum class SystemPopupSuppressionMode {
    OFF,
    DISMISS_TO_ISLAND,
    FULL_SYSTEM_DND
}

@Serializable
enum class TrayTool {
    TIMER,
    CLOCK,
    STOPWATCH,
    VOICE_RECORDER,
    SCREEN_RECORD,
    SCREENSHOT,
    FLASHLIGHT,
    RINGER,
    LOCK_SCREEN,
    QUICK_SETTINGS,
    NOTIFICATIONS_SHADE,
    POWER_MENU
}

@Immutable
@Serializable
data class IslandConfig(
    val masterEnabled: Boolean = true,
    // Feature toggles
    val musicEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val callsEnabled: Boolean = true,
    val timerEnabled: Boolean = true,
    val chargingEnabled: Boolean = true,
    val bluetoothEnabled: Boolean = true,
    val ringerEnabled: Boolean = true,
    val flashlightEnabled: Boolean = true,
    val navigationEnabled: Boolean = true,
    val downloadsEnabled: Boolean = true,
    val quickActionsEnabled: Boolean = true,

    // Mutually exclusive Auto Cutout vs Manual Placement (Attached Top Notch or Floating Pill)
    val autoDetectNotch: Boolean = true,
    val cameraPlacementMode: CameraPlacementMode = CameraPlacementMode.AUTO,
    val notchShape: NotchShape = NotchShape.LIQUID_GLASS_IOS27,
    val notchShoulderDp: Float = 14f,
    val horizontalOffsetDp: Float = 0f,
    val verticalOffsetDp: Float = 8f,
    val pillWidthScale: Float = 1.0f,
    val pillHeightDp: Float = 36f,
    val cornerRadiusDp: Float = 24f,
    val fullWidthExpanded: Boolean = true,

    // Idle pill style: hidden, monochrome dot, or notch capsule
    val idlePillStyle: IdlePillStyle = IdlePillStyle.HIDDEN,
    val keepIdlePillVisible: Boolean = false,

    // Border, dynamic colors, and iOS 27 music visualizer customization
    val pillBackgroundArgb: Int = 0xFF000000.toInt(),
    val accentColorArgb: Int = 0xFFFFFFFF.toInt(),
    val borderColorArgb: Int = 0xFFFFFFFF.toInt(),
    val borderStyle: IslandBorderStyle = IslandBorderStyle.LIQUID_GLASS,
    val borderWidthDp: Float = 1.0f,
    val useDynamicAppColors: Boolean = false,
    val liquidGlassSheen: Boolean = true,
    val glowBorderEnabled: Boolean = false,
    val adaptiveAlbumColor: Boolean = true,
    val showEqualizer: Boolean = true,
    val visualizerStyle: MusicVisualizerStyle = MusicVisualizerStyle.IOS27_FLUID_WAVE,
    val animationSpeed: Float = 1.15f,
    val hapticsEnabled: Boolean = true,
    val splitPillEnabled: Boolean = true,

    // Auto-collapse & notification behavior
    val sneakPeekNotifications: Boolean = true,
    val autoExpandNotifications: Boolean = false,
    val autoCollapseExpanded: Boolean = true,
    val hideInFullscreen: Boolean = true,
    val hideInLandscape: Boolean = false,
    val autoCollapseDelayMs: Long = 4200L,

    // Gesture mapping (every gesture remappable)
    val gestureMap: Map<GestureType, GestureAction> = defaultGestureMap(),

    // Quick app shortcuts (package names)
    val quickShortcutPackages: List<String> = emptyList(),

    // Per-app notification blocklist
    val blockedNotificationPackages: Set<String> = emptySet(),

    // History & memory bounds
    val maxHistoryEntries: Int = 200,
    val historyRetentionDays: Int = 7,

    // Always-on background persistence, system popup suppression & idle dock tray
    val keepAliveAfterClose: Boolean = true,
    val suppressSystemPopups: Boolean = false,
    val popupSuppressionMode: SystemPopupSuppressionMode = SystemPopupSuppressionMode.DISMISS_TO_ISLAND,
    val idleTapOpensTray: Boolean = true,
    val favoriteTrayTools: List<TrayTool> = defaultFavoriteTrayTools(),

    // Onboarding completion
    val onboardingCompleted: Boolean = false,
    val startOnBoot: Boolean = true
) {
    val effectiveIdleVisible: Boolean
        get() = idlePillStyle != IdlePillStyle.HIDDEN || keepIdlePillVisible

    val effectiveIdleStyle: IdlePillStyle
        get() = when {
            idlePillStyle != IdlePillStyle.HIDDEN -> idlePillStyle
            keepIdlePillVisible -> IdlePillStyle.NOTCH_CAPSULE
            else -> IdlePillStyle.HIDDEN
        }

    fun actionFor(gesture: GestureType): GestureAction =
        gestureMap[gesture] ?: defaultGestureMap()[gesture] ?: GestureAction.NONE

    /**
     * Resolves attached vs floating cleanly without auto/manual contradictions:
     * - When autoDetectNotch is true (or cameraPlacementMode == AUTO), strictly trusts hardware cutout detection.
     * - When manual mode is active, strictly honors user's explicit ATTACHED_TOP_NOTCH or FLOATING_PILL choice.
     */
    fun shouldUseAttachedNotch(cutout: CutoutGeometry): Boolean = when {
        !autoDetectNotch && cameraPlacementMode == CameraPlacementMode.FLOATING_PILL -> false
        !autoDetectNotch && cameraPlacementMode == CameraPlacementMode.ATTACHED_TOP_NOTCH -> true
        cameraPlacementMode == CameraPlacementMode.ATTACHED_TOP_NOTCH -> true
        cameraPlacementMode == CameraPlacementMode.FLOATING_PILL -> false
        else -> cutout.isAttachedTopNotch || notchShape == NotchShape.ATTACHED_NOTCH || notchShape == NotchShape.WATERDROP
    }

    companion object {
        fun defaultGestureMap(): Map<GestureType, GestureAction> = mapOf(
            GestureType.TAP to GestureAction.EXPAND_OR_COLLAPSE,
            GestureType.DOUBLE_TAP to GestureAction.OPEN_APP,
            GestureType.LONG_PRESS to GestureAction.OPEN_QUICK_ACTIONS,
            GestureType.SWIPE_LEFT to GestureAction.CYCLE_NEXT,
            GestureType.SWIPE_RIGHT to GestureAction.CYCLE_PREVIOUS,
            GestureType.SWIPE_UP to GestureAction.DISMISS_CURRENT,
            GestureType.SWIPE_DOWN to GestureAction.EXPAND_OR_COLLAPSE
        )

        fun defaultFavoriteTrayTools(): List<TrayTool> = listOf(
            TrayTool.TIMER,
            TrayTool.CLOCK,
            TrayTool.VOICE_RECORDER,
            TrayTool.SCREEN_RECORD,
            TrayTool.SCREENSHOT,
            TrayTool.FLASHLIGHT,
            TrayTool.RINGER,
            TrayTool.LOCK_SCREEN
        )
    }
}

@Immutable
data class CutoutGeometry(
    val hasCutout: Boolean = false,
    val isAttachedTopNotch: Boolean = false,
    val centerOffsetXPx: Int = 0,
    val topPx: Int = 0,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val safeInsetTopPx: Int = 0,
    val screenWidthPx: Int = 1080,
    val screenHeightPx: Int = 2400,
    val density: Float = 3f,
    val rotation: Int = 0,
    val isLandscape: Boolean = false,
    val isFoldableUnfolded: Boolean = false,
    val detectedPositionLabel: String = "Auto Cutout"
) {
    val screenWidthDp: Float
        get() = (screenWidthPx / density.coerceAtLeast(1f)).coerceAtLeast(320f)
}

@Immutable
sealed interface IslandMode {
    data object Hidden : IslandMode
    data object Idle : IslandMode
    data object Compact : IslandMode
    data object Expanded : IslandMode
    data object Split : IslandMode
}

@Immutable
data class IslandUiState(
    val mode: IslandMode = IslandMode.Hidden,
    val primaryEvent: IslandEvent? = null,
    val secondaryEvent: IslandEvent? = null,
    val activeEvents: ImmutableList<IslandEvent> = persistentListOf(),
    val selectedIndex: Int = 0,
    val isInlineReplyActive: Boolean = false,
    val inlineReplyEventId: String? = null,
    val isScreenOn: Boolean = true,
    val isFullscreenApp: Boolean = false,
    val cutout: CutoutGeometry = CutoutGeometry(),
    val config: IslandConfig = IslandConfig(),
    val isOverlayServiceConnected: Boolean = false,
    val isNotificationListenerConnected: Boolean = false
) {
    val shouldAnimate: Boolean
        get() = isScreenOn && mode != IslandMode.Hidden

    val useAttachedNotch: Boolean
        get() = config.shouldUseAttachedNotch(cutout)
}
