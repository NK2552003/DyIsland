package com.example.overlay.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.memory.BitmapCacheManager
import com.example.domain.model.CallState
import com.example.domain.model.IslandConfig
import com.example.domain.model.IslandEvent
import com.example.domain.model.RingerStatus
import com.example.overlay.IslandCommand
import com.example.ui.theme.AmberTimer
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.CoralCall
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

@Composable
fun ExpandedEventContent(
    event: IslandEvent,
    activeEvents: kotlinx.collections.immutable.ImmutableList<IslandEvent>,
    config: IslandConfig,
    shouldAnimate: Boolean,
    isInlineReplyActive: Boolean,
    bitmapCache: BitmapCacheManager,
    onCommand: (IslandCommand) -> Unit,
    onSelectEvent: (String) -> Unit,
    onInlineReplyFocusChanged: (Boolean, String?) -> Unit,
    onCollapse: () -> Unit
) {
    val showSwitcher = activeEvents.size > 1 &&
        event !is IslandEvent.QuickActions &&
        !isInlineReplyActive

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center
    ) {
        when (event) {
            is IslandEvent.Music -> ExpandedMusicView(event, config, shouldAnimate, bitmapCache, onCommand)
            is IslandEvent.Notification -> ExpandedNotificationView(
                event = event,
                isInlineReplyActive = isInlineReplyActive,
                bitmapCache = bitmapCache,
                onCommand = onCommand,
                onInlineReplyFocusChanged = onInlineReplyFocusChanged,
                onCollapse = onCollapse
            )
            is IslandEvent.Call -> ExpandedCallView(event, shouldAnimate, onCommand)
            is IslandEvent.VoiceRecording -> ExpandedVoiceRecordingView(event, shouldAnimate, onCommand)
            is IslandEvent.ScreenRecording -> ExpandedScreenRecordingView(event, shouldAnimate, onCommand)
            is IslandEvent.Clock -> ExpandedClockView(event, onCommand, onCollapse)
            is IslandEvent.Timer -> ExpandedTimerView(event, onCommand)
            is IslandEvent.Stopwatch -> ExpandedStopwatchView(event, onCommand)
            is IslandEvent.Navigation -> ExpandedNavigationView(event, onCommand)
            is IslandEvent.Download -> ExpandedDownloadView(event)
            is IslandEvent.Charging -> ExpandedChargingView(event)
            is IslandEvent.Bluetooth -> ExpandedBluetoothView(event)
            is IslandEvent.RingerMode -> ExpandedRingerView(event, onCommand)
            is IslandEvent.Flashlight -> ExpandedFlashlightView(event, onCommand)
            is IslandEvent.QuickActions -> ExpandedQuickActionsView(event, bitmapCache, onCommand, onCollapse)
        }

        if (showSwitcher) {
            ExpandedActivitySwitcherStrip(
                activeEvents = activeEvents,
                selectedId = event.id,
                onSelectEvent = onSelectEvent
            )
        }
    }
}

