package com.example.feature.calls

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.domain.model.CallState
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandSignal
import com.example.feature.IslandFeatureModule
import com.example.feature.notifications.NotificationEventBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Call telemetry and control module.
 * Uses TelephonyCallback (API 31+) / PhoneStateListener (API 29-30) and TelecomManager when
 * READ_PHONE_STATE / ANSWER_PHONE_CALLS permissions are granted, with automatic fallback to
 * NotificationListener CallStyle actions for VoIP or unprivileged mode.
 */
@Singleton
class CallFeatureModule @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notificationBridge: NotificationEventBridge
) : IslandFeatureModule {

    private val _signals = MutableSharedFlow<IslandSignal>(extraBufferCapacity = 16)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    private val telephonyManager: TelephonyManager? by lazy {
        context.getSystemService(TelephonyManager::class.java)
    }
    private val telecomManager: TelecomManager? by lazy {
        context.getSystemService(TelecomManager::class.java)
    }

    private var registered = false
    private var api31Callback: Any? = null
    @Suppress("DEPRECATION")
    private var legacyListener: PhoneStateListener? = null
    private var activeCallStartMs: Long = 0L

    override fun start() {
        if (registered) return
        if (!hasPermission(Manifest.permission.READ_PHONE_STATE)) {
            Timber.d("CallFeatureModule awaiting READ_PHONE_STATE; using Notification CallStyle fallback")
            return
        }
        val tm = telephonyManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        handleCallState(state)
                    }
                }
                tm.registerTelephonyCallback(context.mainExecutor, cb)
                api31Callback = cb
            } else {
                @Suppress("DEPRECATION")
                val listener = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        handleCallState(state, phoneNumber.orEmpty())
                    }
                }
                @Suppress("DEPRECATION")
                tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
                legacyListener = listener
            }
            registered = true
        }.onFailure {
            Timber.w(it, "Failed to register telephony callback")
        }
    }

    override fun stop() {
        if (!registered) return
        val tm = telephonyManager
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (api31Callback as? TelephonyCallback)?.let { tm?.unregisterTelephonyCallback(it) }
                api31Callback = null
            } else {
                @Suppress("DEPRECATION")
                legacyListener?.let { tm?.listen(it, PhoneStateListener.LISTEN_NONE) }
                legacyListener = null
            }
        }
        registered = false
    }

    @SuppressLint("MissingPermission")
    fun answerCall() {
        if (notificationBridge.triggerCallNotificationAction(accept = true)) return
        if (!hasPermission(Manifest.permission.ANSWER_PHONE_CALLS)) return
        runCatching {
            @Suppress("DEPRECATION")
            telecomManager?.acceptRingingCall()
        }.onFailure {
            Timber.w(it, "TelecomManager.acceptRingingCall failed")
        }
    }

    @SuppressLint("MissingPermission")
    fun declineOrEndCall() {
        if (notificationBridge.triggerCallNotificationAction(accept = false)) return
        if (!hasPermission(Manifest.permission.ANSWER_PHONE_CALLS)) return
        runCatching {
            @Suppress("DEPRECATION")
            telecomManager?.endCall()
        }.onFailure {
            Timber.w(it, "TelecomManager.endCall failed")
        }
    }

    private fun handleCallState(state: Int, number: String = "") {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                activeCallStartMs = 0L
                _signals.tryEmit(
                    IslandSignal.Upsert(
                        event = IslandEvent.Call(
                            id = CALL_EVENT_ID,
                            callerName = number.ifBlank { "Incoming Call" },
                            callerNumber = number,
                            state = CallState.RINGING,
                            canAnswer = hasPermission(Manifest.permission.ANSWER_PHONE_CALLS)
                        ),
                        autoExpand = true
                    )
                )
            }
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                if (activeCallStartMs == 0L) activeCallStartMs = System.currentTimeMillis()
                _signals.tryEmit(
                    IslandSignal.Upsert(
                        event = IslandEvent.Call(
                            id = CALL_EVENT_ID,
                            callerName = number.ifBlank { "Active Call" },
                            callerNumber = number,
                            state = CallState.ACTIVE,
                            startedAtElapsedMs = activeCallStartMs,
                            canAnswer = false
                        ),
                        autoExpand = false
                    )
                )
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                activeCallStartMs = 0L
                _signals.tryEmit(IslandSignal.Remove(CALL_EVENT_ID))
            }
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val CALL_EVENT_ID = "telephony_call"
    }
}
