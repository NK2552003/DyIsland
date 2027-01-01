package com.example.feature.recording

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandSignal
import com.example.feature.IslandFeatureModule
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real Android MediaRecorder voice recorder saving AAC (.m4a) clips to MediaStore
 * (zero storage permissions needed on API 29+) with live Dynamic Island waveform & timer.
 */
@Singleton
class VoiceRecorderModule @Inject constructor(
    @ApplicationContext private val context: Context
) : IslandFeatureModule {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _signals = MutableSharedFlow<IslandSignal>(extraBufferCapacity = 24)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    private var recorder: MediaRecorder? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputUri: Uri? = null
    private var tickerJob: Job? = null

    @Volatile var isRecording: Boolean = false
        private set
    @Volatile private var isPaused: Boolean = false
    private var accumulatedMs: Long = 0L
    private var segmentStartElapsedMs: Long = 0L
    private var currentFileName: String = ""
    private val waveformBuffer = ArrayDeque<Float>(WAVEFORM_BAR_COUNT)
    private var smoothedAmplitude: Float = 0.12f

    override fun start() = Unit

    override fun stop() {
        stopRecording()
    }

    fun toggleRecording() {
        if (isRecording) {
            stopRecording()
        } else {
            if (hasRecordAudioPermission()) {
                startRecordingInternal()
            } else {
                IslandCapturePermissionActivity.launchAudioPermission(context)
            }
        }
    }

    fun startRecordingIfPermitted() {
        if (!isRecording && hasRecordAudioPermission()) {
            startRecordingInternal()
        }
    }

    fun togglePauseResume() {
        val rec = recorder ?: return
        if (!isRecording) return
        runCatching {
            if (isPaused) {
                rec.resume()
                isPaused = false
                segmentStartElapsedMs = SystemClock.elapsedRealtime()
                emitSnapshot(amplitude = 0.25f)
                startTicker()
            } else {
                rec.pause()
                tickerJob?.cancel()
                tickerJob = null
                accumulatedMs += (SystemClock.elapsedRealtime() - segmentStartElapsedMs).coerceAtLeast(0L)
                isPaused = true
                smoothedAmplitude = 0.08f
                emitSnapshot(amplitude = 0.08f)
            }
        }.onFailure {
            Timber.w(it, "Failed toggling voice recorder pause/resume")
        }
    }

    fun stopRecording() {
        tickerJob?.cancel()
        tickerJob = null
        val wasRecording = isRecording
        isRecording = false
        isPaused = false
        waveformBuffer.clear()
        smoothedAmplitude = 0.12f

        runCatching { recorder?.stop() }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null

        runCatching { outputPfd?.close() }
        outputPfd = null

        outputUri?.let { uri ->
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, values, null, null)
            }
        }
        outputUri = null

        if (wasRecording) {
            _signals.tryEmit(IslandSignal.Remove(EVENT_ID))
        }
    }

    private fun startRecordingInternal() {
        runCatching {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            currentFileName = "Island_Voice_$timestamp.m4a"
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, currentFileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Island")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to allocate MediaStore audio file")
            val pfd = context.contentResolver.openFileDescriptor(uri, "w")
                ?: error("Unable to open MediaStore file descriptor")

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128_000)
                setAudioSamplingRate(44_100)
                setOutputFile(pfd.fileDescriptor)
                prepare()
                start()
            }

            outputUri = uri
            outputPfd = pfd
            recorder = mr
            isRecording = true
            isPaused = false
            accumulatedMs = 0L
            segmentStartElapsedMs = SystemClock.elapsedRealtime()
            waveformBuffer.clear()
            repeat(WAVEFORM_BAR_COUNT) { waveformBuffer.addLast(0.14f) }
            smoothedAmplitude = 0.22f
            emitSnapshot(amplitude = 0.22f, autoExpand = true)
            startTicker()
        }.onFailure {
            Timber.e(it, "Failed to start voice recording")
            stopRecording()
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && isRecording && !isPaused) {
                val raw = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                // Perceptual sqrt curve makes normal speech visibly lively while clamping loud peaks cleanly
                val target = kotlin.math.sqrt((raw / 22000f).coerceIn(0f, 1f)).coerceIn(0.10f, 1.0f)
                // Fast attack, smooth decay for organic audio metering
                smoothedAmplitude = if (target > smoothedAmplitude) {
                    smoothedAmplitude * 0.35f + target * 0.65f
                } else {
                    smoothedAmplitude * 0.68f + target * 0.32f
                }
                if (waveformBuffer.size >= WAVEFORM_BAR_COUNT) {
                    waveformBuffer.removeFirst()
                }
                waveformBuffer.addLast(smoothedAmplitude)
                emitSnapshot(amplitude = smoothedAmplitude, autoExpand = false)
                delay(75L)
            }
        }
    }

    private fun emitSnapshot(amplitude: Float, autoExpand: Boolean = false) {
        val elapsed = if (isPaused) {
            accumulatedMs
        } else {
            accumulatedMs + (SystemClock.elapsedRealtime() - segmentStartElapsedMs).coerceAtLeast(0L)
        }
        val levels = kotlinx.collections.immutable.persistentListOf<Float>().builder().apply {
            addAll(waveformBuffer)
        }.build()
        _signals.tryEmit(
            IslandSignal.Upsert(
                event = IslandEvent.VoiceRecording(
                    id = EVENT_ID,
                    elapsedMs = elapsed,
                    isRecording = isRecording,
                    isPaused = isPaused,
                    amplitudeNormalized = amplitude,
                    waveformLevels = levels,
                    fileName = currentFileName
                ),
                autoExpand = autoExpand
            )
        )
    }

    private fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val EVENT_ID = "voice_recording_active"
        private const val WAVEFORM_BAR_COUNT = 16
    }
}
