package com.example.feature.recording

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

/**
 * Transparent helper activity launched from the Dynamic Island overlay when user taps
 * Voice Recorder (needs runtime RECORD_AUDIO) or Screen Record (needs MediaProjection consent).
 */
@AndroidEntryPoint
class IslandCapturePermissionActivity : ComponentActivity() {

    @Inject lateinit var voiceRecorder: VoiceRecorderModule
    @Inject lateinit var screenRecorder: ScreenRecordController

    private val audioPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceRecorder.startRecordingIfPermitted()
        }
        finish()
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            screenRecorder.onProjectionGranted(result.resultCode, data)
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent?.getStringExtra(EXTRA_MODE)) {
            MODE_AUDIO -> {
                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            MODE_SCREEN -> {
                val mpm = getSystemService(MediaProjectionManager::class.java)
                if (mpm != null) {
                    runCatching {
                        screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
                    }.onFailure {
                        Timber.w(it, "Failed launching screen capture consent")
                        finish()
                    }
                } else {
                    finish()
                }
            }
            else -> finish()
        }
    }

    companion object {
        private const val EXTRA_MODE = "capture_mode"
        private const val MODE_AUDIO = "audio"
        private const val MODE_SCREEN = "screen"

        fun launchAudioPermission(context: Context) {
            val intent = Intent(context, IslandCapturePermissionActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_AUDIO)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            runCatching { context.startActivity(intent) }
        }

        fun launchScreenCapture(context: Context) {
            val intent = Intent(context, IslandCapturePermissionActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_SCREEN)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
