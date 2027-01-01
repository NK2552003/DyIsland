package com.example.overlay.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.haptics.IslandHaptics
import com.example.core.memory.BitmapCacheManager
import com.example.domain.model.GestureType
import com.example.domain.model.IdlePillStyle
import com.example.domain.model.IslandBorderStyle
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandMode
import com.example.domain.model.IslandUiState
import com.example.domain.model.MusicVisualizerStyle
import com.example.domain.model.NotchShape
import com.example.domain.model.RingerStatus
import com.example.overlay.IslandCommand
import com.example.ui.theme.AmberTimer
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.CoralCall
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoFontFamily

/**
 * Dynamic Island overlay root supporting:
 * - Organic concave Bezier AttachedNotchShape with configurable shoulder curvature
 * - Full-width expanded mode (edge-to-edge top sheet or full-width floating card)
 * - Idle styles: Hidden, Minimal Dot, or Notch Capsule
 * - Customizable borders (None, Hairline, Liquid Glass, Dynamic Glow, Solid Custom)
 * - iOS 27 Fluid Music Visualizer + system fontScale adaptation
 */
@Composable
fun IslandOverlayRoot(
    state: IslandUiState,
    bitmapCache: BitmapCacheManager,
    haptics: IslandHaptics,
    onGesture: (GestureType) -> Unit,
    onCommand: (IslandCommand) -> Unit,
    onInlineReplyFocusChanged: (Boolean, String?) -> Unit,
    onSelectEvent: (String) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    availableWidthDp: Float = state.cutout.screenWidthDp
) {
    if (state.mode == IslandMode.Hidden) return

    val cfg = state.config
    val attachedNotch = state.useAttachedNotch
    val isNotificationSneakPeek = state.mode == IslandMode.Compact && state.primaryEvent is IslandEvent.Notification
    val fontScale = LocalDensity.current.fontScale

    val stiffness = (Spring.StiffnessMedium * cfg.animationSpeed.coerceIn(0.6f, 1.8f))
    val springSpec = remember(stiffness) {
        spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.78f, stiffness = stiffness)
    }
    val floatSpringSpec = remember(stiffness) {
        spring<Float>(dampingRatio = 0.78f, stiffness = stiffness)
    }
    val intSizeSpringSpec = remember(stiffness) {
        spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 0.80f, stiffness = stiffness)
    }

    val targetWidth by remember(state, availableWidthDp) {
        derivedStateOf { IslandSizing.targetWidthDp(state, availableWidthDp).dp }
    }

    val targetHeight by remember(state, fontScale) {
        derivedStateOf { IslandSizing.targetHeightDp(state, fontScale).dp }
    }

    val targetRadius by remember(state.mode, cfg.cornerRadiusDp, cfg.notchShape, isNotificationSneakPeek, cfg.effectiveIdleStyle) {
        derivedStateOf {
            when {
                state.mode == IslandMode.Idle && cfg.effectiveIdleStyle == IdlePillStyle.MINIMAL_DOT -> 18.dp
                state.mode == IslandMode.Expanded -> 30.dp
                isNotificationSneakPeek -> 22.dp
                cfg.notchShape == NotchShape.WATERDROP -> 18.dp
                else -> cfg.cornerRadiusDp.coerceIn(14f, 32f).dp
            }
        }
    }

    val targetShoulderDp by remember(state) {
        derivedStateOf { IslandSizing.shoulderDp(state).dp }
    }

    val animatedWidth by animateDpAsState(targetWidth, animationSpec = springSpec, label = "pill_w")
    val animatedHeight by animateDpAsState(targetHeight, animationSpec = springSpec, label = "pill_h")
    val animatedRadius by animateDpAsState(targetRadius, animationSpec = springSpec, label = "pill_r")
    val shoulderDp by animateDpAsState(targetShoulderDp, animationSpec = springSpec, label = "pill_shoulder")

    val pillShape = remember(attachedNotch, animatedRadius, shoulderDp) {
        if (attachedNotch) {
            AttachedNotchShape(shoulderRadius = shoulderDp, bottomCornerRadius = animatedRadius)
        } else {
            RoundedCornerShape(animatedRadius)
        }
    }

    val rawAccentColor by remember(state.primaryEvent, cfg.accentColorArgb, cfg.adaptiveAlbumColor) {
        derivedStateOf {
            resolveEventAccent(state.primaryEvent, cfg.accentColorArgb, cfg.adaptiveAlbumColor)
        }
    }
    val accentColor by animateColorAsState(
        targetValue = rawAccentColor,
        animationSpec = tween(durationMillis = 220),
        label = "pill_accent"
    )
    val pillBgColor = Color(cfg.pillBackgroundArgb)
    val customBorderColor = Color(cfg.borderColorArgb)
    val borderWidthDp = cfg.borderWidthDp.coerceIn(0.5f, 2.5f).dp
    val capsuleDesc = stringResource(R.string.cd_island_capsule)

    val tertiaryEvent = remember(state.activeEvents, state.primaryEvent, state.secondaryEvent) {
        state.activeEvents.firstOrNull {
            it.id != state.primaryEvent?.id && it.id != state.secondaryEvent?.id
        }
    }
    val overflowExtraCount = (state.activeEvents.size - 3).coerceAtLeast(0)

    Row(
        verticalAlignment = if (attachedNotch) Alignment.Top else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .padding(
                start = 4.dp,
                end = 4.dp,
                top = if (attachedNotch) 0.dp else 4.dp,
                bottom = 4.dp
            )
            .semantics { contentDescription = capsuleDesc }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(animatedWidth)
                .height(animatedHeight)
                .islandGestureInput(
                    enabled = !state.isInlineReplyActive,
                    haptics = haptics,
                    hapticsEnabled = cfg.hapticsEnabled,
                    animationSpeed = cfg.animationSpeed,
                    onGesture = onGesture
                )
                .clip(pillShape)
                .background(pillBgColor)
                .drawWithContent {
                    drawContent()
                    if (cfg.borderStyle == IslandBorderStyle.NONE) return@drawWithContent

                    val strokePx = borderWidthDp.toPx()
                    val strokeColor = when (cfg.borderStyle) {
                        IslandBorderStyle.NONE -> Color.Transparent
                        IslandBorderStyle.SUBTLE_HAIRLINE -> Color.White.copy(alpha = 0.12f)
                        IslandBorderStyle.LIQUID_GLASS -> Color.White.copy(alpha = 0.24f)
                        IslandBorderStyle.DYNAMIC_GLOW -> accentColor.copy(alpha = 0.56f)
                        IslandBorderStyle.SOLID_CUSTOM -> customBorderColor.copy(alpha = 0.72f)
                    }

                    when {
                        attachedNotch -> {
                            val rimPath = buildAttachedNotchRimPath(
                                size = size,
                                shoulderPx = shoulderDp.toPx(),
                                bottomRadiusPx = animatedRadius.toPx()
                            )
                            if (cfg.borderStyle == IslandBorderStyle.LIQUID_GLASS) {
                                drawPath(
                                    path = rimPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.10f),
                                            Color.White.copy(alpha = 0.28f)
                                        )
                                    ),
                                    style = Stroke(width = strokePx)
                                )
                            } else {
                                drawPath(
                                    path = rimPath,
                                    color = strokeColor,
                                    style = Stroke(width = strokePx)
                                )
                            }
                        }
                        cfg.borderStyle == IslandBorderStyle.LIQUID_GLASS -> {
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.30f),
                                        Color.White.copy(alpha = 0.09f)
                                    )
                                ),
                                cornerRadius = CornerRadius(animatedRadius.toPx(), animatedRadius.toPx()),
                                style = Stroke(width = strokePx)
                            )
                        }
                        else -> {
                            drawRoundRect(
                                color = strokeColor,
                                cornerRadius = CornerRadius(animatedRadius.toPx(), animatedRadius.toPx()),
                                style = Stroke(width = strokePx)
                            )
                        }
                    }
                }
                .padding(
                    start = shoulderDp,
                    end = shoulderDp,
                    top = if (attachedNotch) 5.dp else 0.dp
                )
                .testTag("island_primary_pill")
        ) {
            AnimatedContent(
                targetState = state.mode to state.primaryEvent,
                contentKey = { (mode, primary) ->
                    // Key strictly by mode + event ID so live ticks (timer, seekbar, 75ms voice waveform)
                    // update smoothly in place at 60/120 Hz without crossfade flicker!
                    mode to (primary?.id ?: "idle")
                },
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = floatSpringSpec))
                        .togetherWith(fadeOut(tween(110)) + scaleOut(targetScale = 0.96f, animationSpec = tween(110)))
                        .using(SizeTransform(clip = false))
                },
                label = "island_mode_content"
            ) { (mode, primary) ->
                when {
                    mode == IslandMode.Idle || primary == null -> {
                        IdleCutoutPill(
                            style = cfg.effectiveIdleStyle,
                            accentColor = accentColor
                        )
                    }
                    mode == IslandMode.Expanded -> {
                        ExpandedEventContent(
                            event = primary,
                            activeEvents = state.activeEvents,
                            config = cfg,
                            shouldAnimate = state.shouldAnimate,
                            isInlineReplyActive = state.isInlineReplyActive,
                            bitmapCache = bitmapCache,
                            onCommand = onCommand,
                            onSelectEvent = onSelectEvent,
                            onInlineReplyFocusChanged = onInlineReplyFocusChanged,
                            onCollapse = onCollapse
                        )
                    }
                    else -> {
                        CompactEventPill(
                            event = primary,
                            shouldAnimate = state.shouldAnimate,
                            visualizerStyle = if (cfg.showEqualizer) cfg.visualizerStyle else MusicVisualizerStyle.OFF,
                            accentColor = accentColor,
                            bitmapCache = bitmapCache,
                            onQuickReply = { eventId ->
                                onInlineReplyFocusChanged(true, eventId)
                            }
                        )
                    }
                }
            }
        }

        // Animated floating satellite bubble(s) for multi-activity Split Mode (2 or 3+ concurrent activities)
        val showSplitBubbles = state.mode == IslandMode.Split && state.secondaryEvent != null
        val bubbleDiameter = animatedHeight.coerceIn(34.dp, 44.dp)

        AnimatedVisibility(
            visible = showSplitBubbles,
            enter = fadeIn(tween(180)) +
                scaleIn(initialScale = 0.62f, animationSpec = floatSpringSpec) +
                expandHorizontally(expandFrom = Alignment.Start, animationSpec = intSizeSpringSpec),
            exit = fadeOut(tween(120)) +
                scaleOut(targetScale = 0.62f, animationSpec = tween(120)) +
                shrinkHorizontally(shrinkTowards = Alignment.Start, animationSpec = intSizeSpringSpec)
        ) {
            val secondary = state.secondaryEvent
            if (secondary != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = if (attachedNotch) 3.dp else 0.dp)
                ) {
                    Spacer(Modifier.width(IslandSizing.SPLIT_BUBBLE_GAP_DP.dp))
                    FloatingActivityBubble(
                        event = secondary,
                        diameter = bubbleDiameter,
                        pillBgColor = pillBgColor,
                        borderStyle = cfg.borderStyle,
                        customBorderColor = customBorderColor,
                        borderWidthDp = borderWidthDp,
                        accent = resolveEventAccent(secondary, cfg.accentColorArgb, cfg.adaptiveAlbumColor),
                        shouldAnimate = state.shouldAnimate,
                        bitmapCache = bitmapCache,
                        overflowCount = 0,
                        testTag = "island_split_bubble",
                        onClick = {
                            haptics.click(cfg.hapticsEnabled)
                            onSelectEvent(secondary.id)
                        }
                    )

                    if (tertiaryEvent != null) {
                        Spacer(Modifier.width(IslandSizing.SPLIT_BUBBLE_GAP_DP.dp))
                        FloatingActivityBubble(
                            event = tertiaryEvent,
                            diameter = bubbleDiameter,
                            pillBgColor = pillBgColor,
                            borderStyle = cfg.borderStyle,
                            customBorderColor = customBorderColor,
                            borderWidthDp = borderWidthDp,
                            accent = resolveEventAccent(tertiaryEvent, cfg.accentColorArgb, cfg.adaptiveAlbumColor),
                            shouldAnimate = state.shouldAnimate,
                            bitmapCache = bitmapCache,
                            overflowCount = overflowExtraCount,
                            testTag = "island_split_bubble_tertiary",
                            onClick = {
                                haptics.click(cfg.hapticsEnabled)
                                onSelectEvent(tertiaryEvent.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingActivityBubble(
    event: IslandEvent,
    diameter: androidx.compose.ui.unit.Dp,
    pillBgColor: Color,
    borderStyle: IslandBorderStyle,
    customBorderColor: Color,
    borderWidthDp: androidx.compose.ui.unit.Dp,
    accent: Color,
    shouldAnimate: Boolean,
    bitmapCache: BitmapCacheManager,
    overflowCount: Int,
    testTag: String,
    onClick: () -> Unit
) {
    val animatedAccent by animateColorAsState(
        targetValue = accent,
        animationSpec = tween(220),
        label = "bubble_accent"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(diameter)
            .graphicsLayer()
            .clip(CircleShape)
            .background(pillBgColor)
            .drawWithContent {
                drawContent()
                if (borderStyle == IslandBorderStyle.NONE) return@drawWithContent
                val rim = when (borderStyle) {
                    IslandBorderStyle.DYNAMIC_GLOW -> animatedAccent.copy(alpha = 0.56f)
                    IslandBorderStyle.SOLID_CUSTOM -> customBorderColor.copy(alpha = 0.70f)
                    IslandBorderStyle.LIQUID_GLASS -> Color.White.copy(alpha = 0.24f)
                    else -> Color.White.copy(alpha = 0.14f)
                }
                drawCircle(color = rim, style = Stroke(width = borderWidthDp.toPx()))
            }
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        SecondarySplitGlyph(
            event = event,
            accent = animatedAccent,
            shouldAnimate = shouldAnimate,
            bitmapCache = bitmapCache
        )
        if (overflowCount > 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(horizontal = 3.5.dp, vertical = 0.5.dp)
            ) {
                Text(
                    text = "+$overflowCount",
                    color = Color.Black,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 9.sp,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun IdleCutoutPill(
    style: IdlePillStyle,
    accentColor: Color
) {
    when (style) {
        IdlePillStyle.MINIMAL_DOT -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.testTag("idle_minimal_dot")
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.85f))
                )
            }
        }
        IdlePillStyle.NOTCH_CAPSULE, IdlePillStyle.HIDDEN -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .testTag("idle_notch_capsule"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF141417))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.65f))
                )
            }
        }
    }
}

