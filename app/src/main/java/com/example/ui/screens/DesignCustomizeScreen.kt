package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.CameraPlacementMode
import com.example.domain.model.CutoutGeometry
import com.example.domain.model.GestureAction
import com.example.domain.model.GestureType
import com.example.domain.model.IdlePillStyle
import com.example.domain.model.IslandBorderStyle
import com.example.domain.model.IslandConfig
import com.example.domain.model.MusicVisualizerStyle
import com.example.domain.model.NotchShape
import com.example.overlay.ui.LiveEqualizerBars
import com.example.ui.components.PreferenceDivider
import com.example.ui.components.PreferenceGroup
import com.example.ui.components.PreferencePageHeader
import com.example.ui.components.PreferenceSectionHeader
import com.example.ui.components.PreferenceSliderRow
import com.example.ui.components.PreferenceSwitchRow
import com.github.skydoves.colorpicker.compose.BrightnessSlider
import com.github.skydoves.colorpicker.compose.HsvColorPicker
import com.github.skydoves.colorpicker.compose.rememberColorPickerController
import java.util.Locale

@Composable
fun DesignCustomizeScreen(
    config: IslandConfig,
    cutout: CutoutGeometry,
    onUpdateConfig: ((IslandConfig) -> IslandConfig) -> Unit,
    onSetAutoDetect: (Boolean) -> Unit,
    onSetNotchShape: (NotchShape) -> Unit,
    onSetPlacementMode: (CameraPlacementMode) -> Unit,
    onSetIdlePillStyle: (IdlePillStyle) -> Unit,
    onSetBorderStyle: (IslandBorderStyle) -> Unit,
    onSetVisualizerStyle: (MusicVisualizerStyle) -> Unit,
    onSetGesture: (GestureType, GestureAction) -> Unit,
    modifier: Modifier = Modifier
) {
    var colorTarget by remember { mutableIntStateOf(0) } // 0 = Accent, 1 = Pill Surface, 2 = Border
    var showColorWheel by remember { mutableStateOf(false) }
    val colorController = rememberColorPickerController()

    val isAutoMode = config.autoDetectNotch && config.cameraPlacementMode == CameraPlacementMode.AUTO
    val isAttached = config.shouldUseAttachedNotch(cutout)

    val presetSwatches = remember {
        listOf(
            Color(0xFF000000),
            Color(0xFF141417),
            Color(0xFFFFFFFF),
            Color(0xFFA1A1AA),
            Color(0xFF38BDF8),
            Color(0xFF34D399),
            Color(0xFFFBBF24),
            Color(0xFFFB7185)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "title") {
                PreferencePageHeader(
                    title = "Design",
                    subtitle = "${if (isAutoMode) "Auto-detected" else "Manual"} • ${if (isAttached) "Attached Notch" else "Floating Pill"}"
                )
            }

            // Mutually Exclusive Auto-Detect vs Manual (Attached Notch / Floating Pill)
            item(key = "placement_group") {
                Column {
                    PreferenceSectionHeader("Camera Placement")
                    PreferenceGroup {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Mode",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = isAutoMode,
                                        onClick = { onSetAutoDetect(true) },
                                        label = { Text("Auto-Detect", maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("placement_auto")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = !isAutoMode && config.cameraPlacementMode == CameraPlacementMode.ATTACHED_TOP_NOTCH,
                                        onClick = { onSetPlacementMode(CameraPlacementMode.ATTACHED_TOP_NOTCH) },
                                        label = { Text("Manual: Attached Notch", maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("placement_attached_top_notch")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = !isAutoMode && config.cameraPlacementMode == CameraPlacementMode.FLOATING_PILL,
                                        onClick = { onSetPlacementMode(CameraPlacementMode.FLOATING_PILL) },
                                        label = { Text("Manual: Floating Pill", maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("placement_floating_pill")
                                    )
                                }
                            }
                            Text(
                                text = if (isAutoMode) {
                                    "${cutout.detectedPositionLabel} (${cutout.widthPx}×${cutout.heightPx}px)"
                                } else if (isAttached) {
                                    "Flush to top bezel with organic concave shoulders"
                                } else {
                                    "Detached floating pill with custom X/Y placement"
                                },
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (!isAutoMode) {
                            PreferenceDivider(insetStart = 16.dp)
                            PreferenceSliderRow(
                                title = "Horizontal offset",
                                valueText = "${config.horizontalOffsetDp.toInt()} dp",
                                value = config.horizontalOffsetDp,
                                valueRange = -140f..140f,
                                testTag = "slider_offset_x",
                                onValueChange = { v -> onUpdateConfig { it.copy(horizontalOffsetDp = v) } }
                            )
                            if (!isAttached) {
                                PreferenceDivider(insetStart = 16.dp)
                                PreferenceSliderRow(
                                    title = "Vertical offset",
                                    valueText = "${config.verticalOffsetDp.toInt()} dp",
                                    value = config.verticalOffsetDp,
                                    valueRange = 0f..56f,
                                    testTag = "slider_offset_y",
                                    onValueChange = { v -> onUpdateConfig { it.copy(verticalOffsetDp = v) } }
                                )
                            }
                        }
                    }
                }
            }

            // Idle Pill Design (Hidden / Minimal Dot / Notch Capsule)
            item(key = "idle_pill_group") {
                Column {
                    PreferenceSectionHeader("Idle Pill Design")
                    PreferenceGroup {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Choose what shows when no live activity is running",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(IdlePillStyle.entries) { style ->
                                    FilterChip(
                                        selected = config.effectiveIdleStyle == style,
                                        onClick = { onSetIdlePillStyle(style) },
                                        label = { Text(style.displayLabel(), maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("idle_style_${style.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Notch Geometry & Expanded Layout
            item(key = "notch_geometry_group") {
                Column {
                    PreferenceSectionHeader("Notch & Size")
                    PreferenceGroup {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Notch silhouette",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(NotchShape.entries) { shape ->
                                    FilterChip(
                                        selected = config.notchShape == shape,
                                        onClick = { onSetNotchShape(shape) },
                                        label = { Text(shape.displayLabel(), maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("shape_${shape.name.lowercase()}")
                                    )
                                }
                            }
                        }
                        PreferenceDivider(insetStart = 16.dp)
                        PreferenceSwitchRow(
                            title = "Full-width expanded view",
                            summary = "Span expanded music, alerts, and controls across the full screen width",
                            checked = config.fullWidthExpanded,
                            testTag = "toggle_full_width_expanded",
                            onCheckedChange = { v -> onUpdateConfig { it.copy(fullWidthExpanded = v) } }
                        )
                        if (isAttached) {
                            PreferenceDivider(insetStart = 16.dp)
                            PreferenceSliderRow(
                                title = "Attached shoulder curve",
                                valueText = "${config.notchShoulderDp.toInt()} dp",
                                value = config.notchShoulderDp,
                                valueRange = 6f..24f,
                                testTag = "slider_shoulder",
                                onValueChange = { v -> onUpdateConfig { it.copy(notchShoulderDp = v) } }
                            )
                        }
                        PreferenceDivider(insetStart = 16.dp)
                        PreferenceSliderRow(
                            title = "Compact width scale",
                            valueText = String.format(Locale.US, "%.2fx", config.pillWidthScale),
                            value = config.pillWidthScale,
                            valueRange = 0.75f..1.40f,
                            testTag = "slider_width_scale",
                            onValueChange = { v -> onUpdateConfig { it.copy(pillWidthScale = v) } }
                        )
                        PreferenceDivider(insetStart = 16.dp)
                        PreferenceSliderRow(
                            title = "Compact height",
                            valueText = "${config.pillHeightDp.toInt()} dp",
                            value = config.pillHeightDp,
                            valueRange = 28f..48f,
                            testTag = "slider_height",
                            onValueChange = { v -> onUpdateConfig { it.copy(pillHeightDp = v) } }
                        )
                        PreferenceDivider(insetStart = 16.dp)
                        PreferenceSliderRow(
                            title = "Corner radius",
                            valueText = "${config.cornerRadiusDp.toInt()} dp",
                            value = config.cornerRadiusDp,
                            valueRange = 14f..32f,
                            testTag = "slider_radius",
                            onValueChange = { v -> onUpdateConfig { it.copy(cornerRadiusDp = v) } }
                        )
                    }
                }
            }

            // Border Customization
            item(key = "border_group") {
                Column {
                    PreferenceSectionHeader("Border & Rim")
                    PreferenceGroup {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Border style",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(IslandBorderStyle.entries) { style ->
                                    FilterChip(
                                        selected = config.borderStyle == style,
                                        onClick = { onSetBorderStyle(style) },
                                        label = { Text(style.displayLabel(), maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("border_${style.name.lowercase()}")
                                    )
                                }
                            }
                        }
                        if (config.borderStyle != IslandBorderStyle.NONE) {
                            PreferenceDivider(insetStart = 16.dp)
                            PreferenceSliderRow(
                                title = "Border thickness",
                                valueText = String.format(Locale.US, "%.1f dp", config.borderWidthDp),
                                value = config.borderWidthDp,
                                valueRange = 0.5f..2.5f,
                                testTag = "slider_border_width",
                                onValueChange = { v -> onUpdateConfig { it.copy(borderWidthDp = v) } }
                            )
                        }
                    }
                }
            }

            // iOS 27 Music Visualizer & Motion
            item(key = "visualizer_group") {
                Column {
                    PreferenceSectionHeader("Music Visualizer & Motion")
                    PreferenceGroup {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Visualizer style",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (config.visualizerStyle != MusicVisualizerStyle.OFF) {
                                    LiveEqualizerBars(
                                        isPlaying = true,
                                        shouldAnimate = true,
                                        color = Color(config.accentColorArgb),
                                        style = config.visualizerStyle,
                                        barCount = 6,
                                        modifier = Modifier.size(width = 34.dp, height = 20.dp)
                                    )
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(MusicVisualizerStyle.entries) { style ->
                                    FilterChip(
                                        selected = config.visualizerStyle == style,
                                        onClick = { onSetVisualizerStyle(style) },
                                        label = { Text(style.displayLabel(), maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("visualizer_${style.name.lowercase()}")
                                    )
                                }
                            }
                        }
                        PreferenceDivider(insetStart = 16.dp)
                        PreferenceSwitchRow(
                            title = "Dual split pill",
                            summary = "Show companion bubble for secondary activity",
                            checked = config.splitPillEnabled,
                            onCheckedChange = { v -> onUpdateConfig { it.copy(splitPillEnabled = v) } }
                        )
                        PreferenceDivider(insetStart = 16.dp)
                        PreferenceSliderRow(
                            title = "Animation speed",
                            valueText = String.format(Locale.US, "%.2fx", config.animationSpeed),
                            value = config.animationSpeed,
                            valueRange = 0.6f..1.8f,
                            testTag = "slider_anim_speed",
                            onValueChange = { v -> onUpdateConfig { it.copy(animationSpeed = v) } }
                        )
                        PreferenceDivider(insetStart = 16.dp)
                        PreferenceSliderRow(
                            title = "Auto-collapse delay",
                            valueText = String.format(Locale.US, "%.1fs", config.autoCollapseDelayMs / 1000f),
                            value = config.autoCollapseDelayMs.toFloat(),
                            valueRange = 2000f..10000f,
                            testTag = "slider_collapse_delay",
                            onValueChange = { v -> onUpdateConfig { it.copy(autoCollapseDelayMs = v.toLong()) } }
                        )
                    }
                }
            }

            // Dynamic Colors & Monochrome Palette
            item(key = "color_group") {
                Column {
                    PreferenceSectionHeader("Dynamic Colors")
                    PreferenceGroup {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            PreferenceSwitchRow(
                                title = "System wallpaper dynamic accent",
                                summary = "Blend Material You wallpaper tones over monochrome OLED black",
                                checked = config.useDynamicAppColors,
                                testTag = "toggle_dynamic_app_colors",
                                onCheckedChange = { v -> onUpdateConfig { it.copy(useDynamicAppColors = v) } }
                            )
                            PreferenceDivider(insetStart = 16.dp)
                        }
                        PreferenceSwitchRow(
                            title = "Extract album art colors",
                            summary = "Match music visualizer, seek bar, and dynamic border to playing artwork",
                            checked = config.adaptiveAlbumColor,
                            onCheckedChange = { v -> onUpdateConfig { it.copy(adaptiveAlbumColor = v) } }
                        )
                        PreferenceDivider(insetStart = 16.dp)
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                item {
                                    FilterChip(
                                        selected = colorTarget == 0,
                                        onClick = { colorTarget = 0 },
                                        label = { Text("Accent", maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("color_target_accent")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = colorTarget == 1,
                                        onClick = { colorTarget = 1 },
                                        label = { Text("Pill Surface", maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("color_target_bg")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = colorTarget == 2,
                                        onClick = { colorTarget = 2 },
                                        label = { Text("Border", maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("color_target_border")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = showColorWheel,
                                        onClick = { showColorWheel = !showColorWheel },
                                        label = { Text(if (showColorWheel) "Hide Wheel" else "Wheel", maxLines = 1, softWrap = false) }
                                    )
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(presetSwatches) { swatch ->
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                            .clickable {
                                                val argb = swatch.toArgb()
                                                onUpdateConfig { cfg ->
                                                    when (colorTarget) {
                                                        0 -> cfg.copy(accentColorArgb = argb)
                                                        1 -> cfg.copy(pillBackgroundArgb = argb)
                                                        else -> cfg.copy(borderColorArgb = argb)
                                                    }
                                                }
                                            }
                                    )
                                }
                            }

                            if (showColorWheel) {
                                HsvColorPicker(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(176.dp),
                                    controller = colorController,
                                    onColorChanged = { envelope ->
                                        if (envelope.fromUser) {
                                            val argb = envelope.color.toArgb()
                                            onUpdateConfig { cfg ->
                                                when (colorTarget) {
                                                    0 -> cfg.copy(accentColorArgb = argb)
                                                    1 -> cfg.copy(pillBackgroundArgb = argb)
                                                    else -> cfg.copy(borderColorArgb = argb)
                                                }
                                            }
                                        }
                                    }
                                )
                                BrightnessSlider(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(26.dp),
                                    controller = colorController
                                )
                            }
                        }
                    }
                }
            }

            // Gestures
            item(key = "gestures_group") {
                Column {
                    PreferenceSectionHeader("Gestures")
                    PreferenceGroup {
                        GestureType.entries.forEachIndexed { idx, gesture ->
                            GesturePreferenceRow(
                                gesture = gesture,
                                currentAction = config.actionFor(gesture),
                                onSelect = { action -> onSetGesture(gesture, action) }
                            )
                            if (idx < GestureType.entries.lastIndex) {
                                PreferenceDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GesturePreferenceRow(
    gesture: GestureType,
    currentAction: GestureAction,
    onSelect: (GestureAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("gesture_${gesture.name.lowercase()}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = gesture.displayLabel(),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = currentAction.displayLabel(),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            GestureAction.entries.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.displayLabel()) },
                    onClick = {
                        onSelect(action)
                        expanded = false
                    }
                )
            }
        }
    }
}

private fun IdlePillStyle.displayLabel(): String = when (this) {
    IdlePillStyle.HIDDEN -> "Auto-Hide"
    IdlePillStyle.MINIMAL_DOT -> "Minimal Dot"
    IdlePillStyle.NOTCH_CAPSULE -> "Notch Capsule"
}

private fun IslandBorderStyle.displayLabel(): String = when (this) {
    IslandBorderStyle.NONE -> "None"
    IslandBorderStyle.SUBTLE_HAIRLINE -> "Hairline"
    IslandBorderStyle.LIQUID_GLASS -> "Liquid Glass"
    IslandBorderStyle.DYNAMIC_GLOW -> "Dynamic Glow"
    IslandBorderStyle.SOLID_CUSTOM -> "Solid Custom"
}

private fun MusicVisualizerStyle.displayLabel(): String = when (this) {
    MusicVisualizerStyle.IOS27_FLUID_WAVE -> "iOS 27 Fluid"
    MusicVisualizerStyle.SPECTRUM_BARS -> "Spectrum"
    MusicVisualizerStyle.MONOCHROME_PULSE -> "Monochrome"
    MusicVisualizerStyle.MINIMAL_DOTS -> "Dots"
    MusicVisualizerStyle.OFF -> "Off"
}

private fun NotchShape.displayLabel(): String = when (this) {
    NotchShape.LIQUID_GLASS_IOS27 -> "iOS 27 Glass"
    NotchShape.ATTACHED_NOTCH -> "Attached Notch"
    NotchShape.PILL -> "Minimal Pill"
    NotchShape.HOLE_PUNCH_CENTER -> "Center Punch"
    NotchShape.HOLE_PUNCH_LEFT -> "Left Punch"
    NotchShape.HOLE_PUNCH_RIGHT -> "Right Punch"
    NotchShape.WATERDROP -> "Waterdrop"
}

private fun GestureType.displayLabel(): String = when (this) {
    GestureType.TAP -> "Single tap"
    GestureType.DOUBLE_TAP -> "Double tap"
    GestureType.LONG_PRESS -> "Long press"
    GestureType.SWIPE_LEFT -> "Swipe left"
    GestureType.SWIPE_RIGHT -> "Swipe right"
    GestureType.SWIPE_UP -> "Swipe up"
    GestureType.SWIPE_DOWN -> "Swipe down"
}

private fun GestureAction.displayLabel(): String = when (this) {
    GestureAction.EXPAND_OR_COLLAPSE -> "Expand / Collapse"
    GestureAction.OPEN_APP -> "Open source app"
    GestureAction.DISMISS_CURRENT -> "Dismiss"
    GestureAction.CYCLE_NEXT -> "Next activity"
    GestureAction.CYCLE_PREVIOUS -> "Previous activity"
    GestureAction.TOGGLE_MEDIA_PLAY_PAUSE -> "Play / Pause"
    GestureAction.MEDIA_NEXT -> "Next track"
    GestureAction.MEDIA_PREVIOUS -> "Previous track"
    GestureAction.TOGGLE_FLASHLIGHT -> "Flashlight"
    GestureAction.CYCLE_RINGER -> "Cycle ringer"
    GestureAction.OPEN_QUICK_ACTIONS -> "Quick Hub"
    GestureAction.NONE -> "Off"
}
