package com.example.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.feature.IslandFeatureCoordinator
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

/**
 * Lightweight START_STICKY foreground service using a silent IMPORTANCE_MIN channel
 * so Island's Accessibility overlay and live controllers stay active even after
 * the user swipes the main app away from Recents.
 */
@AndroidEntryPoint
class IslandKeepAliveService : Service() {

    @Inject lateinit var featureCoordinator: IslandFeatureCoordinator

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        featureCoordinator.start()
        val notification = buildSilentNotification()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            Timber.w(it, "Unable to promote IslandKeepAliveService to foreground")
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Timber.d("App task swiped from Recents — IslandKeepAliveService keeping overlay alive")
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Island Always-On Engine",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Keeps Dynamic Island running cleanly after closing the app."
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildSilentNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Island Active")
            .setContentText("Dynamic Island stays active in the background")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "island_keep_alive"
        private const val NOTIFICATION_ID = 4102
        private const val ACTION_STOP = "com.example.action.STOP_KEEP_ALIVE"

        fun sync(context: Context, enabled: Boolean) {
            val appCtx = context.applicationContext
            if (enabled) {
                runCatching {
                    val intent = Intent(appCtx, IslandKeepAliveService::class.java)
                    ContextCompat.startForegroundService(appCtx, intent)
                }.onFailure {
                    Timber.w(it, "Could not start IslandKeepAliveService (background restriction)")
                }
            } else {
                runCatching {
                    val intent = Intent(appCtx, IslandKeepAliveService::class.java).apply {
                        action = ACTION_STOP
                    }
                    appCtx.stopService(intent)
                }
            }
        }
    }
}
