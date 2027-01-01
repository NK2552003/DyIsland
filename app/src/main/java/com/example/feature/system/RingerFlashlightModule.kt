package com.example.feature.system

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandSignal
import com.example.domain.model.RingerStatus
import com.example.feature.IslandFeatureModule
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real hardware controller for Silent/Vibrate/Ring mode and Camera2 Flashlight (no CAMERA permission needed).
 */
@Singleton
class RingerFlashlightModule @Inject constructor(
    @ApplicationContext private val context: Context
) : IslandFeatureModule {

    private val _signals = MutableSharedFlow<IslandSignal>(extraBufferCapacity = 16)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    private val audioManager: AudioManager? by lazy {
        context.getSystemService(AudioManager::class.java)
    }
    private val cameraManager: CameraManager? by lazy {
        context.getSystemService(CameraManager::class.java)
    }
    private val notificationManager: NotificationManager? by lazy {
        context.getSystemService(NotificationManager::class.java)
    }

    private var ringerRegistered = false
    private var torchRegistered = false
    private var lastRingerEmitInitial = true

    @Volatile
    var isFlashlightOn: Boolean = false
        private set

    private val ringerReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.RINGER_MODE_CHANGED_ACTION) {
                if (lastRingerEmitInitial) {
                    lastRingerEmitInitial = false
                    return
                }
                emitCurrentRinger()
            }
        }
    }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != resolveTorchCameraId()) return
            val changed = isFlashlightOn != enabled
            isFlashlightOn = enabled
            if (changed || enabled) {
                _signals.tryEmit(
                    IslandSignal.Upsert(
                        event = IslandEvent.Flashlight(isOn = enabled),
                        autoExpand = false
                    )
                )
            }
        }
    }

    override fun start() {
        if (!ringerRegistered) {
            val filter = IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(ringerReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(ringerReceiver, filter)
            }
            ringerRegistered = true
        }
        if (!torchRegistered) {
            runCatching {
                cameraManager?.registerTorchCallback(torchCallback, null)
                torchRegistered = true
            }.onFailure {
                Timber.w(it, "Unable to register TorchCallback")
            }
        }
    }

    override fun stop() {
        if (ringerRegistered) {
            runCatching { context.unregisterReceiver(ringerReceiver) }
            ringerRegistered = false
        }
        if (torchRegistered) {
            runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
            torchRegistered = false
        }
    }

    fun currentRingerStatus(): RingerStatus {
        return when (audioManager?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> RingerStatus.SILENT
            AudioManager.RINGER_MODE_VIBRATE -> RingerStatus.VIBRATE
            else -> RingerStatus.NORMAL
        }
    }

    fun cycleRingerMode() {
        val am = audioManager ?: return
        val next = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> {
                if (notificationManager?.isNotificationPolicyAccessGranted == true) {
                    AudioManager.RINGER_MODE_SILENT
                } else {
                    AudioManager.RINGER_MODE_NORMAL
                }
            }
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        runCatching {
            am.ringerMode = next
            emitCurrentRinger()
        }.onFailure {
            Timber.w(it, "Could not change ringer mode (DND policy may restrict Silent)")
            emitCurrentRinger()
        }
    }

    fun toggleFlashlight() {
        val cm = cameraManager ?: return
        val camId = resolveTorchCameraId() ?: return
        val target = !isFlashlightOn
        runCatching {
            cm.setTorchMode(camId, target)
            isFlashlightOn = target
            _signals.tryEmit(
                IslandSignal.Upsert(
                    event = IslandEvent.Flashlight(isOn = target),
                    autoExpand = false
                )
            )
        }.onFailure {
            Timber.w(it, "Flashlight toggle unavailable on this device")
        }
    }

    private fun emitCurrentRinger() {
        _signals.tryEmit(
            IslandSignal.Upsert(
                event = IslandEvent.RingerMode(status = currentRingerStatus()),
                autoExpand = true
            )
        )
    }

    private fun resolveTorchCameraId(): String? {
        val cm = cameraManager ?: return null
        return runCatching {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }
}
