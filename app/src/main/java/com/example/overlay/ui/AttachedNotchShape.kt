package com.example.overlay.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.domain.model.IdlePillStyle
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandMode
import com.example.domain.model.IslandUiState

/**
 * Builds an organic top-attached hardware notch path with concave outward-flaring top ears
 * (fillets) that seamlessly melt into the top screen bezel — eliminating sharp 90-degree corners.
 */
fun buildAttachedNotchPath(
    size: Size,
    shoulderPx: Float,
    bottomRadiusPx: Float
): Path {
    val w = size.width
    val h = size.height
    val s = shoulderPx.coerceIn(0f, (w * 0.22f).coerceAtMost(h * 0.45f))
    val r = bottomRadiusPx.coerceIn(0f, ((w - 2f * s) / 2f).coerceAtMost((h - s).coerceAtLeast(0f)))

    return Path().apply {
        moveTo(0f, 0f)
        quadraticTo(s, 0f, s, s)
        lineTo(s, h - r)
        quadraticTo(s, h, s + r, h)
        lineTo(w - s - r, h)
        quadraticTo(w - s, h, w - s, h - r)
        lineTo(w - s, s)
        quadraticTo(w - s, 0f, w, 0f)
        close()
    }
}

/**
 * Open bottom+sides contour path (omitting the top bezel line) for clean rim strokes on attached notches.
 */
fun buildAttachedNotchRimPath(
    size: Size,
    shoulderPx: Float,
    bottomRadiusPx: Float
): Path {
    val w = size.width
    val h = size.height
    val s = shoulderPx.coerceIn(0f, (w * 0.22f).coerceAtMost(h * 0.45f))
    val r = bottomRadiusPx.coerceIn(0f, ((w - 2f * s) / 2f).coerceAtMost((h - s).coerceAtLeast(0f)))

    return Path().apply {
        moveTo(0f, 0f)
        quadraticTo(s, 0f, s, s)
        lineTo(s, h - r)
        quadraticTo(s, h, s + r, h)
        lineTo(w - s - r, h)
        quadraticTo(w - s, h, w - s, h - r)
        lineTo(w - s, s)
        quadraticTo(w - s, 0f, w, 0f)
    }
}

class AttachedNotchShape(
    private val shoulderRadius: Dp = 14.dp,
    private val bottomCornerRadius: Dp = 24.dp
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val shoulderPx = with(density) { shoulderRadius.toPx() }
        val bottomPx = with(density) { bottomCornerRadius.toPx() }
        return Outline.Generic(buildAttachedNotchPath(size, shoulderPx, bottomPx))
    }
}

/**
 * Single source of truth for pill & expanded dimensions shared by IslandOverlayRoot
 * and IslandAccessibilityService. Supports full-width expanded view, idle dot/notch styles,
 * customizable concave shoulders, and Android system fontScale adaptation.
 */
object IslandSizing {
    const val ATTACHED_SHOULDER_DP = 14f
    const val EXPANDED_FLOATING_MARGIN_DP = 12f
    const val EXPANDED_ATTACHED_MARGIN_DP = 8f
    const val COMPACT_FLOATING_MARGIN_DP = 14f
    const val COMPACT_ATTACHED_MARGIN_DP = 10f
    const val SPLIT_BUBBLE_GAP_DP = 8f
    const val SPRING_OVERSHOOT_PADDING_DP = 8f

    fun shoulderDp(state: IslandUiState): Float {
        if (!state.useAttachedNotch) return 0f
        if (state.mode == IslandMode.Expanded) {
            return state.config.notchShoulderDp.coerceIn(8f, 12f)
        }
        return state.config.notchShoulderDp.coerceIn(6f, 24f)
    }

    fun sideMarginDp(state: IslandUiState): Float = when (state.mode) {
        IslandMode.Expanded -> if (state.useAttachedNotch) EXPANDED_ATTACHED_MARGIN_DP else EXPANDED_FLOATING_MARGIN_DP
        else -> if (state.useAttachedNotch) COMPACT_ATTACHED_MARGIN_DP else COMPACT_FLOATING_MARGIN_DP
    }

