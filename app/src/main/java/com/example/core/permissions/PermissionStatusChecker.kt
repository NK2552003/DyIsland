package com.example.core.permissions

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.feature.notifications.IslandNotificationListenerService
import com.example.overlay.IslandAccessibilityService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class PermissionSnapshot(
    val accessibilityEnabled: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val dndPolicyGranted: Boolean = false,
    val postNotificationsGranted: Boolean = false,
    val bluetoothConnectGranted: Boolean = false,
    val phoneStateGranted: Boolean = false,
    val answerCallsGranted: Boolean = false,
    val recordAudioGranted: Boolean = false
) {
    val corePermissionsReady: Boolean
        get() = accessibilityEnabled && notificationListenerEnabled
}

@Singleton
class PermissionStatusChecker @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun checkAll(): PermissionSnapshot {
        return PermissionSnapshot(
            accessibilityEnabled = isAccessibilityServiceEnabled(),
            notificationListenerEnabled = isNotificationListenerEnabled(),
            batteryOptimizationIgnored = isIgnoringBatteryOptimizations(),
            dndPolicyGranted = isDndPolicyGranted(),
            postNotificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasRuntime(Manifest.permission.POST_NOTIFICATIONS)
            } else true,
            bluetoothConnectGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                hasRuntime(Manifest.permission.BLUETOOTH_CONNECT)
            } else true,
            phoneStateGranted = hasRuntime(Manifest.permission.READ_PHONE_STATE),
            answerCallsGranted = hasRuntime(Manifest.permission.ANSWER_PHONE_CALLS),
            recordAudioGranted = hasRuntime(Manifest.permission.RECORD_AUDIO)
        )
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(context, IslandAccessibilityService::class.java).flattenToString()
        val shortExpected = ComponentName(context, IslandAccessibilityService::class.java).flattenToShortString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabled.split(':').any { entry ->
            entry.equals(expected, ignoreCase = true) || entry.equals(shortExpected, ignoreCase = true)
        }
    }

    fun isNotificationListenerEnabled(): Boolean {
        val expected = ComponentName(context, IslandNotificationListenerService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isDndPolicyGranted(): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    fun accessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun notificationListenerSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    @SuppressLint("BatteryLife")
    fun batteryOptimizationIntent(): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun dndPolicySettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun hasRuntime(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