@Composable
private fun ExpandedActivitySwitcherStrip(
    activeEvents: kotlinx.collections.immutable.ImmutableList<IslandEvent>,
    selectedId: String,
    onSelectEvent: (String) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .testTag("expanded_activity_switcher"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(activeEvents, key = { it.id }) { item ->
            val selected = item.id == selectedId
            val (icon, label, tint) = when (item) {
                is IslandEvent.Music -> Triple(Icons.Rounded.PlayArrow, item.title.take(10), Color.White)
                is IslandEvent.Timer -> Triple(Icons.Rounded.Timer, formatDurationMmSs(item.remainingMs), AmberTimer)
                is IslandEvent.Stopwatch -> Triple(Icons.Rounded.Alarm, formatDurationMmSs(item.elapsedMs), ElectricCyan)
                is IslandEvent.VoiceRecording -> Triple(Icons.Rounded.Mic, formatDurationMmSs(item.elapsedMs), CoralCall)
                is IslandEvent.ScreenRecording -> Triple(Icons.Rounded.RadioButtonChecked, formatDurationMmSs(item.elapsedMs), CoralCall)
                is IslandEvent.Call -> Triple(Icons.Rounded.Call, item.callerName.take(10), EmeraldLive)
                is IslandEvent.Navigation -> Triple(Icons.Rounded.Navigation, item.distanceText.ifBlank { "Nav" }.take(10), EmeraldLive)
                is IslandEvent.Download -> Triple(Icons.Rounded.Download, "${(item.fraction * 100).toInt()}%", ElectricCyan)
                is IslandEvent.Notification -> Triple(Icons.Rounded.Notifications, item.appName.take(10), Color.White)
                is IslandEvent.Clock -> Triple(Icons.Rounded.Schedule, item.timeText, Color.White)
                is IslandEvent.Charging -> Triple(Icons.Rounded.BatteryChargingFull, "${item.levelPercent}%", EmeraldLive)
                is IslandEvent.Bluetooth -> Triple(Icons.Rounded.BluetoothConnected, item.deviceName.take(10), ElectricCyan)
                is IslandEvent.Flashlight -> Triple(Icons.Rounded.FlashlightOn, "Torch", AmberTimer)
                is IslandEvent.RingerMode -> Triple(Icons.Rounded.NotificationsOff, item.status.name.lowercase(), CoralCall)
                is IslandEvent.QuickActions -> Triple(Icons.Rounded.Apps, "Tray", Color.White)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(
                        if (selected) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.07f)
                    )
                    .clickable { onSelectEvent(item.id) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("switcher_chip_${item.id}")
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) tint else Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = label,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                    fontFamily = BodyFontFamily,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExpandedMusicView(
    event: IslandEvent.Music,
    config: IslandConfig,
    shouldAnimate: Boolean,
    bitmapCache: BitmapCacheManager,
    onCommand: (IslandCommand) -> Unit
) {
    val accent = if (config.adaptiveAlbumColor) Color(event.accentArgb) else Color(config.accentColorArgb)
    val visualizerStyle = if (config.showEqualizer) config.visualizerStyle else com.example.domain.model.MusicVisualizerStyle.OFF
    var draggingProgress by remember(event.id, event.title) { mutableFloatStateOf(event.progressFraction) }
    var isDragging by remember(event.id, event.title) { mutableStateOf(false) }

    LaunchedEffect(event.positionMs, event.durationMs, isDragging) {
        if (!isDragging) {
            draggingProgress = event.progressFraction
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("expanded_music_card"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = !event.packageName.isNullOrBlank()) {
                    event.packageName?.let { onCommand(IslandCommand.LaunchPackage(it)) }
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            CachedBitmapThumb(
                cacheKey = event.artCacheKey,
                bitmapCache = bitmapCache,
                contentDescription = stringResource(R.string.cd_album_art),
                fallbackTint = accent,
                cornerRadius = 12.dp,
                size = 48.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.title,
                    color = Color.White,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = event.artist.ifBlank { event.album },
                    color = Color.White.copy(alpha = 0.66f),
                    fontFamily = BodyFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (visualizerStyle != com.example.domain.model.MusicVisualizerStyle.OFF) {
                Spacer(Modifier.width(10.dp))
                LiveEqualizerBars(
                    isPlaying = event.isPlaying,
                    shouldAnimate = shouldAnimate,
                    color = accent,
                    style = visualizerStyle,
                    barCount = 7,
                    modifier = Modifier.size(width = 32.dp, height = 22.dp)
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Slider(
                value = draggingProgress,
                onValueChange = {
                    isDragging = true
                    draggingProgress = it
                },
                onValueChangeFinished = {
                    isDragging = false
                    if (event.canSeek && event.durationMs > 0L) {
                        onCommand(IslandCommand.MediaSeekTo((draggingProgress * event.durationMs).toLong()))
                    }
                },
                enabled = event.canSeek && event.durationMs > 0L,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = accent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .testTag("music_seek_slider")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val displayPos = if (isDragging) (draggingProgress * event.durationMs).toLong() else event.positionMs
                Text(
                    text = formatDurationMmSs(displayPos),
                    color = Color.White.copy(alpha = 0.56f),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.5.sp,
                    softWrap = false
                )
                Text(
                    text = formatDurationMmSs(event.durationMs),
                    color = Color.White.copy(alpha = 0.56f),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.5.sp,
                    softWrap = false
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onCommand(IslandCommand.MediaPrevious) },
                enabled = event.canSkipPrevious,
                modifier = Modifier.testTag("music_prev_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(R.string.cd_previous_track),
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            IconButton(
                onClick = { onCommand(IslandCommand.MediaPlayPause) },
                modifier = Modifier.testTag("music_play_pause_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.24f))
                ) {
                    Icon(
                        imageVector = if (event.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_pause),
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
            IconButton(
                onClick = { onCommand(IslandCommand.MediaNext) },
                enabled = event.canSkipNext,
                modifier = Modifier.testTag("music_next_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.cd_next_track),
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun ExpandedNotificationView(
    event: IslandEvent.Notification,
    isInlineReplyActive: Boolean,
    bitmapCache: BitmapCacheManager,
    onCommand: (IslandCommand) -> Unit,
    onInlineReplyFocusChanged: (Boolean, String?) -> Unit,
    onCollapse: () -> Unit
) {
    var replyText by remember(event.id) { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isInlineReplyActive) {
        if (isInlineReplyActive) {
            delay(80L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .testTag("expanded_notification_card"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NotificationAvatarWithBadge(
                avatarCacheKey = event.avatarCacheKey,
                appIconCacheKey = event.iconCacheKey,
                accent = Color(event.accentArgb),
                bitmapCache = bitmapCache,
                size = 34.dp
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.appName,
                    color = Color.White.copy(alpha = 0.54f),
                    fontFamily = BodyFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = event.title,
                    color = Color.White,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = {
                    onInlineReplyFocusChanged(false, null)
                    onCommand(IslandCommand.DismissNotification(event.notificationKey, event.id))
                },
                modifier = Modifier.testTag("notif_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_dismiss_activity),
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (event.body.isNotBlank()) {
            Text(
                text = event.body,
                color = Color.White.copy(alpha = 0.86f),
                fontFamily = BodyFontFamily,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                maxLines = if (isInlineReplyActive) 2 else 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isInlineReplyActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.11f))
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontFamily = BodyFontFamily,
                        fontSize = 13.sp
                    ),
                    cursorBrush = SolidColor(ElectricCyan),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (replyText.isNotBlank()) {
                                onCommand(IslandCommand.SendInlineReply(event.notificationKey, replyText.trim()))
                                replyText = ""
                                onInlineReplyFocusChanged(false, null)
                                onCollapse()
                            }
                        }
                    ),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.padding(vertical = 8.dp)) {
                            if (replyText.isEmpty()) {
                                Text(
                                    text = "Reply via ${event.appName}…",
                                    color = Color.White.copy(alpha = 0.45f),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("inline_reply_input")
                )
                IconButton(
                    onClick = { onInlineReplyFocusChanged(false, null) },
                    modifier = Modifier.testTag("inline_reply_cancel")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_reply),
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        if (replyText.isNotBlank()) {
                            onCommand(IslandCommand.SendInlineReply(event.notificationKey, replyText.trim()))
                            replyText = ""
                            onInlineReplyFocusChanged(false, null)
                            onCollapse()
                        }
                    },
                    modifier = Modifier.testTag("inline_reply_send")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_reply),
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (event.supportsInlineReply) {
                    item(key = "reply_chip") {
                        PillActionChip(
                            label = "Reply",
                            accent = ElectricCyan,
                            testTag = "notif_reply_chip",
                            onClick = { onInlineReplyFocusChanged(true, event.id) }
                        )
                    }
                }
                items(event.actions.filterNot { it.hasRemoteInput }, key = { it.id }) { action ->
                    PillActionChip(
                        label = action.title,
                        accent = Color.White,
                        testTag = "notif_action_${action.id}",
                        onClick = {
                            onCommand(IslandCommand.TriggerNotificationAction(event.notificationKey, action.id))
                        }
                    )
                }
                item(key = "open_chip") {
                    PillActionChip(
                        label = "Open",
                        accent = Color.White.copy(alpha = 0.85f),
                        testTag = "notif_open_chip",
                        onClick = {
                            onCommand(IslandCommand.OpenNotification(event.notificationKey, event.packageName))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedCallView(
    event: IslandEvent.Call,
    shouldAnimate: Boolean,
    onCommand: (IslandCommand) -> Unit
) {
    var elapsedSec by remember(event.id, event.startedAtElapsedMs) { mutableLongStateOf(0L) }
    LaunchedEffect(event.state, event.startedAtElapsedMs, shouldAnimate) {
        if (event.state == CallState.ACTIVE && shouldAnimate) {
            while (true) {
                val base = if (event.startedAtElapsedMs > 0L) event.startedAtElapsedMs else System.currentTimeMillis()
                elapsedSec = ((System.currentTimeMillis() - base) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .testTag("expanded_call_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
            LivePulseBadge(shouldAnimate = shouldAnimate, modifier = Modifier.size(40.dp))
            Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.callerName,
                color = Color.White,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when (event.state) {
                    CallState.RINGING -> "Incoming • ${event.callerNumber}".trimEnd(' ', '•')
                    CallState.ACTIVE -> "On call • ${formatDurationMmSs(elapsedSec * 1000L)}"
                    CallState.DIALING -> "Dialing…"
                    CallState.ENDED -> "Ended"
                },
                color = EmeraldLive,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = { onCommand(IslandCommand.DeclineCall) },
            modifier = Modifier.testTag("call_decline_button")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CoralCall)
            ) {
                Icon(Icons.Rounded.CallEnd, contentDescription = stringResource(R.string.cd_decline_call), tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        if (event.state == CallState.RINGING && event.canAnswer) {
            IconButton(
                onClick = { onCommand(IslandCommand.AnswerCall) },
                modifier = Modifier.testTag("call_answer_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(EmeraldLive)
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = stringResource(R.string.cd_answer_call), tint = Color.Black, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ExpandedTimerView(
    event: IslandEvent.Timer,
    onCommand: (IslandCommand) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .testTag("expanded_timer_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
            ProgressRingIndicator(progress = event.progress, color = AmberTimer, strokeWidth = 3.dp, modifier = Modifier.size(38.dp))
            Icon(Icons.Rounded.Timer, contentDescription = null, tint = AmberTimer, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.label,
                color = Color.White.copy(alpha = 0.68f),
                fontFamily = BodyFontFamily,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatDurationMmSs(event.remainingMs),
                color = AmberTimer,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                softWrap = false
            )
        }
        IconButton(
            onClick = { onCommand(IslandCommand.TimerTogglePlayPause) },
            modifier = Modifier.testTag("timer_toggle_button")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(AmberTimer.copy(alpha = 0.22f))
            ) {
                Icon(
                    imageVector = if (event.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.cd_timer_play_pause),
                    tint = AmberTimer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        IconButton(
            onClick = { onCommand(IslandCommand.TimerReset) },
            modifier = Modifier.testTag("timer_reset_button")
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.cd_timer_reset), tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun ExpandedStopwatchView(
    event: IslandEvent.Stopwatch,
    onCommand: (IslandCommand) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .testTag("expanded_stopwatch_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Stopwatch • ${event.lapCount} laps",
                color = Color.White.copy(alpha = 0.66f),
                fontSize = 11.sp,
                maxLines = 1
            )
            Text(
                text = formatDurationMmSs(event.elapsedMs),
                color = ElectricCyan,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                softWrap = false
            )
        }
        IconButton(onClick = { onCommand(IslandCommand.StopwatchLap) }, modifier = Modifier.testTag("stopwatch_lap_button")) {
            Icon(Icons.Rounded.Flag, contentDescription = "Lap", tint = Color.White, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = { onCommand(IslandCommand.StopwatchToggle) }, modifier = Modifier.testTag("stopwatch_toggle_button")) {
            Icon(
                imageVector = if (event.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = "Start or pause stopwatch",
                tint = ElectricCyan,
                modifier = Modifier.size(22.dp)
            )
        }
        IconButton(onClick = { onCommand(IslandCommand.StopwatchReset) }, modifier = Modifier.testTag("stopwatch_reset_button")) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Reset stopwatch", tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun ExpandedNavigationView(
    event: IslandEvent.Navigation,
    onCommand: (IslandCommand) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(EmeraldLive.copy(alpha = 0.18f))
        ) {
            Icon(Icons.Rounded.Navigation, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.distanceText.ifBlank { event.appName },
                color = EmeraldLive,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 1
            )
            Text(
                text = event.instruction,
                color = Color.White,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (event.etaText.isNotBlank()) {
                Text(text = event.etaText, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, maxLines = 1)
            }
        }
        event.packageName?.let { pkg ->
            Spacer(Modifier.width(8.dp))
            PillActionChip(label = "Open", accent = EmeraldLive, testTag = "nav_open_btn") {
                onCommand(IslandCommand.LaunchPackage(pkg))
            }
        }
    }
}

@Composable
private fun ExpandedDownloadView(event: IslandEvent.Download) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Download, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = event.title,
                color = Color.White,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (event.indeterminate) "…" else "${(event.fraction * 100).toInt()}%",
                color = ElectricCyan,
                fontFamily = MonoFontFamily,
                fontSize = 12.sp,
                softWrap = false
            )
        }
        if (event.indeterminate) {
            LinearProgressIndicator(
                color = ElectricCyan,
                trackColor = Color.White.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
            )
        } else {
            LinearProgressIndicator(
                progress = { event.fraction },
                color = ElectricCyan,
                trackColor = Color.White.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
            )
        }
        if (event.statusText.isNotBlank()) {
            Text(text = event.statusText, color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ExpandedChargingView(event: IslandEvent.Charging) {
    val accent = if (event.isLowBattery) CoralCall else EmeraldLive
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp)) {
            ProgressRingIndicator(progress = event.levelPercent / 100f, color = accent, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
            Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    event.isLowBattery -> "Low Battery"
                    event.isFastCharging -> "Fast Charging"
                    event.isCharging -> "Charging"
                    else -> "Battery"
                },
                color = Color.White,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1
            )
            if (event.powerWattsEstimate.isNotBlank()) {
                Text(text = event.powerWattsEstimate, color = Color.White.copy(alpha = 0.64f), fontSize = 11.sp, maxLines = 1)
            }
        }
        Text(
            text = "${event.levelPercent}%",
            color = accent,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            softWrap = false
        )
    }
}

@Composable
private fun ExpandedBluetoothView(event: IslandEvent.Bluetooth) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(38.dp).clip(CircleShape).background(ElectricCyan.copy(alpha = 0.18f))
        ) {
            Icon(Icons.Rounded.BluetoothConnected, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.deviceName,
                color = Color.White,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (event.isConnected) "Connected" else "Disconnected",
                color = ElectricCyan,
                fontSize = 11.sp,
                maxLines = 1
            )
        }
        event.batteryPercent?.let { pct ->
            Text(
                text = "$pct%",
                color = EmeraldLive,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ExpandedRingerView(
    event: IslandEvent.RingerMode,
    onCommand: (IslandCommand) -> Unit
) {
    val (icon, label, tint) = when (event.status) {
        RingerStatus.SILENT -> Triple(Icons.Rounded.NotificationsOff, "Silent", CoralCall)
        RingerStatus.VIBRATE -> Triple(Icons.Rounded.Vibration, "Vibrate", AmberTimer)
        RingerStatus.NORMAL -> Triple(Icons.Rounded.NotificationsActive, "Ring On", EmeraldLive)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            color = Color.White,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        PillActionChip(label = "Cycle", accent = tint, testTag = "ringer_cycle_btn") {
            onCommand(IslandCommand.CycleRingerMode)
        }
    }
}

@Composable
private fun ExpandedFlashlightView(
    event: IslandEvent.Flashlight,
    onCommand: (IslandCommand) -> Unit
) {
    val tint = if (event.isOn) AmberTimer else Color.White.copy(alpha = 0.6f)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (event.isOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = if (event.isOn) "Flashlight On" else "Flashlight Off",
            color = Color.White,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        PillActionChip(
            label = if (event.isOn) "Off" else "On",
            accent = AmberTimer,
            testTag = "flashlight_toggle_btn"
        ) {
            onCommand(IslandCommand.ToggleFlashlight)
        }
    }
}

@Composable
private fun ExpandedVoiceRecordingView(
    event: IslandEvent.VoiceRecording,
    shouldAnimate: Boolean,
    onCommand: (IslandCommand) -> Unit
) {
    val activeTint = if (event.isPaused) AmberTimer else CoralCall
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .testTag("expanded_voice_recording_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(activeTint.copy(alpha = 0.20f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "Voice Recording",
                    tint = activeTint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiveRecordingPulseIndicator(
                        isActive = !event.isPaused,
                        shouldAnimate = shouldAnimate,
                        color = activeTint,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = if (event.isPaused) "Recording Paused" else "Voice Recorder",
                        color = Color.White.copy(alpha = 0.74f),
                        fontFamily = BodyFontFamily,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatDurationMmSs(event.elapsedMs),
                    color = activeTint,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    softWrap = false
                )
            }
            IconButton(
                onClick = { onCommand(IslandCommand.VoiceRecordPauseResume) },
                modifier = Modifier.testTag("voice_rec_pause_btn")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = if (event.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (event.isPaused) "Resume recording" else "Pause recording",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            IconButton(
                onClick = { onCommand(IslandCommand.VoiceRecordStop) },
                modifier = Modifier.testTag("voice_rec_stop_btn")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(CoralCall)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "Stop and save recording",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
        RealTimeVoiceWaveform(
            levels = event.waveformLevels,
            currentAmplitude = event.amplitudeNormalized,
            isActive = !event.isPaused,
            shouldAnimate = shouldAnimate,
            color = activeTint,
            barCount = 20,
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .testTag("voice_rec_live_waveform")
        )
    }
}

@Composable
private fun ExpandedScreenRecordingView(
    event: IslandEvent.ScreenRecording,
    shouldAnimate: Boolean,
    onCommand: (IslandCommand) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .testTag("expanded_screen_recording_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(CoralCall.copy(alpha = 0.18f))
        ) {
            LiveRecordingPulseIndicator(
                isActive = event.isRecording,
                shouldAnimate = shouldAnimate,
                color = CoralCall,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Screen Recording • MP4",
                color = Color.White.copy(alpha = 0.72f),
                fontFamily = BodyFontFamily,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatDurationMmSs(event.elapsedMs),
                color = CoralCall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                softWrap = false
            )
        }
        IconButton(
            onClick = { onCommand(IslandCommand.ScreenRecordStop) },
            modifier = Modifier.testTag("screen_rec_stop_btn")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(CoralCall)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = "Stop screen recording",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ExpandedClockView(
    event: IslandEvent.Clock,
    onCommand: (IslandCommand) -> Unit,
    onCollapse: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .testTag("expanded_clock_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = "Live Clock",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.dateText,
                color = Color.White.copy(alpha = 0.68f),
                fontFamily = BodyFontFamily,
                fontSize = 11.5.sp,
                maxLines = 1
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = event.timeText,
                    color = Color.White,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                    softWrap = false
                )
                Text(
                    text = ":${event.secondsText}",
                    color = Color.White.copy(alpha = 0.56f),
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    softWrap = false,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
        PillActionChip(label = "Alarms", accent = Color.White, testTag = "clock_alarms_btn") {
            onCommand(IslandCommand.OpenSystemAlarms)
        }
    }
}

@Composable
private fun ExpandedQuickActionsView(
    event: IslandEvent.QuickActions,
    bitmapCache: BitmapCacheManager,
    onCommand: (IslandCommand) -> Unit,
    onCollapse: () -> Unit
) {
    val tools = event.favoriteTools.ifEmpty {
        com.example.domain.model.IslandConfig.defaultFavoriteTrayTools()
    }
    val rows = remember(tools) { tools.chunked(4) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("expanded_quick_actions"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { rowTools ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                rowTools.forEach { tool ->
                    TrayToolTile(
                        tool = tool,
                        event = event,
                        onCommand = onCommand,
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(4 - rowTools.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        if (event.shortcuts.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(event.shortcuts, key = { it.packageName }) { shortcut ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.09f))
                            .clickable {
                                onCommand(IslandCommand.LaunchPackage(shortcut.packageName))
                                onCollapse()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("qa_shortcut_${shortcut.packageName}")
                    ) {
                        CachedBitmapThumb(
                            cacheKey = shortcut.iconCacheKey,
                            bitmapCache = bitmapCache,
                            contentDescription = shortcut.label,
                            fallbackIcon = Icons.Rounded.Apps,
                            cornerRadius = 7.dp,
                            size = 20.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = shortcut.label,
                            color = Color.White,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrayToolTile(
    tool: com.example.domain.model.TrayTool,
    event: IslandEvent.QuickActions,
    onCommand: (IslandCommand) -> Unit,
    modifier: Modifier = Modifier
) {
    when (tool) {
        com.example.domain.model.TrayTool.TIMER -> QuickTile(
            icon = Icons.Rounded.Timer,
            label = "Timer",
            active = false,
            activeColor = AmberTimer,
            testTag = "qa_timer",
            modifier = modifier
        ) { onCommand(IslandCommand.TimerStartPreset(5 * 60_000L, "5m Timer")) }

        com.example.domain.model.TrayTool.CLOCK -> QuickTile(
            icon = Icons.Rounded.Schedule,
            label = "Clock",
            active = false,
            activeColor = Color.White,
            testTag = "qa_clock",
            modifier = modifier
        ) { onCommand(IslandCommand.ToggleClockPill) }

        com.example.domain.model.TrayTool.STOPWATCH -> QuickTile(
            icon = Icons.Rounded.Alarm,
            label = "Watch",
            active = false,
            activeColor = ElectricCyan,
            testTag = "qa_stopwatch",
            modifier = modifier
        ) { onCommand(IslandCommand.StopwatchToggle) }

        com.example.domain.model.TrayTool.VOICE_RECORDER -> QuickTile(
            icon = Icons.Rounded.Mic,
            label = if (event.isVoiceRecording) "Stop Rec" else "Record",
            active = event.isVoiceRecording,
            activeColor = CoralCall,
            testTag = "qa_voice_recorder",
            modifier = modifier
        ) { onCommand(IslandCommand.VoiceRecordToggle) }

        com.example.domain.model.TrayTool.SCREEN_RECORD -> QuickTile(
            icon = Icons.Rounded.RadioButtonChecked,
            label = if (event.isScreenRecording) "Stop Vid" else "Screen",
            active = event.isScreenRecording,
            activeColor = CoralCall,
            testTag = "qa_screen_record",
            modifier = modifier
        ) { onCommand(IslandCommand.ScreenRecordToggle) }

        com.example.domain.model.TrayTool.SCREENSHOT -> QuickTile(
            icon = Icons.Rounded.Screenshot,
            label = "Shot",
            active = false,
            activeColor = Color.White,
            testTag = "qa_screenshot",
            modifier = modifier
        ) { onCommand(IslandCommand.AccessibilityScreenshot) }

        com.example.domain.model.TrayTool.FLASHLIGHT -> QuickTile(
            icon = if (event.isFlashlightOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
            label = "Torch",
            active = event.isFlashlightOn,
            activeColor = AmberTimer,
            testTag = "qa_flashlight",
            modifier = modifier
        ) { onCommand(IslandCommand.ToggleFlashlight) }

        com.example.domain.model.TrayTool.RINGER -> QuickTile(
            icon = when (event.ringerStatus) {
                RingerStatus.SILENT -> Icons.Rounded.NotificationsOff
                RingerStatus.VIBRATE -> Icons.Rounded.Vibration
                RingerStatus.NORMAL -> Icons.Rounded.NotificationsActive
            },
            label = event.ringerStatus.name.lowercase().replaceFirstChar { it.uppercase() },
            active = event.ringerStatus != RingerStatus.NORMAL,
            activeColor = CoralCall,
            testTag = "qa_ringer",
            modifier = modifier
        ) { onCommand(IslandCommand.CycleRingerMode) }

        com.example.domain.model.TrayTool.LOCK_SCREEN -> QuickTile(
            icon = Icons.Rounded.Lock,
            label = "Lock",
            active = false,
            activeColor = Color.White,
            testTag = "qa_lock_screen",
            modifier = modifier
        ) { onCommand(IslandCommand.AccessibilityLockScreen) }

        com.example.domain.model.TrayTool.QUICK_SETTINGS -> QuickTile(
            icon = Icons.Rounded.Tune,
            label = "Control",
            active = false,
            activeColor = Color.White,
            testTag = "qa_quick_settings",
            modifier = modifier
        ) { onCommand(IslandCommand.AccessibilityQuickSettings) }

        com.example.domain.model.TrayTool.NOTIFICATIONS_SHADE -> QuickTile(
            icon = Icons.Rounded.Notifications,
            label = "Shade",
            active = false,
            activeColor = Color.White,
            testTag = "qa_notifications_shade",
            modifier = modifier
        ) { onCommand(IslandCommand.AccessibilityNotificationsShade) }

        com.example.domain.model.TrayTool.POWER_MENU -> QuickTile(
            icon = Icons.Rounded.PowerSettingsNew,
            label = "Power",
            active = false,
            activeColor = CoralCall,
            testTag = "qa_power_menu",
            modifier = modifier
        ) { onCommand(IslandCommand.AccessibilityPowerDialog) }
    }
}

@Composable
private fun QuickTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .padding(horizontal = 3.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) activeColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) activeColor else Color.White,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = if (active) activeColor else Color.White.copy(alpha = 0.82f),
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PillActionChip(
    label: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = accent.copy(alpha = 0.16f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Text(
            text = label,
            color = accent,
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
