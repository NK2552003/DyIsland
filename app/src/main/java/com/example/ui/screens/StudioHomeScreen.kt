package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.haptics.IslandHaptics
import com.example.core.memory.BitmapCacheManager
import com.example.core.permissions.PermissionSnapshot
import com.example.core.permissions.PermissionStatusChecker
import com.example.domain.model.GestureType
import com.example.domain.model.IslandMode
import com.example.domain.model.IslandUiState
import com.example.overlay.IslandCommand
import com.example.overlay.ui.IslandOverlayRoot
import com.example.ui.PerformanceHudState
import com.example.ui.components.PreferenceActionRow
import com.example.ui.components.PreferenceDivider
import com.example.ui.components.PreferenceGroup
import com.example.ui.components.PreferencePageHeader
import com.example.ui.components.PreferenceSectionHeader
import com.example.ui.theme.AmberTimer
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun StudioHomeScreen(
    uiState: IslandUiState,
    permissions: PermissionSnapshot,
    perfHud: PerformanceHudState,
    bitmapCache: BitmapCacheManager,
    haptics: IslandHaptics,
    permissionChecker: PermissionStatusChecker,
    onToggleMaster: (Boolean) -> Unit,
    onGesture: (GestureType) -> Unit,
    onCommand: (IslandCommand) -> Unit,
    onInlineReplyFocusChanged: (Boolean, String?) -> Unit,
    onSelectEvent: (String) -> Unit,
    onCollapse: () -> Unit,
    onTogglePreviewExpand: () -> Unit,
    onStartTimer: (Int) -> Unit,
    onToggleStopwatch: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onCycleRinger: () -> Unit,
    onCheckBattery: () -> Unit,
    onOpenQuickHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val statusSubtitle = when {
        uiState.isOverlayServiceConnected && uiState.config.masterEnabled ->
            "Active • ${if (uiState.useAttachedNotch) "Attached Notch" else "Floating Pill"}"
        !permissions.accessibilityEnabled -> "Overlay permission required"
        else -> "Paused"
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
            // Editorial iOS 27 Monochrome Header + Master Switch
            item(key = "header") {
                PreferencePageHeader(
                    title = "Island",
                    subtitle = statusSubtitle,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (uiState.isOverlayServiceConnected && uiState.config.masterEnabled) EmeraldLive
                                        else AmberTimer
                                    )
                            )
                            Spacer(Modifier.width(10.dp))
                            Switch(
                                checked = uiState.config.masterEnabled,
                                onCheckedChange = onToggleMaster,
                                modifier = Modifier.testTag("master_island_switch")
                            )
                        }
                    }
                )
            }

            // Accurate Live Preview Stage (uses actual BoxWithConstraints width for full-width expanded & concave notch)
            item(key = "live_stage") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF0A0A0C),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                    ) {
                        if (uiState.useAttachedNotch) {
                            // Top phone bezel strip so concave attached notch ears melt seamlessly out of the frame
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .background(Color(uiState.config.pillBackgroundArgb))
                            )
                        }

                        BoxWithConstraints(
                            contentAlignment = if (uiState.useAttachedNotch) Alignment.TopCenter else Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 128.dp)
                                .padding(
                                    top = if (uiState.useAttachedNotch) 0.dp else 16.dp,
                                    bottom = 16.dp
                                )
                        ) {
                            val stageWidthDp = maxWidth.value
                            if (uiState.mode == IslandMode.Hidden) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = 24.dp)
                                ) {
                                    Text(
                                        text = "Auto-Hidden While Idle",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Tap any Live Control below or switch Idle Style in Design",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.45f),
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                IslandOverlayRoot(
                                    state = uiState,
                                    bitmapCache = bitmapCache,
                                    haptics = haptics,
                                    availableWidthDp = stageWidthDp,
                                    onGesture = onGesture,
                                    onCommand = onCommand,
                                    onInlineReplyFocusChanged = onInlineReplyFocusChanged,
                                    onSelectEvent = onSelectEvent,
                                    onCollapse = onCollapse
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.cutout.detectedPositionLabel,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            if (uiState.activeEvents.isNotEmpty()) {
                                val isExpanded = uiState.mode == IslandMode.Expanded
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                        .clickable(onClick = onTogglePreviewExpand)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("studio_toggle_expand_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Rounded.UnfoldLess else Icons.Rounded.UnfoldMore,
                                        contentDescription = if (isExpanded) "Collapse preview" else "Expand preview",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = if (isExpanded) "Collapse" else "Expand",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = "${perfHud.smoothPercent}% • ${String.format(Locale.US, "%.1fMB", perfHud.pssOrHeapMb)}",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Required System Access (only displayed when missing)
            if (!permissions.accessibilityEnabled || !permissions.notificationListenerEnabled) {
                item(key = "perm_group") {
                    Column {
                        PreferenceSectionHeader("Required Access")
                        PreferenceGroup {
                            if (!permissions.accessibilityEnabled) {
                                PreferenceActionRow(
                                    title = "Island Overlay Service",
                                    summary = "Draw pill around front camera cutout",
                                    icon = Icons.Rounded.AccessibilityNew,
                                    trailingText = "Enable",
                                    trailingColor = MaterialTheme.colorScheme.primary,
                                    testTag = "studio_enable_accessibility",
                                    onClick = { context.startActivity(permissionChecker.accessibilitySettingsIntent()) }
                                )
                            }
                            if (!permissions.accessibilityEnabled && !permissions.notificationListenerEnabled) {
                                PreferenceDivider()
                            }
                            if (!permissions.notificationListenerEnabled) {
                                PreferenceActionRow(
                                    title = "Notification & Media Access",
                                    summary = "Sneak-peek alerts, WhatsApp/Telegram reply & music",
                                    icon = Icons.Rounded.NotificationsActive,
                                    trailingText = "Enable",
                                    trailingColor = MaterialTheme.colorScheme.primary,
                                    testTag = "studio_enable_notif_listener",
                                    onClick = { context.startActivity(permissionChecker.notificationListenerSettingsIntent()) }
                                )
                            }
                        }
                    }
                }
            }

            // Quick Live Controls (minimal monochrome 2x3 grid)
            item(key = "quick_controls") {
                Column {
                    PreferenceSectionHeader("Live Controls")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            MinimalControlTile(Icons.Rounded.Timer, "5m Timer", "launch_timer_5m", Modifier.weight(1f)) { onStartTimer(5) }
                            MinimalControlTile(Icons.Rounded.PlayArrow, "Stopwatch", "launch_stopwatch", Modifier.weight(1f)) { onToggleStopwatch() }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            MinimalControlTile(Icons.Rounded.FlashlightOn, "Flashlight", "launch_flashlight", Modifier.weight(1f)) { onToggleFlashlight() }
                            MinimalControlTile(Icons.Rounded.Vibration, "Ringer", "launch_ringer", Modifier.weight(1f)) { onCycleRinger() }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            MinimalControlTile(Icons.Rounded.BatteryChargingFull, "Battery", "launch_battery", Modifier.weight(1f)) { onCheckBattery() }
                            MinimalControlTile(Icons.Rounded.Apps, "Quick Hub", "launch_quick_hub", Modifier.weight(1f)) { onOpenQuickHub() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalControlTile(
    icon: ImageVector,
    label: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