@Composable
private fun CompactEventPill(
    event: IslandEvent,
    shouldAnimate: Boolean,
    visualizerStyle: MusicVisualizerStyle,
    accentColor: Color,
    bitmapCache: BitmapCacheManager,
    onQuickReply: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        when (event) {
            is IslandEvent.Notification -> {
                NotificationAvatarWithBadge(
                    avatarCacheKey = event.avatarCacheKey,
                    appIconCacheKey = event.iconCacheKey,
                    accent = Color(event.accentArgb),
                    bitmapCache = bitmapCache,
                    size = 34.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = event.title,
                            color = Color.White,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = event.appName,
                            color = Color.White.copy(alpha = 0.50f),
                            fontFamily = BodyFontFamily,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (event.body.isNotBlank()) {
                        Text(
                            text = event.body,
                            color = Color.White.copy(alpha = 0.80f),
                            fontFamily = BodyFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (event.supportsInlineReply) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { onQuickReply(event.id) }
                            .testTag("sneak_peek_reply_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Reply,
                            contentDescription = "Direct reply",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            is IslandEvent.Music -> {
                CachedBitmapThumb(
                    cacheKey = event.artCacheKey,
                    bitmapCache = bitmapCache,
                    contentDescription = stringResource(R.string.cd_album_art),
                    fallbackIcon = Icons.Rounded.MusicNote,
                    fallbackTint = accentColor,
                    cornerRadius = 7.dp,
                    size = 24.dp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = event.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (visualizerStyle != MusicVisualizerStyle.OFF) {
                    Spacer(Modifier.width(8.dp))
                    LiveEqualizerBars(
                        isPlaying = event.isPlaying,
                        shouldAnimate = shouldAnimate,
                        color = accentColor,
                        style = visualizerStyle,
                        barCount = 6,
                        modifier = Modifier.size(width = 24.dp, height = 15.dp)
                    )
                }
            }
            is IslandEvent.Call -> {
                LivePulseBadge(shouldAnimate = shouldAnimate, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = event.callerName,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Rounded.Call, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(16.dp))
            }
            is IslandEvent.Timer -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(22.dp)) {
                    ProgressRingIndicator(progress = event.progress, color = AmberTimer, modifier = Modifier.size(20.dp))
                    Icon(Icons.Rounded.Timer, contentDescription = null, tint = AmberTimer, modifier = Modifier.size(12.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = event.label,
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatDurationMmSs(event.remainingMs),
                    color = AmberTimer,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    softWrap = false
                )
            }
            is IslandEvent.Stopwatch -> {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatDurationMmSs(event.elapsedMs),
                    color = Color.White,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    softWrap = false
                )
            }
            is IslandEvent.Navigation -> {
                Icon(Icons.Rounded.Navigation, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = event.distanceText.ifBlank { event.instruction },
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (event.etaText.isNotBlank()) {
                    Text(text = event.etaText, color = EmeraldLive, fontFamily = MonoFontFamily, fontSize = 11.sp, softWrap = false)
                }
            }
            is IslandEvent.Download -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(22.dp)) {
                    ProgressRingIndicator(progress = event.fraction, color = Color.White, modifier = Modifier.size(20.dp))
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = event.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(event.fraction * 100).toInt()}%",
                    color = Color.White,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    softWrap = false
                )
            }
            is IslandEvent.Charging -> {
                val color = if (event.isLowBattery) CoralCall else EmeraldLive
                Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (event.isLowBattery) "Low Battery" else "Charging",
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Text(text = "${event.levelPercent}%", color = color, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, softWrap = false)
            }
            is IslandEvent.Bluetooth -> {
                Icon(Icons.Rounded.BluetoothConnected, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = event.deviceName,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                event.batteryPercent?.let {
                    Text(text = "$it%", color = EmeraldLive, fontFamily = MonoFontFamily, fontSize = 11.sp, softWrap = false)
                }
            }
            is IslandEvent.RingerMode -> {
                val (icon, label, tint) = when (event.status) {
                    RingerStatus.SILENT -> Triple(Icons.Rounded.NotificationsOff, "Silent", CoralCall)
                    RingerStatus.VIBRATE -> Triple(Icons.Rounded.Vibration, "Vibrate", AmberTimer)
                    RingerStatus.NORMAL -> Triple(Icons.Rounded.Notifications, "Ring", Color.White)
                }
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(text = label, color = tint, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, softWrap = false)
            }
            is IslandEvent.Flashlight -> {
                Icon(Icons.Rounded.FlashlightOn, contentDescription = null, tint = AmberTimer, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (event.isOn) "Torch On" else "Torch Off",
                    color = AmberTimer,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    softWrap = false
                )
            }
            is IslandEvent.VoiceRecording -> {
                val activeTint = if (event.isPaused) AmberTimer else CoralCall
                LiveRecordingPulseIndicator(
                    isActive = !event.isPaused,
                    shouldAnimate = shouldAnimate,
                    color = activeTint,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(8.dp))
                if (event.isPaused) {
                    Text(
                        text = "Paused",
                        color = AmberTimer.copy(alpha = 0.90f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    RealTimeVoiceWaveform(
                        levels = event.waveformLevels,
                        currentAmplitude = event.amplitudeNormalized,
                        isActive = true,
                        shouldAnimate = shouldAnimate,
                        color = CoralCall,
                        barCount = 8,
                        modifier = Modifier
                            .weight(1f)
                            .height(16.dp)
                            .padding(end = 8.dp)
                    )
                }
                Text(
                    text = formatDurationMmSs(event.elapsedMs),
                    color = activeTint,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    softWrap = false
                )
            }
            is IslandEvent.ScreenRecording -> {
                LiveRecordingPulseIndicator(
                    isActive = event.isRecording,
                    shouldAnimate = shouldAnimate,
                    color = CoralCall,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "REC",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatDurationMmSs(event.elapsedMs),
                    color = CoralCall,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    softWrap = false
                )
            }
            is IslandEvent.Clock -> {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = event.dateText,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${event.timeText}:${event.secondsText}",
                    color = Color.White,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    softWrap = false
                )
            }
            is IslandEvent.QuickActions -> {
                Icon(Icons.Rounded.Apps, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(text = "Dock Tray", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, softWrap = false)
            }
        }
    }
}

@Composable
fun NotificationAvatarWithBadge(
    avatarCacheKey: String?,
    appIconCacheKey: String?,
    accent: Color,
    bitmapCache: BitmapCacheManager,
    size: androidx.compose.ui.unit.Dp
) {
    val cacheRevision by bitmapCache.cacheRevision.collectAsState()
    val hasAvatar = remember(avatarCacheKey, cacheRevision) { bitmapCache.getBitmap(avatarCacheKey) != null }
    if (hasAvatar) {
        Box(modifier = Modifier.size(size)) {
            CachedBitmapThumb(
                cacheKey = avatarCacheKey,
                bitmapCache = bitmapCache,
                contentDescription = stringResource(R.string.cd_app_icon),
                fallbackIcon = Icons.Rounded.Notifications,
                fallbackTint = accent,
                cornerRadius = size / 2,
                size = size
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .padding(1.5.dp)
            ) {
                CachedBitmapThumb(
                    cacheKey = appIconCacheKey,
                    bitmapCache = bitmapCache,
                    contentDescription = stringResource(R.string.cd_app_icon),
                    fallbackIcon = Icons.Rounded.Notifications,
                    fallbackTint = accent,
                    cornerRadius = 7.dp,
                    size = 13.dp
                )
            }
        }
    } else {
        CachedBitmapThumb(
            cacheKey = appIconCacheKey,
            bitmapCache = bitmapCache,
            contentDescription = stringResource(R.string.cd_app_icon),
            fallbackIcon = Icons.Rounded.Notifications,
            fallbackTint = accent,
            cornerRadius = 10.dp,
            size = size
        )
    }
}

@Composable
private fun SecondarySplitGlyph(
    event: IslandEvent,
    accent: Color,
    shouldAnimate: Boolean,
    bitmapCache: BitmapCacheManager
) {
    when (event) {
        is IslandEvent.Music -> CachedBitmapThumb(
            cacheKey = event.artCacheKey,
            bitmapCache = bitmapCache,
            contentDescription = stringResource(R.string.cd_album_art),
            fallbackTint = accent,
            cornerRadius = 12.dp,
            size = 22.dp
        )
        is IslandEvent.Timer -> Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
            ProgressRingIndicator(progress = event.progress, color = AmberTimer, modifier = Modifier.size(22.dp))
            Icon(Icons.Rounded.Timer, contentDescription = null, tint = AmberTimer, modifier = Modifier.size(12.dp))
        }
        is IslandEvent.Call -> LivePulseBadge(shouldAnimate = shouldAnimate, modifier = Modifier.size(22.dp))
        is IslandEvent.Navigation -> Icon(Icons.Rounded.Navigation, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(18.dp))
        is IslandEvent.Download -> Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
            ProgressRingIndicator(progress = event.fraction, color = Color.White, modifier = Modifier.size(22.dp))
            Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        }
        is IslandEvent.Charging -> Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(18.dp))
        is IslandEvent.Bluetooth -> Icon(Icons.Rounded.BluetoothConnected, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        is IslandEvent.Flashlight -> Icon(Icons.Rounded.FlashlightOn, contentDescription = null, tint = AmberTimer, modifier = Modifier.size(18.dp))
        is IslandEvent.RingerMode -> Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = CoralCall, modifier = Modifier.size(18.dp))
        is IslandEvent.Notification -> CachedBitmapThumb(
            cacheKey = event.iconCacheKey,
            bitmapCache = bitmapCache,
            contentDescription = stringResource(R.string.cd_app_icon),
            fallbackIcon = Icons.Rounded.Notifications,
            fallbackTint = accent,
            cornerRadius = 10.dp,
            size = 20.dp
        )
        is IslandEvent.Stopwatch -> Icon(Icons.Rounded.Timer, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        is IslandEvent.VoiceRecording -> LiveRecordingPulseIndicator(
            isActive = !event.isPaused,
            shouldAnimate = shouldAnimate,
            color = if (event.isPaused) AmberTimer else CoralCall,
            modifier = Modifier.size(18.dp)
        )
        is IslandEvent.ScreenRecording -> LiveRecordingPulseIndicator(
            isActive = event.isRecording,
            shouldAnimate = shouldAnimate,
            color = CoralCall,
            modifier = Modifier.size(18.dp)
        )
        is IslandEvent.Clock -> Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        is IslandEvent.QuickActions -> Icon(Icons.Rounded.Apps, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

private fun resolveEventAccent(
    event: IslandEvent?,
    defaultAccentArgb: Int,
    adaptiveAlbumColor: Boolean
): Color {
    return when (event) {
        is IslandEvent.Music -> if (adaptiveAlbumColor) Color(event.accentArgb) else Color(defaultAccentArgb)
        is IslandEvent.Call -> EmeraldLive
        is IslandEvent.VoiceRecording, is IslandEvent.ScreenRecording -> CoralCall
        is IslandEvent.Clock -> Color.White
        is IslandEvent.Timer -> AmberTimer
        is IslandEvent.Stopwatch -> ElectricCyan
        is IslandEvent.Navigation -> EmeraldLive
        is IslandEvent.Download -> ElectricCyan
        is IslandEvent.Charging -> if (event.isLowBattery) CoralCall else EmeraldLive
        is IslandEvent.Bluetooth -> ElectricCyan
        is IslandEvent.Flashlight -> AmberTimer
        is IslandEvent.RingerMode -> if (event.status == RingerStatus.SILENT) CoralCall else AmberTimer
        is IslandEvent.Notification -> Color(event.accentArgb)
        else -> Color(defaultAccentArgb)
    }
}