    fun splitBubbleCount(state: IslandUiState): Int {
        if (state.mode != IslandMode.Split || state.secondaryEvent == null) return 0
        return if (state.activeEvents.size >= 3) 2 else 1
    }

    fun splitBubbleSizeDp(state: IslandUiState, fontScale: Float = 1.0f): Float {
        return targetHeightDp(state, fontScale).coerceIn(34f, 44f)
    }

    fun targetWidthDp(state: IslandUiState, availableWidthDp: Float = state.cutout.screenWidthDp): Float {
        val cfg = state.config
        val attached = state.useAttachedNotch
        val safeAvail = availableWidthDp.coerceAtLeast(280f)
        val shoulder = shoulderDp(state)
        val extraShoulders = shoulder * 2f
        val compactMargin = if (attached) COMPACT_ATTACHED_MARGIN_DP else COMPACT_FLOATING_MARGIN_DP
        val maxCompactW = (safeAvail - compactMargin * 2f).coerceIn(248f, 440f)
        val isNotifPeek = state.mode == IslandMode.Compact && state.primaryEvent is IslandEvent.Notification

        return when (state.mode) {
            IslandMode.Hidden -> 0f
            IslandMode.Idle -> when (cfg.effectiveIdleStyle) {
                IdlePillStyle.HIDDEN -> 0f
                IdlePillStyle.MINIMAL_DOT -> if (attached) {
                    (46f + extraShoulders).coerceAtMost(maxCompactW)
                } else {
                    36f
                }
                IdlePillStyle.NOTCH_CAPSULE -> {
                    ((112f * cfg.pillWidthScale).coerceIn(84f, 196f) + extraShoulders).coerceAtMost(maxCompactW)
                }
            }
            IslandMode.Compact -> {
                if (isNotifPeek) {
                    (324f + extraShoulders).coerceAtMost(maxCompactW)
                } else {
                    val base = when (state.primaryEvent) {
                        is IslandEvent.VoiceRecording -> 236f
                        is IslandEvent.ScreenRecording -> 222f
                        else -> 218f
                    }
                    ((base * cfg.pillWidthScale).coerceIn(176f, 312f) + extraShoulders).coerceAtMost(maxCompactW)
                }
            }
            IslandMode.Split -> {
                val bubbleCount = splitBubbleCount(state)
                val bubbleSize = splitBubbleSizeDp(state)
                val bubblesTotal = bubbleCount * (bubbleSize + SPLIT_BUBBLE_GAP_DP)
                val maxPrimarySplitW = (safeAvail - compactMargin * 2f - bubblesTotal).coerceAtLeast(156f)
                ((204f * cfg.pillWidthScale).coerceIn(160f, 268f) + extraShoulders)
                    .coerceAtMost(maxPrimarySplitW)
            }
            IslandMode.Expanded -> {
                val maxExpandedW = if (attached) {
                    (safeAvail - EXPANDED_ATTACHED_MARGIN_DP * 2f).coerceAtLeast(280f)
                } else {
                    (safeAvail - EXPANDED_FLOATING_MARGIN_DP * 2f).coerceAtLeast(280f)
                }
                if (cfg.fullWidthExpanded) {
                    maxExpandedW
                } else {
                    (336f + extraShoulders).coerceAtMost(maxExpandedW)
                }
            }
        }
    }

