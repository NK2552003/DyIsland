package com.example.feature.recording

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandSignal
import com.example.feature.IslandFeatureModule
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
 * Coordinates MediaProjection screen recording state and emits live IslandEvent.ScreenRecording ticks.
 */
@Singleton
class ScreenRecordController @Inject constructor(
    @ApplicationContext private val context: Context
) : IslandFeatureModule {

    private val _signals = MutableSharedFlow<IslandSignal>(extraBufferCapacity = 24)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    @Volatile var isRecording: Boolean = false
        private set

    override fun start() = Unit
    override fun stop() {
        if (isRecording) stopScreenRecording()
    }

    fun toggleScreenRecording() {
        if (isRecording) {
            stopScreenRecording()
        } else {
            IslandCapturePermissionActivity.launchScreenCapture(context)
        }
    }

    fun onProjectionGranted(resultCode: Int, data: Intent) {
        val intent = Intent(context, IslandScreenRecordService::class.java).apply {
            action = IslandScreenRecordService.ACTION_START
            putExtra(IslandScreenRecordService.EXTRA_RESULT_CODE, resultCode)
            putExtra(IslandScreenRecordService.EXTRA_RESULT_DATA, data)
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure {
            Timber.e(it, "Unable to start IslandScreenRecordService")
        }
    }

    fun stopScreenRecording() {
        val intent = Intent(context, IslandScreenRecordService::class.java).apply {
            action = IslandScreenRecordService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
        onRecordingStopped()
    }

    internal fun onRecordingTick(elapsedMs: Long, outputLabel: String) {
        isRecording = true
        _signals.tryEmit(
            IslandSignal.Upsert(
                event = IslandEvent.ScreenRecording(
                    id = EVENT_ID,
                    elapsedMs = elapsedMs,
                    isRecording = true,
                    outputLabel = outputLabel
                ),
                autoExpand = false
            )
        )
    }

    internal fun onRecordingStopped() {
        isRecording = false
        _signals.tryEmit(IslandSignal.Remove(EVENT_ID))
    }

    companion object {
        const val EVENT_ID = "screen_recording_active"
    }
}

/**
 * Foreground MediaProjection service recording real H.264 screen video directly to MediaStore
 * (Movies/Island) with zero storage permissions required on API 29+.
 */
@AndroidEntryPoint
class IslandScreenRecordService : Service() {

    @Inject lateinit var controller: ScreenRecordController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var recorder: MediaRecorder? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputUri: Uri? = null
    private var tickerJob: Job? = null
    private var startedElapsedMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCaptureAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode == Activity.RESULT_OK && resultData != null) {
                    promoteToForeground()
                    startCapture(resultCode, resultData)
                } else {
                    stopCaptureAndSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startCapture(resultCode: Int, resultData: Intent) {
        runCatching {
            val mpm = getSystemService(MediaProjectionManager::class.java)
                ?: error("MediaProjectionManager unavailable")
            val mp = mpm.getMediaProjection(resultCode, resultData)
                ?: error("MediaProjection returned null")

            val dm = resources.displayMetrics
            val rawW = dm.widthPixels.coerceAtLeast(720)
            val rawH = dm.heightPixels.coerceAtLeast(1280)
            val scale = (720f / rawW.toFloat()).coerceAtMost(1f)
            val videoW = ((rawW * scale).toInt() / 16) * 16
            val videoH = ((rawH * scale).toInt() / 16) * 16
            val densityDpi = dm.densityDpi

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "Island_Screen_$timestamp.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Island")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to allocate MediaStore video file")
            val pfd = contentResolver.openFileDescriptor(uri, "w")
                ?: error("Unable to open video file descriptor")

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setVideoSize(videoW.coerceAtLeast(320), videoH.coerceAtLeast(320))
                setVideoFrameRate(30)
                setVideoEncodingBitRate(4_500_000)
                setOutputFile(pfd.fileDescriptor)
                prepare()
            }

            mp.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopCaptureAndSelf()
                }
            }, null)

            val vd = mp.createVirtualDisplay(
                "IslandScreenRecord",
                videoW.coerceAtLeast(320),
                videoH.coerceAtLeast(320),
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                mr.surface,
                null,
                null
            )

            mr.start()

            projection = mp
            virtualDisplay = vd
            recorder = mr
            outputUri = uri
            outputPfd = pfd
            startedElapsedMs = SystemClock.elapsedRealtime()

            controller.onRecordingTick(0L, fileName)
            tickerJob?.cancel()
            tickerJob = scope.launch {
                while (isActive) {
                    delay(1000L)
                    val elapsed = (SystemClock.elapsedRealtime() - startedElapsedMs).coerceAtLeast(0L)
                    controller.onRecordingTick(elapsed, fileName)
                }
            }
        }.onFailure {
            Timber.e(it, "Screen recording start failed")
            stopCaptureAndSelf()
        }
    }

    private fun stopCaptureAndSelf() {
        tickerJob?.cancel()
        tickerJob = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { projection?.stop() }
        projection = null
        runCatching { outputPfd?.close() }
        outputPfd = null
        outputUri?.let { uri ->
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                contentResolver.update(uri, values, null, null)
            }
        }
        outputUri = null

        controller.onRecordingStopped()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Island Screen Recording",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    setShowBadge(false)
                }
            )
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, IslandScreenRecordService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Recording Screen")
            .setContentText("Tap Stop to save MP4 recording to Movies/Island")
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, "Stop", stopPi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "island_screen_record"
        private const val NOTIFICATION_ID = 4109
        const val ACTION_START = "com.example.action.SCREEN_RECORD_START"
        const val ACTION_STOP = "com.example.action.SCREEN_RECORD_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
    }
}
