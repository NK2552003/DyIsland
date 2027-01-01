package com.example.core.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IslandHaptics @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    }

    fun tick(enabled: Boolean) {
        if (!enabled) return
        vibrateEffect(VibrationEffect.EFFECT_TICK, 12L, 90)
    }

    fun click(enabled: Boolean) {
        if (!enabled) return
        vibrateEffect(VibrationEffect.EFFECT_CLICK, 18L, 140)
    }

    fun heavyClick(enabled: Boolean) {
        if (!enabled) return
        vibrateEffect(VibrationEffect.EFFECT_HEAVY_CLICK, 26L, 200)
    }

    private fun vibrateEffect(predefinedId: Int, fallbackMs: Long, fallbackAmp: Int) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            val effect = VibrationEffect.createPredefined(predefinedId)
            vib.vibrate(effect)
        }.onFailure {
            runCatching {
                vib.vibrate(VibrationEffect.createOneShot(fallbackMs, fallbackAmp))
            }
        }
    }
}
