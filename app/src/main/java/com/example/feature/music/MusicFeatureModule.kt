package com.example.feature.music

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.SystemClock
import com.example.core.memory.BitmapCacheManager
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandSignal
import com.example.domain.statemachine.IslandStateMachine
import com.example.feature.IslandFeatureModule
import com.example.feature.notifications.IslandNotificationListenerService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production MediaSessionManager music module.
 * - Resolves album art from bitmaps, content/file/resource URIs, and falls back to the player's app icon.
 * - Auto-rebinds active MediaController on transport commands (play/pause, next, previous, seek).
 * - Syncs title/artwork/position rapidly after track skips and auto-hides after prolonged pause.
 */
@Singleton
class MusicFeatureModule @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bitmapCache: BitmapCacheManager,
    private val stateMachine: IslandStateMachine
) : IslandFeatureModule {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _signals = MutableSharedFlow<IslandSignal>(replay = 1, extraBufferCapacity = 16)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    private val mediaSessionManager: MediaSessionManager? by lazy {
        context.getSystemService(MediaSessionManager::class.java)
    }
    private val listenerComponent by lazy {
        ComponentName(context, IslandNotificationListenerService::class.java)
    }

    private var activeController: MediaController? = null
    private var isListening = false
    private var progressTickerJob: Job? = null
    private var pausedTimeoutJob: Job? = null
    private var postCommandRefreshJob: Job? = null

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            attachBestController(controllers.orEmpty())
        }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishCurrentState()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishCurrentState()
        }

        override fun onSessionDestroyed() {
            detachActiveController()
            _signals.tryEmit(IslandSignal.Remove(MUSIC_EVENT_ID))
        }
    }

    override fun start() {
        if (isListening) {
            refreshActiveSessions()
            return
        }
        val mgr = mediaSessionManager ?: return
        runCatching {
            mgr.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComponent)
            isListening = true
            val initial = mgr.getActiveSessions(listenerComponent)
            attachBestController(initial)
            Timber.d("MusicFeatureModule attached (%d active sessions)", initial.size)
        }.onFailure {
            Timber.d("MediaSessionManager awaiting Notification Listener permission")
        }
    }

    fun onNotificationListenerConnected() {
        stop()
        start()
    }

    override fun stop() {
        progressTickerJob?.cancel()
        progressTickerJob = null
        pausedTimeoutJob?.cancel()
        pausedTimeoutJob = null
        postCommandRefreshJob?.cancel()
        postCommandRefreshJob = null
        detachActiveController()
        if (isListening) {
            runCatching {
                mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
            }
            isListening = false
        }
    }

    fun togglePlayPause() {
        val controller = ensureActiveController() ?: return
        stateMachine.notifyUserInteraction()
        val state = controller.playbackState?.state
        if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
            controller.transportControls.pause()
        } else {
            controller.transportControls.play()
        }
        schedulePostCommandSync()
    }

    fun skipNext() {
        val controller = ensureActiveController() ?: return
        stateMachine.notifyUserInteraction()
        controller.transportControls.skipToNext()
        schedulePostCommandSync()
    }

    fun skipPrevious() {
        val controller = ensureActiveController() ?: return
        stateMachine.notifyUserInteraction()
        controller.transportControls.skipToPrevious()
        schedulePostCommandSync()
    }

    fun seekTo(positionMs: Long) {
        val controller = ensureActiveController() ?: return
        stateMachine.notifyUserInteraction()
        controller.transportControls.seekTo(positionMs.coerceAtLeast(0L))
        publishCurrentState()
        schedulePostCommandSync()
    }

    private fun ensureActiveController(): MediaController? {
        activeController?.let { return it }
        refreshActiveSessions()
        return activeController
    }

    private fun refreshActiveSessions() {
        val mgr = mediaSessionManager ?: return
        runCatching {
            val sessions = mgr.getActiveSessions(listenerComponent)
            attachBestController(sessions)
        }
    }

    private fun schedulePostCommandSync() {
        postCommandRefreshJob?.cancel()
        postCommandRefreshJob = scope.launch {
            delay(220L)
            publishCurrentState()
            delay(500L)
            publishCurrentState()
        }
    }

    private fun attachBestController(controllers: List<MediaController>) {
        val best = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_BUFFERING ||
                it.playbackState?.state == PlaybackState.STATE_CONNECTING ||
                it.playbackState?.state == PlaybackState.STATE_SKIPPING_TO_NEXT ||
                it.playbackState?.state == PlaybackState.STATE_SKIPPING_TO_PREVIOUS
        } ?: controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PAUSED
        }

        if (best == null) {
            detachActiveController()
            _signals.tryEmit(IslandSignal.Remove(MUSIC_EVENT_ID))
            return
        }

        if (activeController?.sessionToken != best.sessionToken) {
            detachActiveController()
            activeController = best
            best.registerCallback(controllerCallback)
        }
        publishCurrentState()
    }

    private fun detachActiveController() {
        progressTickerJob?.cancel()
        progressTickerJob = null
        pausedTimeoutJob?.cancel()
        pausedTimeoutJob = null
        activeController?.let { ctrl ->
            runCatching { ctrl.unregisterCallback(controllerCallback) }
        }
        activeController = null
    }

    private fun publishCurrentState() {
        val controller = activeController ?: return
        val metadata = controller.metadata
        val playbackState = controller.playbackState

        val stateCode = playbackState?.state ?: PlaybackState.STATE_NONE
        if (stateCode == PlaybackState.STATE_STOPPED || stateCode == PlaybackState.STATE_NONE) {
            progressTickerJob?.cancel()
            pausedTimeoutJob?.cancel()
            _signals.tryEmit(IslandSignal.Remove(MUSIC_EVENT_ID))
            return
        }

        val isPlaying = stateCode == PlaybackState.STATE_PLAYING ||
            stateCode == PlaybackState.STATE_BUFFERING ||
            stateCode == PlaybackState.STATE_FAST_FORWARDING ||
            stateCode == PlaybackState.STATE_REWINDING

        val appLabel = runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(controller.packageName, 0)).toString()
        }.getOrDefault(controller.packageName)

        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?.takeIf { it.isNotBlank() }
            ?: appLabel
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?.takeIf { it.isNotBlank() }
            ?: appLabel
        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        val durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val actions = playbackState?.actions ?: 0L

        scope.launch {
            val resolvedArt = resolveAlbumArtwork(metadata, controller.packageName, title, album)
            val artKey = resolvedArt?.first
            val accentArgb = resolvedArt?.second ?: DEFAULT_ACCENT

            val positionMs = computeLivePosition(playbackState, durationMs)
            // Keep skip buttons responsive even during transitional buffering states
            val isTransitioning = stateCode == PlaybackState.STATE_BUFFERING ||
                stateCode == PlaybackState.STATE_SKIPPING_TO_NEXT ||
                stateCode == PlaybackState.STATE_SKIPPING_TO_PREVIOUS
            val canNext = actions == 0L || isTransitioning ||
                (actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L ||
                (actions and PlaybackState.ACTION_FAST_FORWARD) != 0L
            val canPrev = actions == 0L || isTransitioning ||
                (actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L ||
                (actions and PlaybackState.ACTION_REWIND) != 0L

            val event = IslandEvent.Music(
                id = MUSIC_EVENT_ID,
                title = title,
                artist = artist,
                album = album,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                artCacheKey = artKey,
                accentArgb = accentArgb,
                canSkipNext = canNext,
                canSkipPrevious = canPrev,
                canSeek = (actions == 0L || (actions and PlaybackState.ACTION_SEEK_TO) != 0L) && durationMs > 0L,
                packageName = controller.packageName
            )
            _signals.emit(IslandSignal.Upsert(event))
            manageProgressTicker(isPlaying, durationMs)
            managePausedAutoClose(isPlaying)
        }
    }

    private fun resolveAlbumArtwork(
        metadata: MediaMetadata?,
        packageName: String,
        title: String,
        album: String
    ): Pair<String, Int>? {
        // 1. Direct MediaMetadata Bitmap (most players)
        val rawBitmap = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        if (rawBitmap != null && !rawBitmap.isRecycled) {
            val artKey = "album_${packageName}_${title.hashCode()}_${album.hashCode()}_${rawBitmap.generationId}"
            val scaled = bitmapCache.putDownsampledBitmap(
                key = artKey,
                source = rawBitmap,
                targetSizePx = BitmapCacheManager.DEFAULT_ART_SIZE_PX
            )
            val accent = bitmapCache.extractAccentColor(artKey, scaled, DEFAULT_ACCENT)
            return artKey to accent
        }

        // 2. Local content://, file://, or android.resource:// URI (Spotify, YouTube Music, Pocket Casts)
        val uriString = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)

        if (!uriString.isNullOrBlank()) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            val scheme = uri?.scheme?.lowercase()
            if (uri != null && (scheme == "content" || scheme == "file" || scheme == "android.resource")) {
                val artKey = "album_uri_${uriString.hashCode()}"
                val cached = bitmapCache.getBitmap(artKey)
                if (cached != null) {
                    return artKey to bitmapCache.extractAccentColor(artKey, cached, DEFAULT_ACCENT)
                }
                val decoded = decodeLocalUriBitmap(uri)
                if (decoded != null) {
                    val scaled = bitmapCache.putDownsampledBitmap(
                        key = artKey,
                        source = decoded,
                        targetSizePx = BitmapCacheManager.DEFAULT_ART_SIZE_PX
                    )
                    if (scaled !== decoded) decoded.recycle()
                    val accent = bitmapCache.extractAccentColor(artKey, scaled, DEFAULT_ACCENT)
                    return artKey to accent
                }
            }
        }

        // 3. Fallback to the media player's real installed app icon so artwork is never blank
        val iconKey = "app_icon_$packageName"
        val existingIcon = bitmapCache.getBitmap(iconKey)
        if (existingIcon != null) {
            return iconKey to bitmapCache.extractAccentColor(iconKey, existingIcon, DEFAULT_ACCENT)
        }
        return runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val bmp = bitmapCache.putDrawable(iconKey, drawable, BitmapCacheManager.DEFAULT_ICON_SIZE_PX)
            iconKey to bitmapCache.extractAccentColor(iconKey, bmp, DEFAULT_ACCENT)
        }.getOrNull()
    }

    private fun decodeLocalUriBitmap(uri: Uri): Bitmap? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }.getOrNull()

    private fun manageProgressTicker(isPlaying: Boolean, durationMs: Long) {
        progressTickerJob?.cancel()
        if (!isPlaying || durationMs <= 0L) return
        progressTickerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                if (!stateMachine.state.value.shouldAnimate) continue
                val controller = activeController ?: break
                val pb = controller.playbackState ?: break
                if (pb.state != PlaybackState.STATE_PLAYING) break
                val currentEvent = stateMachine.state.value.activeEvents
                    .filterIsInstance<IslandEvent.Music>()
                    .firstOrNull { it.id == MUSIC_EVENT_ID } ?: continue
                val nextPos = computeLivePosition(pb, durationMs)
                _signals.emit(IslandSignal.Upsert(currentEvent.copy(positionMs = nextPos)))
            }
        }
    }

    private fun managePausedAutoClose(isPlaying: Boolean) {
        pausedTimeoutJob?.cancel()
        if (isPlaying) return
        pausedTimeoutJob = scope.launch {
            delay(PAUSED_AUTO_CLOSE_MS)
            val pb = activeController?.playbackState?.state
            if (pb != PlaybackState.STATE_PLAYING && pb != PlaybackState.STATE_BUFFERING) {
                val st = stateMachine.state.value
                if (st.mode == com.example.domain.model.IslandMode.Expanded &&
                    st.primaryEvent?.id == MUSIC_EVENT_ID
                ) {
                    managePausedAutoClose(isPlaying = false)
                } else {
                    _signals.tryEmit(IslandSignal.Remove(MUSIC_EVENT_ID))
                }
            }
        }
    }

    private fun computeLivePosition(state: PlaybackState?, durationMs: Long): Long {
        if (state == null) return 0L
        var pos = state.position
        if (state.state == PlaybackState.STATE_PLAYING) {
            val delta = SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
            pos += (delta * state.playbackSpeed).toLong()
        }
        return if (durationMs > 0L) pos.coerceIn(0L, durationMs) else pos.coerceAtLeast(0L)
    }

    companion object {
        const val MUSIC_EVENT_ID = "music_session"
        private const val PAUSED_AUTO_CLOSE_MS = 14_000L
        private const val DEFAULT_ACCENT = 0xFFFFFFFF.toInt()
    }
}
