package com.example.feature.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandSignal
import com.example.feature.IslandFeatureModule
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Event-driven Bluetooth device connection and battery indicator module.
 * Gracefully enforces BLUETOOTH_CONNECT on Android 12+.
 */
@Singleton
class BluetoothFeatureModule @Inject constructor(
    @ApplicationContext private val context: Context
) : IslandFeatureModule {

    private val _signals = MutableSharedFlow<IslandSignal>(extraBufferCapacity = 16)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (!hasBluetoothConnectPermission()) return

            val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            val deviceName = runCatching { device?.name }.getOrNull().orEmpty().ifBlank { "Bluetooth Audio" }
            val battery = extractBatteryLevel(device, intent)

            when (action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    _signals.tryEmit(
                        IslandSignal.Upsert(
                            event = IslandEvent.Bluetooth(
                                id = BT_EVENT_ID,
                                deviceName = deviceName,
                                batteryPercent = battery,
                                isConnected = true
                            ),
                            autoExpand = true
                        )
                    )
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    _signals.tryEmit(
                        IslandSignal.Upsert(
                            event = IslandEvent.Bluetooth(
                                id = BT_EVENT_ID,
                                deviceName = deviceName,
                                batteryPercent = null,
                                isConnected = false,
                                autoCollapseMs = 3000L
                            ),
                            autoExpand = false
                        )
                    )
                }
            }
        }
    }

    override fun start() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        registered = true
    }

    override fun stop() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    private fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun extractBatteryLevel(device: BluetoothDevice?, intent: Intent): Int? {
        val fromExtra = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
        if (fromExtra in 0..100) return fromExtra
        if (device == null) return null
        return runCatching {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val level = method.invoke(device) as? Int ?: -1
            level.takeIf { it in 0..100 }
        }.onFailure {
            Timber.v("Bluetooth battery metadata unavailable on this OEM")
        }.getOrNull()
    }

    companion object {
        const val BT_EVENT_ID = "bluetooth_device"
    }
}
