package com.example.feature.battery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandSignal
import com.example.feature.IslandFeatureModule
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Event-driven Charging and Low Battery monitor (zero polling).
 */
@Singleton
class BatteryFeatureModule @Inject constructor(
    @ApplicationContext private val context: Context
) : IslandFeatureModule {

    private val _signals = MutableSharedFlow<IslandSignal>(extraBufferCapacity = 16)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    private var registered = false
    private var lastChargingState: Boolean? = null
    private var lastLowBatteryAlerted = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> emitBatterySnapshot(forceShow = true, lowAlert = false)
                Intent.ACTION_POWER_DISCONNECTED -> {
                    lastChargingState = false
                    _signals.tryEmit(IslandSignal.Remove(BATTERY_EVENT_ID))
                }
                Intent.ACTION_BATTERY_LOW -> emitBatterySnapshot(forceShow = true, lowAlert = true)
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val pct = if (level >= 0) (level * 100) / scale else return
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL

                    if (lastChargingState != null && lastChargingState != isCharging && isCharging) {
                        emitBatterySnapshot(forceShow = true, lowAlert = false)
                    } else if (!isCharging && pct <= 15 && !lastLowBatteryAlerted) {
                        lastLowBatteryAlerted = true
                        emitBatterySnapshot(forceShow = true, lowAlert = true)
                    } else if (pct > 20) {
                        lastLowBatteryAlerted = false
                    }
                    lastChargingState = isCharging
                }
            }
        }
    }

    override fun start() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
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

    fun emitBatterySnapshot(forceShow: Boolean = true, lowAlert: Boolean = false) {
        if (!forceShow) return
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 50) ?: 50
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val pct = ((level * 100) / scale).coerceIn(0, 100)
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0

        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL || plugged > 0

        val bm = context.getSystemService(BatteryManager::class.java)
        val currentUa = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        val watts = if (voltageMv > 0 && currentUa != 0 && currentUa != Int.MIN_VALUE) {
            val w = (voltageMv / 1000.0) * (abs(currentUa) / 1_000_000.0)
            if (w in 1.0..150.0) String.format("%.1fW", w) else ""
        } else ""
        val isFast = isCharging && (watts.removeSuffix("W").toDoubleOrNull()?.let { it >= 15.0 } == true)

        _signals.tryEmit(
            IslandSignal.Upsert(
                event = IslandEvent.Charging(
                    id = BATTERY_EVENT_ID,
                    levelPercent = pct,
                    isCharging = isCharging,
                    isFastCharging = isFast,
                    isLowBattery = lowAlert || (!isCharging && pct <= 15),
                    powerWattsEstimate = when {
                        watts.isNotBlank() && isCharging -> "USB-PD • $watts"
                        plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Charging"
                        plugged == BatteryManager.BATTERY_PLUGGED_AC -> "AC Power"
                        plugged == BatteryManager.BATTERY_PLUGGED_USB -> "USB Power"
                        else -> "On Battery"
                    }
                ),
                autoExpand = true
            )
        )
    }

    companion object {
        const val BATTERY_EVENT_ID = "battery_status"
    }
}
