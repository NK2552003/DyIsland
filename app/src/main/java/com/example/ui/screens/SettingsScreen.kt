package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.permissions.PermissionSnapshot
import com.example.core.permissions.PermissionStatusChecker
import com.example.domain.model.IdlePillStyle
import com.example.domain.model.IslandConfig
import com.example.domain.model.SystemPopupSuppressionMode
import com.example.ui.components.PreferenceActionRow
import com.example.ui.components.PreferenceDivider
import com.example.ui.components.PreferenceGroup
import com.example.ui.components.PreferencePageHeader
import com.example.ui.components.PreferenceSectionHeader
import com.example.ui.components.PreferenceSwitchRow
import com.example.ui.theme.EmeraldLive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Monochrome iOS 27 System Preferences Settings screen with generous top spacing,
 * floating dock bottom clearance, auto-collapse controls, and live System Font Size display.
 */
@Composable
fun SettingsScreen(
    config: IslandConfig,
    permissions: PermissionSnapshot,
    permissionChecker: PermissionStatusChecker,
    onUpdateConfig: ((IslandConfig) -> IslandConfig) -> Unit,
    onExportJson: suspend () -> String,
    onImportJson: (String) -> Unit,
    onResetDefaults: () -> Unit,
    onOpenOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val systemFontPercent = (LocalDensity.current.fontScale * 100f).roundToInt()

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = onExportJson()
                withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                        }
                    }
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                }
                if (!raw.isNullOrBlank()) {
                    onImportJson(raw)
                }
            }
        }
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
                    title = "Settings",
                    subtitle = "Behavior, system permissions & backup"
                )
            }

            // Always-On Persistence & System Popup Suppression
            item(key = "always_on_and_popups_group") {
                Column {
                    PreferenceSectionHeader("Always-On & System Popups")
                    PreferenceGroup {
                        PreferenceSwitchRow(
                            title = "Keep always on after closing",
                            summary = "Keeps Island running persistently even when swiped away from Recents",
                            icon = Icons.Rounded.AllInclusive,
                            checked = config.keepAliveAfterClose,
                            testTag = "settings_keep_always_on",
                            onCheckedChange = { v -> onUpdateConfig { it.copy(keepAliveAfterClose = v) } }
                        )
                        PreferenceDivider()
                        PreferenceSwitchRow(
                            title = "Tap idle pill to open Favorite Tray",
                            summary = "Touch dot or notch capsule in idle state to open Timer, Clock, Recorder & Accessibility dock",
                            icon = Icons.Rounded.Apps,
                            checked = config.idleTapOpensTray,
                            testTag = "settings_idle_tap_tray",
                            onCheckedChange = { v -> onUpdateConfig { it.copy(idleTapOpensTray = v) } }
                        )
                        PreferenceDivider()
                        PreferenceSwitchRow(
                            title = "Disable system popups",
                            summary = "Suppress duplicate Android heads-up banners for every app and system alert",
                            icon = Icons.Rounded.NotificationsOff,
                            checked = config.suppressSystemPopups,
                            testTag = "settings_suppress_popups",
                            onCheckedChange = { enabled ->
                                onUpdateConfig {
                                    it.copy(
                                        suppressSystemPopups = enabled,
                                        popupSuppressionMode = if (!enabled) {
                                            SystemPopupSuppressionMode.OFF
                                        } else if (it.popupSuppressionMode == SystemPopupSuppressionMode.OFF) {
                                            SystemPopupSuppressionMode.DISMISS_TO_ISLAND
                                        } else {
                                            it.popupSuppressionMode
                                        }
                                    )
                                }
                            }
                        )
                        if (config.suppressSystemPopups) {
                            PreferenceDivider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Popup suppression engine",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item {
                                        FilterChip(
                                            selected = config.popupSuppressionMode == SystemPopupSuppressionMode.DISMISS_TO_ISLAND,
                                            onClick = {
                                                onUpdateConfig {
                                                    it.copy(
                                                        suppressSystemPopups = true,
                                                        popupSuppressionMode = SystemPopupSuppressionMode.DISMISS_TO_ISLAND
                                                    )
                                                }
                                            },
                                            label = { Text("Dismiss to Island", maxLines = 1, softWrap = false) },
                                            modifier = Modifier.testTag("popup_mode_dismiss")
                                        )
                                    }
                                    item {
                                        FilterChip(
                                            selected = config.popupSuppressionMode == SystemPopupSuppressionMode.FULL_SYSTEM_DND,
                                            onClick = {
                                                onUpdateConfig {
                                                    it.copy(
                                                        suppressSystemPopups = true,
                                                        popupSuppressionMode = SystemPopupSuppressionMode.FULL_SYSTEM_DND
                                                    )
                                                }
                                                if (!permissions.dndPolicyGranted) {
                                                    context.startActivity(permissionChecker.dndPolicySettingsIntent())
                                                }
                                            },
                                            label = { Text("Block All (OS DND Policy)", maxLines = 1, softWrap = false) },
                                            modifier = Modifier.testTag("popup_mode_dnd")
                                        )
                                    }
                                }
                                Text(
                                    text = if (config.popupSuppressionMode == SystemPopupSuppressionMode.FULL_SYSTEM_DND) {
                                        if (permissions.dndPolicyGranted) {
                                            "OS-level peeking suppression active — blocks every app & system heads-up popup while keeping Island active."
                                        } else {
                                            "Grant Do Not Disturb access below to enable global OS-level popup suppression."
                                        }
                                    } else {
                                        "Immediately clears duplicate system heads-up alerts as soon as Island captures them."
                                    },
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Visibility, Auto-Collapse & Sneak-Peek Behavior
            item(key = "visibility_group") {
                Column {
                    PreferenceSectionHeader("Visibility & Auto-Collapse")
                    PreferenceGroup {
                        PreferenceSwitchRow(
                            title = "Auto-hide when idle",
                            summary = "Hide pill completely when no live activity is running",
                            icon = Icons.Rounded.VisibilityOff,
                            checked = !config.effectiveIdleVisible,
                            testTag = "settings_auto_hide_idle",
                            onCheckedChange = { autoHide ->
                                onUpdateConfig {
                                    it.copy(
                                        keepIdlePillVisible = !autoHide,
                                        idlePillStyle = if (autoHide) IdlePillStyle.HIDDEN else IdlePillStyle.NOTCH_CAPSULE
                                    )
                                }
                            }
                        )
                        PreferenceDivider()
                        PreferenceSwitchRow(
                            title = "Auto-collapse expanded view",
                            summary = "Return to compact pill after inactivity or tapping outside",
                            icon = Icons.Rounded.TimerOff,
                            checked = config.autoCollapseExpanded,
                            testTag = "settings_auto_collapse",
                            onCheckedChange = { v -> onUpdateConfig { it.copy(autoCollapseExpanded = v) } }
                        )
                        PreferenceDivider()
                        PreferenceSwitchRow(
                            title = "Sneak-peek reveal",
                            summary = "Show compact sender, message preview & quick reply on alerts",
                            icon = Icons.Rounded.NotificationsActive,
                            checked = config.sneakPeekNotifications,
                            testTag = "settings_sneak_peek",
                            onCheckedChange = { v -> onUpdateConfig { it.copy(sneakPeekNotifications = v) } }
                        )
                        PreferenceDivider()
                        PreferenceSwitchRow(
                            title = "Auto-expand notifications",
                            summary = "Automatically open full-width card instead of sneak-peek",
                            icon = Icons.Rounded.NotificationsActive,
                            checked = config.autoExpandNotifications,
                            testTag = "settings_auto_expand",
                            onCheckedChange = { v -> onUpdateConfig { it.copy(autoExpandNotifications = v) } }
                        )
                        PreferenceDivider()
                        PreferenceSwitchRow(
                            title = "Hide in fullscreen apps",
                            summary = "Pause overlay during videos and immersive games",
                            icon = Icons.Rounded.Fullscreen,
                            checked = config.hideInFullscreen,
                            onCheckedChange = { v -> onUpdateConfig { it.copy(hideInFullscreen = v) } }
                        )
                        PreferenceDivider()
                        PreferenceSwitchRow(
                            title = "Hide in landscape",
                            summary = "Suppress pill when display rotates horizontally",
                            icon = Icons.Rounded.ScreenRotation,
                            checked = config.hideInLandscape,
                            onCheckedChange = { v -> onUpdateConfig { it.copy(hideInLandscape = v) } }
                        )
                    }
                }
            }

            // System & Permissions
            item(key = "system_group") {
                Column {
                    PreferenceSectionHeader("System & Display")
                    PreferenceGroup {
                        PreferenceActionRow(
                            title = "System font size",
                            summary = "Overlay and settings scale automatically with Android Display settings",
                            icon = Icons.Rounded.FormatSize,
                            trailingText = "$systemFontPercent%",
                            trailingColor = MaterialTheme.colorScheme.primary,
                            showChevron = false,
                            onClick = {}
                        )
                        PreferenceDivider()
                        PreferenceSwitchRow(
                            title = "Haptic feedback",
                            summary = "Crisp tactile clicks on gestures and controls",
                            icon = Icons.Rounded.TouchApp,
                            checked = config.hapticsEnabled,
                            onCheckedChange = { v -> onUpdateConfig { it.copy(hapticsEnabled = v) } }
                        )
                        PreferenceDivider()
                        PreferenceSwitchRow(
                            title = "Start after reboot",
                            summary = "Keep maintenance and overlay active after restart",
                            icon = Icons.Rounded.PowerSettingsNew,
                            checked = config.startOnBoot,
                            onCheckedChange = { v -> onUpdateConfig { it.copy(startOnBoot = v) } }
                        )
                        PreferenceDivider()
                        PreferenceActionRow(
                            title = "Accessibility overlay",
                            summary = "Required for system-wide camera cutout rendering",
                            icon = Icons.Rounded.AccessibilityNew,
                            trailingText = if (permissions.accessibilityEnabled) "On" else "Off",
                            trailingColor = if (permissions.accessibilityEnabled) EmeraldLive else MaterialTheme.colorScheme.error,
                            testTag = "settings_accessibility_btn",
                            onClick = { context.startActivity(permissionChecker.accessibilitySettingsIntent()) }
                        )
                        PreferenceDivider()
                        PreferenceActionRow(
                            title = "Notification & media access",
                            summary = "Enables WhatsApp/Telegram replies & music sessions",
                            icon = Icons.Rounded.NotificationsActive,
                            trailingText = if (permissions.notificationListenerEnabled) "On" else "Off",
                            trailingColor = if (permissions.notificationListenerEnabled) EmeraldLive else MaterialTheme.colorScheme.error,
                            testTag = "settings_notif_btn",
                            onClick = { context.startActivity(permissionChecker.notificationListenerSettingsIntent()) }
                        )
                        PreferenceDivider()
                        PreferenceActionRow(
                            title = "Battery optimization",
                            summary = "Prevent Android from stopping overlay in background",
                            icon = Icons.Rounded.BatteryChargingFull,
                            trailingText = if (permissions.batteryOptimizationIgnored) "Unrestricted" else "Restricted",
                            trailingColor = if (permissions.batteryOptimizationIgnored) EmeraldLive else MaterialTheme.colorScheme.onSurfaceVariant,
                            testTag = "settings_battery_btn",
                            onClick = { runCatching { context.startActivity(permissionChecker.batteryOptimizationIntent()) } }
                        )
                        PreferenceDivider()
                        PreferenceActionRow(
                            title = "Do Not Disturb access",
                            summary = "Allows switching to total Silent mode",
                            icon = Icons.Rounded.DoNotDisturbOn,
                            trailingText = if (permissions.dndPolicyGranted) "On" else "Off",
                            trailingColor = if (permissions.dndPolicyGranted) EmeraldLive else MaterialTheme.colorScheme.onSurfaceVariant,
                            testTag = "settings_dnd_btn",
                            onClick = { context.startActivity(permissionChecker.dndPolicySettingsIntent()) }
                        )
                        PreferenceDivider()
                        PreferenceActionRow(
                            title = "Permission setup guide",
                            summary = "Re-run onboarding checklist",
                            icon = Icons.Rounded.Security,
                            testTag = "settings_reopen_onboarding",
                            onClick = onOpenOnboarding
                        )
                    }
                }
            }

            // Backup & Reset
            item(key = "backup_group") {
                Column {
                    PreferenceSectionHeader("Backup & Reset")
                    PreferenceGroup {
                        PreferenceActionRow(
                            title = "Export configuration",
                            summary = "Save placement, borders, visualizer & app filters as JSON",
                            icon = Icons.Rounded.Backup,
                            testTag = "settings_export_btn",
                            onClick = { exportLauncher.launch("island_backup.json") }
                        )
                        PreferenceDivider()
                        PreferenceActionRow(
                            title = "Restore from backup",
                            summary = "Import a previously exported Island JSON file",
                            icon = Icons.Rounded.Download,
                            testTag = "settings_import_btn",
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }
                        )
                        PreferenceDivider()
                        PreferenceActionRow(
                            title = "Reset to defaults",
                            summary = "Restore monochrome iOS 27 defaults",
                            icon = Icons.Rounded.Restore,
                            iconTint = MaterialTheme.colorScheme.error,
                            testTag = "settings_reset_btn",
                            onClick = onResetDefaults
                        )
                    }
                }
            }

            // Platform Transparency Footer
            item(key = "platform_notes") {
                Column {
                    PreferenceSectionHeader("Android Platform Notes")
                    PreferenceGroup {
                        Text(
                            text = "• Renders via Android's Accessibility Overlay around the front camera cutout without root.\n" +
                                "• Secure/DRM windows and lockscreens restrict overlays by Android OS policy.\n" +
                                "• Waterdrop or top-edge cameras automatically switch to smooth Attached Top Notch mode.\n" +
                                "• Installed app filters, icons, and quick shortcuts automatically sync whenever apps are installed or uninstalled.",
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}
