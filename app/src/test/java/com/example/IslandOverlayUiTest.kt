package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.haptics.IslandHaptics
import com.example.core.memory.BitmapCacheManager
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandMode
import com.example.domain.model.IslandUiState
import com.example.overlay.IslandCommand
import com.example.overlay.ui.IslandOverlayRoot
import com.example.ui.theme.IslandTheme
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IslandOverlayUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `expanded music pill dispatches play pause and next commands`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val haptics = IslandHaptics(context)
        val cache = BitmapCacheManager()
        val onCommand: (IslandCommand) -> Unit = mockk(relaxed = true)

        val music = IslandEvent.Music(
            title = "Midnight City",
            artist = "M83",
            isPlaying = true,
            positionMs = 45_000L,
            durationMs = 240_000L
        )
        val uiState = IslandUiState(
            mode = IslandMode.Expanded,
            primaryEvent = music,
            activeEvents = persistentListOf(music)
        )

        composeRule.setContent {
            IslandTheme {
                IslandOverlayRoot(
                    state = uiState,
                    bitmapCache = cache,
                    haptics = haptics,
                    onGesture = {},
                    onCommand = onCommand,
                    onInlineReplyFocusChanged = { _, _ -> },
                    onSelectEvent = {},
                    onCollapse = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("expanded_music_card").assertIsDisplayed()
        composeRule.onNodeWithTag("music_play_pause_button").performClick()
        composeRule.onNodeWithTag("music_next_button").performClick()

        verify { onCommand(IslandCommand.MediaPlayPause) }
        verify { onCommand(IslandCommand.MediaNext) }
    }

    @Test
    fun `sneak peek notification displays title description and triggers direct reply`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val haptics = IslandHaptics(context)
        val cache = BitmapCacheManager()
        val onReplyFocus: (Boolean, String?) -> Unit = mockk(relaxed = true)

        val notif = IslandEvent.Notification(
            id = "wa_msg",
            notificationKey = "wa_key",
            appName = "WhatsApp",
            title = "Elena",
            body = "See you in 10 minutes!",
            supportsInlineReply = true,
            packageName = "com.whatsapp"
        )
        val uiState = IslandUiState(
            mode = IslandMode.Compact,
            primaryEvent = notif,
            activeEvents = persistentListOf(notif)
        )

        composeRule.setContent {
            IslandTheme {
                IslandOverlayRoot(
                    state = uiState,
                    bitmapCache = cache,
                    haptics = haptics,
                    onGesture = {},
                    onCommand = {},
                    onInlineReplyFocusChanged = onReplyFocus,
                    onSelectEvent = {},
                    onCollapse = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Elena").assertIsDisplayed()
        composeRule.onNodeWithText("See you in 10 minutes!").assertIsDisplayed()
        composeRule.onNodeWithTag("sneak_peek_reply_btn").assertIsDisplayed().performClick()

        verify { onReplyFocus(true, "wa_msg") }
    }

    @Test
    fun `split mode displays secondary bubble and selects secondary event on tap`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val haptics = IslandHaptics(context)
        val cache = BitmapCacheManager()
        val onSelect: (String) -> Unit = mockk(relaxed = true)

        val timer = IslandEvent.Timer(
            id = "timer_1",
            label = "Brew",
            totalDurationMs = 180_000L,
            remainingMs = 90_000L,
            isRunning = true
        )
        val music = IslandEvent.Music(
            id = "music_1",
            title = "Resonance",
            artist = "Home",
            isPlaying = true,
            positionMs = 10_000L,
            durationMs = 210_000L
        )
        val uiState = IslandUiState(
            mode = IslandMode.Split,
            primaryEvent = timer,
            secondaryEvent = music,
            activeEvents = persistentListOf(timer, music)
        )

        composeRule.setContent {
            IslandTheme {
                IslandOverlayRoot(
                    state = uiState,
                    bitmapCache = cache,
                    haptics = haptics,
                    onGesture = {},
                    onCommand = {},
                    onInlineReplyFocusChanged = { _, _ -> },
                    onSelectEvent = onSelect,
                    onCollapse = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("island_primary_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("island_split_bubble").assertIsDisplayed().performClick()

        verify { onSelect("music_1") }
    }

    @Test
    fun `favorite dock tray renders custom tools and dispatches clock recorder and accessibility commands`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val haptics = IslandHaptics(context)
        val cache = BitmapCacheManager()
        val onCommand: (IslandCommand) -> Unit = mockk(relaxed = true)

        val tray = IslandEvent.QuickActions(
            id = "quick_actions",
            isFlashlightOn = false,
            ringerStatus = com.example.domain.model.RingerStatus.NORMAL,
            isVoiceRecording = false,
            isScreenRecording = false,
            favoriteTools = persistentListOf(
                com.example.domain.model.TrayTool.TIMER,
                com.example.domain.model.TrayTool.CLOCK,
                com.example.domain.model.TrayTool.VOICE_RECORDER,
                com.example.domain.model.TrayTool.SCREEN_RECORD,
                com.example.domain.model.TrayTool.SCREENSHOT,
                com.example.domain.model.TrayTool.LOCK_SCREEN
            )
        )
        val uiState = IslandUiState(
            mode = IslandMode.Expanded,
            primaryEvent = tray,
            activeEvents = persistentListOf(tray)
        )

        composeRule.setContent {
            IslandTheme {
                IslandOverlayRoot(
                    state = uiState,
                    bitmapCache = cache,
                    haptics = haptics,
                    onGesture = {},
                    onCommand = onCommand,
                    onInlineReplyFocusChanged = { _, _ -> },
                    onSelectEvent = {},
                    onCollapse = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("expanded_quick_actions").assertIsDisplayed()
        composeRule.onNodeWithTag("qa_clock").performClick()
        composeRule.onNodeWithTag("qa_voice_recorder").performClick()
        composeRule.onNodeWithTag("qa_screen_record").performClick()
        composeRule.onNodeWithTag("qa_screenshot").performClick()
        composeRule.onNodeWithTag("qa_lock_screen").performClick()

        verify { onCommand(IslandCommand.ToggleClockPill) }
        verify { onCommand(IslandCommand.VoiceRecordToggle) }
        verify { onCommand(IslandCommand.ScreenRecordToggle) }
        verify { onCommand(IslandCommand.AccessibilityScreenshot) }
        verify { onCommand(IslandCommand.AccessibilityLockScreen) }
    }

    @Test
    fun `split mode renders multiple floating bubbles for 3 concurrent activities and dispatches selection`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val haptics = IslandHaptics(context)
        val cache = BitmapCacheManager()
        val onSelect: (String) -> Unit = mockk(relaxed = true)

        val voice = IslandEvent.VoiceRecording(
            id = "voice_1",
            elapsedMs = 15_000L,
            isRecording = true,
            amplitudeNormalized = 0.72f,
            waveformLevels = persistentListOf(0.2f, 0.5f, 0.8f, 0.6f, 0.4f, 0.9f)
        )
        val timer = IslandEvent.Timer(
            id = "timer_1",
            label = "Brew",
            totalDurationMs = 180_000L,
            remainingMs = 90_000L,
            isRunning = true
        )
        val music = IslandEvent.Music(
            id = "music_1",
            title = "Resonance",
            artist = "Home",
            isPlaying = true,
            positionMs = 10_000L,
            durationMs = 210_000L
        )
        val uiState = IslandUiState(
            mode = IslandMode.Split,
            primaryEvent = voice,
            secondaryEvent = timer,
            activeEvents = persistentListOf(voice, timer, music)
        )

        composeRule.setContent {
            IslandTheme {
                IslandOverlayRoot(
                    state = uiState,
                    bitmapCache = cache,
                    haptics = haptics,
                    onGesture = {},
                    onCommand = {},
                    onInlineReplyFocusChanged = { _, _ -> },
                    onSelectEvent = onSelect,
                    onCollapse = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("island_primary_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("island_split_bubble").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("island_split_bubble_tertiary").assertIsDisplayed().performClick()

        verify { onSelect("timer_1") }
        verify { onSelect("music_1") }
    }

    @Test
    fun `expanded voice recording displays real-time waveform and multi-activity switcher strip`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val haptics = IslandHaptics(context)
        val cache = BitmapCacheManager()
        val onSelect: (String) -> Unit = mockk(relaxed = true)

        val voice = IslandEvent.VoiceRecording(
            id = "voice_1",
            elapsedMs = 22_000L,
            isRecording = true,
            isPaused = false,
            amplitudeNormalized = 0.85f,
            waveformLevels = persistentListOf(0.3f, 0.6f, 0.9f, 0.5f, 0.7f, 0.8f)
        )
        val timer = IslandEvent.Timer(
            id = "timer_1",
            label = "Tea",
            totalDurationMs = 120_000L,
            remainingMs = 45_000L,
            isRunning = true
        )
        val uiState = IslandUiState(
            mode = IslandMode.Expanded,
            primaryEvent = voice,
            secondaryEvent = timer,
            activeEvents = persistentListOf(voice, timer)
        )

        composeRule.setContent {
            IslandTheme {
                IslandOverlayRoot(
                    state = uiState,
                    bitmapCache = cache,
                    haptics = haptics,
                    onGesture = {},
                    onCommand = {},
                    onInlineReplyFocusChanged = { _, _ -> },
                    onSelectEvent = onSelect,
                    onCollapse = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("expanded_voice_recording_card").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_rec_live_waveform").assertIsDisplayed()
        composeRule.onNodeWithTag("expanded_activity_switcher").assertIsDisplayed()
        composeRule.onNodeWithTag("switcher_chip_timer_1").performClick()

        verify { onSelect("timer_1") }
    }
}


