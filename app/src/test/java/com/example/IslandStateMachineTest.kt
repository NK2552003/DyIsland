package com.example

import app.cash.turbine.test
import com.example.domain.model.CallState
import com.example.domain.model.CameraPlacementMode
import com.example.domain.model.CutoutGeometry
import com.example.domain.model.IdlePillStyle
import com.example.domain.model.IslandConfig
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandMode
import com.example.domain.model.IslandUiState
import com.example.domain.model.RingerStatus
import com.example.domain.statemachine.IslandStateMachine
import com.example.overlay.ui.IslandSizing
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IslandStateMachineTest {

    @Test
    fun `enforces strict priority queue call over timer over navigation over music over charging over notification`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val sm = IslandStateMachine().apply { setDispatcherForTest(dispatcher) }

        val notif = IslandEvent.Notification(
            id = "n1",
            notificationKey = "k1",
            appName = "WhatsApp",
            title = "Alex",
            body = "Hello",
            packageName = "com.whatsapp",
            autoCollapseMs = null
        )
        val charging = IslandEvent.Charging(levelPercent = 82, isCharging = true, autoCollapseMs = null)
        val music = IslandEvent.Music(title = "Track", artist = "Artist", isPlaying = true, positionMs = 0L, durationMs = 180_000L)
        val nav = IslandEvent.Navigation(instruction = "Turn right", distanceText = "200m", etaText = "8 min", appName = "Maps")
        val timer = IslandEvent.Timer(label = "Pasta", totalDurationMs = 60_000L, remainingMs = 45_000L, isRunning = true)
        val call = IslandEvent.Call(callerName = "Sam", state = CallState.RINGING)

        sm.upsertEvent(notif)
        sm.upsertEvent(charging)
        sm.upsertEvent(music)
        sm.upsertEvent(nav)
        sm.upsertEvent(timer)
        sm.upsertEvent(call)

        val orderedIds = sm.state.value.activeEvents.map { it.id }
        assertEquals(
            listOf(call.id, timer.id, nav.id, music.id, charging.id, notif.id),
            orderedIds
        )
        assertEquals(call.id, sm.state.value.primaryEvent?.id)
        assertEquals(timer.id, sm.state.value.secondaryEvent?.id)
        assertEquals(IslandMode.Split, sm.state.value.mode)
    }

    @Test
    fun `auto-hides when idle by default and reveals notifications as sneak-peek without forcing expand`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val sm = IslandStateMachine().apply { setDispatcherForTest(dispatcher) }

        // Default config auto-hides when nothing is active
        assertEquals(IslandMode.Hidden, sm.state.value.mode)

        val whatsappMsg = IslandEvent.Notification(
            id = "wa_1",
            notificationKey = "wa_key",
            appName = "WhatsApp",
            title = "Maya",
            body = "On my way!",
            supportsInlineReply = true,
            packageName = "com.whatsapp"
        )
        sm.upsertEvent(whatsappMsg, autoExpand = true)

        // Sneak-peek mode keeps notification in clean Compact preview instead of jarring forced expand
        assertEquals(IslandMode.Compact, sm.state.value.mode)
        assertEquals("wa_1", sm.state.value.primaryEvent?.id)

        // Removing returns cleanly to Hidden
        sm.removeEvent("wa_1")
        assertEquals(IslandMode.Hidden, sm.state.value.mode)
    }

    @Test
    fun `hides when screen turns off or fullscreen app is active`() = runTest {
        val sm = IslandStateMachine()
        val music = IslandEvent.Music(title = "Song", artist = "Band", isPlaying = true, positionMs = 0L, durationMs = 120_000L)
        sm.upsertEvent(music)

        sm.state.test {
            val initial = awaitItem()
            assertEquals(IslandMode.Compact, initial.mode)
            assertTrue(initial.shouldAnimate)

            sm.setScreenOn(false)
            val off = awaitItem()
            assertEquals(IslandMode.Hidden, off.mode)
            assertFalse(off.shouldAnimate)

            sm.setScreenOn(true)
            val on = awaitItem()
            assertEquals(IslandMode.Compact, on.mode)

            sm.setFullscreenApp(true)
            val full = awaitItem()
            assertEquals(IslandMode.Hidden, full.mode)
        }
    }

    @Test
    fun `inline reply locks focus and back press releases then collapses`() {
        val sm = IslandStateMachine()
        val notif = IslandEvent.Notification(
            id = "n_reply",
            notificationKey = "key_1",
            appName = "Telegram",
            title = "Taylor",
            body = "Are you free?",
            supportsInlineReply = true,
            packageName = "org.telegram.messenger",
            autoCollapseMs = null
        )
        sm.upsertEvent(notif, autoExpand = false)
        sm.setInlineReplyActive(true, notif.id)

        assertTrue(sm.state.value.isInlineReplyActive)
        assertEquals(IslandMode.Expanded, sm.state.value.mode)

        // First back press exits inline reply keyboard focus
        assertTrue(sm.onBackPressed())
        assertFalse(sm.state.value.isInlineReplyActive)
        assertEquals(IslandMode.Expanded, sm.state.value.mode)

        // Second back press collapses Expanded pill to Compact sneak-peek
        assertTrue(sm.onBackPressed())
        assertEquals(IslandMode.Compact, sm.state.value.mode)
    }

    @Test
    fun `enforces mutually exclusive auto-detect vs manual attached and floating placement`() {
        val waterdropCutout = CutoutGeometry(hasCutout = true, isAttachedTopNotch = true, topPx = 0)
        val floatingCutout = CutoutGeometry(hasCutout = true, isAttachedTopNotch = false, topPx = 28)

        // Auto-detect follows hardware cutout
        val autoConfig = IslandConfig(autoDetectNotch = true, cameraPlacementMode = CameraPlacementMode.AUTO)
        assertTrue(autoConfig.shouldUseAttachedNotch(waterdropCutout))
        assertFalse(autoConfig.shouldUseAttachedNotch(floatingCutout))

        // Manual Attached overrides floating punch-hole
        val manualAttached = IslandConfig(
            autoDetectNotch = false,
            cameraPlacementMode = CameraPlacementMode.ATTACHED_TOP_NOTCH
        )
        assertTrue(manualAttached.shouldUseAttachedNotch(floatingCutout))

        // Manual Floating overrides attached waterdrop notch
        val manualFloating = IslandConfig(
            autoDetectNotch = false,
            cameraPlacementMode = CameraPlacementMode.FLOATING_PILL
        )
        assertFalse(manualFloating.shouldUseAttachedNotch(waterdropCutout))
    }

    @Test
    fun `outside touch collapses expanded pill and package removal purges active events`() {
        val sm = IslandStateMachine()
        val notif = IslandEvent.Notification(
            id = "n_wa",
            notificationKey = "k_wa",
            appName = "WhatsApp",
            title = "Alex",
            body = "Ping",
            packageName = "com.whatsapp",
            autoCollapseMs = null
        )
        sm.upsertEvent(notif)
        sm.expand()
        assertEquals(IslandMode.Expanded, sm.state.value.mode)

        // Touching outside the expanded overlay immediately collapses it
        sm.onOutsideTouch()
        assertEquals(IslandMode.Compact, sm.state.value.mode)

        // Uninstalling WhatsApp purges its active Island event cleanly
        sm.removeEventsForPackage("com.whatsapp")
        assertTrue(sm.state.value.activeEvents.isEmpty())
        assertEquals(IslandMode.Hidden, sm.state.value.mode)
    }

    @Test
    fun `bounds active queue size and purges disabled feature events`() {
        val sm = IslandStateMachine()
        repeat(24) { idx ->
            sm.upsertEvent(
                IslandEvent.Notification(
                    id = "notif_$idx",
                    notificationKey = "k_$idx",
                    appName = "App",
                    title = "Title $idx",
                    body = "Body",
                    packageName = "com.app",
                    timestampMs = idx.toLong(),
                    autoCollapseMs = null
                )
            )
        }
        assertTrue(sm.state.value.activeEvents.size <= IslandStateMachine.MAX_ACTIVE_EVENTS)

        // Disabling notifications purges all notification events cleanly and auto-hides
        sm.updateConfig(IslandConfig(notificationsEnabled = false))
        assertTrue(sm.state.value.activeEvents.isEmpty())
        assertNull(sm.state.value.primaryEvent)
        assertEquals(IslandMode.Hidden, sm.state.value.mode)
    }

    @Test
    fun `sizes expanded pill snugly and supports full-width expanded plus idle dot vs notch styles`() {
        val ringer = IslandEvent.RingerMode(status = RingerStatus.VIBRATE)
        val notif = IslandEvent.Notification(
            id = "n_size",
            notificationKey = "k_size",
            appName = "WhatsApp",
            title = "Alex",
            body = "Short message",
            supportsInlineReply = true,
            packageName = "com.whatsapp"
        )
        val music = IslandEvent.Music(
            title = "Track",
            artist = "Artist",
            isPlaying = true,
            positionMs = 10_000L,
            durationMs = 180_000L
        )

        val ringerState = IslandUiState(mode = IslandMode.Expanded, primaryEvent = ringer)
        val notifState = IslandUiState(mode = IslandMode.Expanded, primaryEvent = notif)
        val musicState = IslandUiState(mode = IslandMode.Expanded, primaryEvent = music)
        val attachedNotifState = notifState.copy(
            config = IslandConfig(
                autoDetectNotch = false,
                cameraPlacementMode = CameraPlacementMode.ATTACHED_TOP_NOTCH,
                fullWidthExpanded = true
            )
        )

        val ringerHeight = IslandSizing.targetHeightDp(ringerState)
        val notifHeight = IslandSizing.targetHeightDp(notifState)
        val musicHeight = IslandSizing.targetHeightDp(musicState)

        assertTrue("Ringer expanded height ($ringerHeight) should be compact (< 90dp)", ringerHeight < 90f)
        assertTrue("Notification expanded height ($notifHeight) should fit snugly (< 150dp)", notifHeight < 150f)
        assertTrue("Music expanded height ($musicHeight) should be larger than notification", musicHeight > notifHeight)
        assertTrue("Music expanded height ($musicHeight) should avoid dead void (<= 172dp)", musicHeight <= 172f)
        assertEquals(
            "Attached expanded card should preserve symmetric 8dp outer side margins plus concave ears",
            360f - IslandSizing.EXPANDED_ATTACHED_MARGIN_DP * 2f,
            IslandSizing.targetWidthDp(attachedNotifState, availableWidthDp = 360f),
            0.5f
        )
        assertEquals(
            "Floating expanded card should preserve symmetric 12dp left and right margins",
            360f - IslandSizing.EXPANDED_FLOATING_MARGIN_DP * 2f,
            IslandSizing.targetWidthDp(notifState, availableWidthDp = 360f),
            0.5f
        )

        // Idle pill styles: Minimal Dot is compact while Notch Capsule wraps camera cutout
        val dotIdle = IslandUiState(
            mode = IslandMode.Idle,
            config = IslandConfig(idlePillStyle = IdlePillStyle.MINIMAL_DOT, keepIdlePillVisible = true)
        )
        val notchIdle = IslandUiState(
            mode = IslandMode.Idle,
            config = IslandConfig(idlePillStyle = IdlePillStyle.NOTCH_CAPSULE, keepIdlePillVisible = true)
        )
        assertTrue(
            "Minimal dot idle width should be smaller than notch capsule idle width",
            IslandSizing.targetWidthDp(dotIdle) < IslandSizing.targetWidthDp(notchIdle)
        )
    }

    @Test
    fun `recording outranks timer and outside touch dismisses favorite dock tray cleanly`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val sm = IslandStateMachine().apply { setDispatcherForTest(dispatcher) }
        sm.updateConfig(IslandConfig(keepIdlePillVisible = true))

        val timer = IslandEvent.Timer(
            id = "t_1",
            label = "5m",
            totalDurationMs = 300_000L,
            remainingMs = 240_000L,
            isRunning = true
        )
        val voiceRec = IslandEvent.VoiceRecording(
            id = "voice_rec",
            elapsedMs = 12_000L,
            isRecording = true,
            isPaused = false,
            amplitudeNormalized = 0.6f
        )
        val screenRec = IslandEvent.ScreenRecording(
            id = "screen_rec",
            elapsedMs = 8_000L,
            isRecording = true
        )

        sm.upsertEvent(timer)
        sm.upsertEvent(voiceRec)
        assertEquals(voiceRec.id, sm.state.value.primaryEvent?.id)
        assertEquals(timer.id, sm.state.value.secondaryEvent?.id)

        sm.upsertEvent(screenRec)
        assertTrue(
            sm.state.value.primaryEvent is IslandEvent.ScreenRecording ||
                sm.state.value.primaryEvent is IslandEvent.VoiceRecording
        )

        sm.removeEvent(timer.id)
        sm.removeEvent(voiceRec.id)
        sm.removeEvent(screenRec.id)
        assertEquals(IslandMode.Idle, sm.state.value.mode)

        // Open Favorite Dock Tray and confirm outside touch dismisses it back to Idle
        val tray = IslandEvent.QuickActions(
            id = "quick_actions",
            isFlashlightOn = false,
            ringerStatus = RingerStatus.NORMAL,
            autoCollapseMs = null
        )
        sm.upsertEvent(tray, autoExpand = true)
        sm.expand()
        assertEquals(IslandMode.Expanded, sm.state.value.mode)
        assertEquals(tray.id, sm.state.value.primaryEvent?.id)

        sm.onOutsideTouch()
        assertNull(sm.state.value.primaryEvent)
        assertEquals(IslandMode.Idle, sm.state.value.mode)
    }

    @Test
    fun `pausing active expanded activity auto-collapses after short grace delay`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val sm = IslandStateMachine().apply { setDispatcherForTest(dispatcher) }

        val playingMusic = IslandEvent.Music(
            id = "music_1",
            title = "Midnight City",
            artist = "M83",
            isPlaying = true,
            positionMs = 15_000L,
            durationMs = 240_000L
        )
        sm.upsertEvent(playingMusic)
        sm.expand("music_1")
        assertEquals(IslandMode.Expanded, sm.state.value.mode)

        // Transition from playing -> paused while expanded
        sm.upsertEvent(playingMusic.copy(isPlaying = false))
        assertEquals(IslandMode.Expanded, sm.state.value.mode)

        // Advance past PAUSED_AUTO_COLLAPSE_MS and verify smooth auto-collapse to Compact
        testScheduler.advanceTimeBy(IslandStateMachine.PAUSED_AUTO_COLLAPSE_MS + 100L)
        testScheduler.runCurrent()
        assertEquals(IslandMode.Compact, sm.state.value.mode)
    }

    @Test
    fun `collapsed and multi-activity split modes enforce symmetric left and right outer margins`() {
        val timer = IslandEvent.Timer(
            id = "t1",
            label = "Timer",
            totalDurationMs = 300_000L,
            remainingMs = 180_000L,
            isRunning = true
        )
        val music = IslandEvent.Music(
            id = "m1",
            title = "Track",
            artist = "Artist",
            isPlaying = true,
            positionMs = 0L,
            durationMs = 180_000L
        )
        val voice = IslandEvent.VoiceRecording(
            id = "v1",
            elapsedMs = 4_000L,
            isRecording = true
        )
        val split3State = IslandUiState(
            mode = IslandMode.Split,
            primaryEvent = voice,
            secondaryEvent = timer,
            activeEvents = kotlinx.collections.immutable.persistentListOf(voice, timer, music)
        )
        val screenW = 360f
        val totalSplitW = IslandSizing.totalContentWidthDp(split3State, availableWidthDp = screenW)
        val expectedMargin = IslandSizing.sideMarginDp(split3State)
        assertEquals(2, IslandSizing.splitBubbleCount(split3State))
        assertTrue(
            "Total split width ($totalSplitW) must leave >= ${expectedMargin * 2}dp combined left/right margin on ${screenW}dp screen",
            totalSplitW <= screenW - expectedMargin * 2f + 0.5f
        )
    }
}


