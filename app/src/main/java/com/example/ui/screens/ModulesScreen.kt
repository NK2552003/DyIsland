package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.memory.BitmapCacheManager
import com.example.domain.model.IslandConfig
import com.example.domain.model.TrayTool
import com.example.feature.shortcuts.InstalledAppEntry
import com.example.ui.components.AppIconPreview
import com.example.ui.components.PreferenceDivider
import com.example.ui.components.PreferenceGroup
import com.example.ui.components.PreferencePageHeader
import com.example.ui.components.PreferenceSectionHeader
import com.example.ui.components.PreferenceSwitchRow
import kotlinx.collections.immutable.ImmutableList

@Composable
fun ModulesScreen(
    config: IslandConfig,
    installedApps: ImmutableList<InstalledAppEntry>,
    bitmapCache: BitmapCacheManager,
    onUpdateConfig: ((IslandConfig) -> IslandConfig) -> Unit,
    onToggleBlockedApp: (String) -> Unit,
    onToggleShortcutApp: (String) -> Unit,
    onToggleFavoriteTrayTool: (TrayTool) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Modules, 1 = Favorite Tray, 2 = App Filter, 3 = Quick Shortcuts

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
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PreferencePageHeader(
                        title = "Modules",
                        subtitle = "${installedApps.size} installed apps auto-synced"
                    )
                    val trayTools = config.favoriteTrayTools.ifEmpty { IslandConfig.defaultFavoriteTrayTools() }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                label = { Text("Features", maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("tab_live_modules")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                label = { Text("Idle Tray (${trayTools.size}/8)", maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("tab_idle_tray")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                label = { Text("Apps (${installedApps.size})", maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("tab_app_filter")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedTab == 3,
                                onClick = { selectedTab = 3 },
                                label = { Text("Shortcuts (${config.quickShortcutPackages.size}/6)", maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("tab_shortcuts")
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    item(key = "media_comms_group") {
                        Column {
                            PreferenceSectionHeader("Media & Communication")
                            PreferenceGroup {
                                PreferenceSwitchRow(
                                    title = "Music & media",
                                    summary = "Album art, seek bar, equalizer & transport",
                                    icon = Icons.Rounded.MusicNote,
                                    checked = config.musicEnabled,
                                    testTag = "toggle_music",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(musicEnabled = v) } }
                                )
                                PreferenceDivider()
                                PreferenceSwitchRow(
                                    title = "Notifications & direct reply",
                                    summary = "Sneak-peek preview & WhatsApp/Telegram replies",
                                    icon = Icons.Rounded.Notifications,
                                    checked = config.notificationsEnabled,
                                    testTag = "toggle_notifications",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(notificationsEnabled = v) } }
                                )
                                PreferenceDivider()
                                PreferenceSwitchRow(
                                    title = "Calls",
                                    summary = "Caller info, duration, answer & decline",
                                    icon = Icons.Rounded.Call,
                                    checked = config.callsEnabled,
                                    testTag = "toggle_calls",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(callsEnabled = v) } }
                                )
                            }
                        }
                    }

                    item(key = "activities_group") {
                        Column {
                            PreferenceSectionHeader("Live Activities")
                            PreferenceGroup {
                                PreferenceSwitchRow(
                                    title = "Timer & stopwatch",
                                    summary = "Countdown progress ring and lap tracker",
                                    icon = Icons.Rounded.Timer,
                                    checked = config.timerEnabled,
                                    testTag = "toggle_timer",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(timerEnabled = v) } }
                                )
                                PreferenceDivider()
                                PreferenceSwitchRow(
                                    title = "Turn-by-turn navigation",
                                    summary = "Distance & ETA from Maps, Waze, HERE, OsmAnd",
                                    icon = Icons.Rounded.Navigation,
                                    checked = config.navigationEnabled,
                                    testTag = "toggle_navigation",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(navigationEnabled = v) } }
                                )
                                PreferenceDivider()
                                PreferenceSwitchRow(
                                    title = "Download progress",
                                    summary = "Live progress ring for active downloads",
                                    icon = Icons.Rounded.Download,
                                    checked = config.downloadsEnabled,
                                    testTag = "toggle_downloads",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(downloadsEnabled = v) } }
                                )
                            }
                        }
                    }

                    item(key = "device_group") {
                        Column {
                            PreferenceSectionHeader("Hardware & Shortcuts")
                            PreferenceGroup {
                                PreferenceSwitchRow(
                                    title = "Charging & low battery",
                                    summary = "Fast-charge wattage and low battery alert",
                                    icon = Icons.Rounded.BatteryChargingFull,
                                    checked = config.chargingEnabled,
                                    testTag = "toggle_charging",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(chargingEnabled = v) } }
                                )
                                PreferenceDivider()
                                PreferenceSwitchRow(
                                    title = "Bluetooth devices",
                                    summary = "Audio accessory connect & battery level",
                                    icon = Icons.Rounded.Bluetooth,
                                    checked = config.bluetoothEnabled,
                                    testTag = "toggle_bluetooth",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(bluetoothEnabled = v) } }
                                )
                                PreferenceDivider()
                                PreferenceSwitchRow(
                                    title = "Silent & vibrate",
                                    summary = "Pill indicator on ringer mode switch",
                                    icon = Icons.Rounded.Vibration,
                                    checked = config.ringerEnabled,
                                    testTag = "toggle_ringer",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(ringerEnabled = v) } }
                                )
                                PreferenceDivider()
                                PreferenceSwitchRow(
                                    title = "Flashlight",
                                    summary = "Active torch pill with one-tap off",
                                    icon = Icons.Rounded.FlashlightOn,
                                    checked = config.flashlightEnabled,
                                    testTag = "toggle_flashlight",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(flashlightEnabled = v) } }
                                )
                                PreferenceDivider()
                                PreferenceSwitchRow(
                                    title = "Quick actions & shortcuts",
                                    summary = "Long-press hub for tools & favorite apps",
                                    icon = Icons.Rounded.Apps,
                                    checked = config.quickActionsEnabled,
                                    testTag = "toggle_quick_actions",
                                    onCheckedChange = { v -> onUpdateConfig { it.copy(quickActionsEnabled = v) } }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    item(key = "idle_tray_tools_group") {
                        val activeTools = config.favoriteTrayTools.ifEmpty { IslandConfig.defaultFavoriteTrayTools() }
                        val toolSpecs = listOf(
                            Triple(TrayTool.TIMER, "Timer (5m)", "Start live countdown pill" to Icons.Rounded.Timer),
                            Triple(TrayTool.CLOCK, "Live Clock", "Digital clock, seconds & quick Alarms" to Icons.Rounded.Schedule),
                            Triple(TrayTool.STOPWATCH, "Stopwatch", "Start/lap live stopwatch pill" to Icons.Rounded.Alarm),
                            Triple(TrayTool.VOICE_RECORDER, "Voice Recorder", "Record AAC audio with live waveform" to Icons.Rounded.Mic),
                            Triple(TrayTool.SCREEN_RECORD, "Screen Recording", "Capture MP4 screen video to Movies/Island" to Icons.Rounded.RadioButtonChecked),
                            Triple(TrayTool.SCREENSHOT, "Screenshot (Accessibility)", "Instant OS screenshot via Accessibility" to Icons.Rounded.Screenshot),
                            Triple(TrayTool.FLASHLIGHT, "Flashlight", "Toggle camera LED torch" to Icons.Rounded.FlashlightOn),
                            Triple(TrayTool.RINGER, "Ringer Mode", "Cycle Ring, Vibrate & Silent" to Icons.Rounded.Vibration),
                            Triple(TrayTool.LOCK_SCREEN, "Lock Screen (Accessibility)", "Lock display immediately" to Icons.Rounded.Lock),
                            Triple(TrayTool.QUICK_SETTINGS, "Quick Settings (Accessibility)", "Pull down Android Control Center" to Icons.Rounded.Tune),
                            Triple(TrayTool.NOTIFICATIONS_SHADE, "Notification Shade", "Pull down system notification drawer" to Icons.Rounded.Notifications),
                            Triple(TrayTool.POWER_MENU, "Power Menu (Accessibility)", "Open Android power & restart dialog" to Icons.Rounded.PowerSettingsNew)
                        )
                        Column {
                            PreferenceSectionHeader("Favorite Idle Tray Icons (Up to 8)")
                            PreferenceGroup {
                                toolSpecs.forEachIndexed { idx, (tool, title, detail) ->
                                    PreferenceSwitchRow(
                                        title = title,
                                        summary = detail.first,
                                        icon = detail.second,
                                        checked = tool in activeTools,
                                        testTag = "tray_tool_${tool.name.lowercase()}",
                                        onCheckedChange = { onToggleFavoriteTrayTool(tool) }
                                    )
                                    if (idx < toolSpecs.lastIndex) {
                                        PreferenceDivider()
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item(key = "app_filter_group") {
                        Column {
                            PreferenceSectionHeader("Allowed Notification Apps")
                            PreferenceGroup {
                                installedApps.forEachIndexed { idx, app ->
                                    val isAllowed = app.packageName !in config.blockedNotificationPackages
                                    AppPreferenceRow(
                                        app = app,
                                        bitmapCache = bitmapCache,
                                        checked = isAllowed,
                                        onToggle = { onToggleBlockedApp(app.packageName) }
                                    )
                                    if (idx < installedApps.lastIndex) {
                                        PreferenceDivider(insetStart = 66.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item(key = "shortcut_apps_group") {
                        Column {
                            PreferenceSectionHeader("Favorite Tray App Shortcuts (Max 6)")
                            PreferenceGroup {
                                installedApps.forEachIndexed { idx, app ->
                                    val isPinned = app.packageName in config.quickShortcutPackages
                                    AppPreferenceRow(
                                        app = app,
                                        bitmapCache = bitmapCache,
                                        checked = isPinned,
                                        onToggle = { onToggleShortcutApp(app.packageName) }
                                    )
                                    if (idx < installedApps.lastIndex) {
                                        PreferenceDivider(insetStart = 66.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppPreferenceRow(
    app: InstalledAppEntry,
    bitmapCache: BitmapCacheManager,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconPreview(
            packageName = app.packageName,
            appLabel = app.label,
            bitmapCache = bitmapCache,
            size = 36.dp,
            cornerRadius = 10.dp
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = app.packageName,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}