    /**
     * Authoritative total width of the overlay content (primary pill + floating split bubbles)
     * guaranteed to respect symmetric left/right screen margins.
     */
    fun totalContentWidthDp(
        state: IslandUiState,
        availableWidthDp: Float = state.cutout.screenWidthDp,
        fontScale: Float = 1.0f
    ): Float {
        if (state.mode == IslandMode.Hidden) return 0f
        val safeAvail = availableWidthDp.coerceAtLeast(280f)
        val primaryW = targetWidthDp(state, safeAvail)
        val bubbleCount = splitBubbleCount(state)
        if (bubbleCount == 0) return primaryW
        val bubbleSize = splitBubbleSizeDp(state, fontScale)
        val total = primaryW + bubbleCount * (bubbleSize + SPLIT_BUBBLE_GAP_DP)
        val margin = sideMarginDp(state)
        return total.coerceAtMost((safeAvail - margin * 2f).coerceAtLeast(primaryW))
    }

    fun hasExpandedActivitySwitcher(state: IslandUiState): Boolean {
        return state.mode == IslandMode.Expanded &&
            state.activeEvents.size > 1 &&
            state.primaryEvent !is IslandEvent.QuickActions &&
            !state.isInlineReplyActive
    }

    fun targetHeightDp(state: IslandUiState, fontScale: Float = 1.0f): Float {
        val cfg = state.config
        val attached = state.useAttachedNotch
        val attachedTopSafe = if (attached) 6f else 0f
        val textScale = fontScale.coerceIn(1.0f, 1.35f)
        val isNotifPeek = state.mode == IslandMode.Compact && state.primaryEvent is IslandEvent.Notification

        return when (state.mode) {
            IslandMode.Hidden -> 0f
            IslandMode.Idle -> when (cfg.effectiveIdleStyle) {
                IdlePillStyle.HIDDEN -> 0f
                IdlePillStyle.MINIMAL_DOT -> if (attached) 26f else 22f
                IdlePillStyle.NOTCH_CAPSULE -> cfg.pillHeightDp.coerceIn(28f, 44f) + if (attached) 4f else 0f
            }
            IslandMode.Compact -> {
                if (isNotifPeek) {
                    (54f * (1f + (textScale - 1f) * 0.45f)) + attachedTopSafe
                } else {
                    ((cfg.pillHeightDp + 2f).coerceIn(34f, 48f) * (1f + (textScale - 1f) * 0.25f)) + attachedTopSafe
                }
            }
            IslandMode.Split -> ((cfg.pillHeightDp + 2f).coerceIn(34f, 48f) * (1f + (textScale - 1f) * 0.25f)) + attachedTopSafe
            IslandMode.Expanded -> {
                val baseH = expandedContentHeightDp(
                    event = state.primaryEvent,
                    isInlineReplyActive = state.isInlineReplyActive
                )
                val switcherBonus = if (hasExpandedActivitySwitcher(state)) 48f else 0f
                ((baseH + switcherBonus) * (1f + (textScale - 1f) * 0.40f)) + attachedTopSafe
            }
        }
    }

    fun expandedContentHeightDp(event: IslandEvent?, isInlineReplyActive: Boolean): Float {
        return when (event) {
            is IslandEvent.Music -> 162f
            is IslandEvent.Notification -> when {
                isInlineReplyActive -> 158f
                event.body.length > 72 -> 144f
                else -> 128f
            }
            is IslandEvent.Call -> 86f
            is IslandEvent.VoiceRecording -> 114f
            is IslandEvent.ScreenRecording -> 88f
            is IslandEvent.Clock -> 86f
            is IslandEvent.Timer -> 86f
            is IslandEvent.Stopwatch -> 84f
            is IslandEvent.Navigation -> 90f
            is IslandEvent.Download -> 86f
            is IslandEvent.Charging -> 78f
            is IslandEvent.Bluetooth -> 78f
            is IslandEvent.RingerMode -> 70f
            is IslandEvent.Flashlight -> 70f
            is IslandEvent.QuickActions -> {
                val toolRows = if (event.favoriteTools.size > 4) 2 else 1
                val baseToolsH = if (toolRows == 2) 152f else 90f
                if (event.shortcuts.isEmpty()) baseToolsH else baseToolsH + 48f
            }
            null -> 64f
        }
    }
}
