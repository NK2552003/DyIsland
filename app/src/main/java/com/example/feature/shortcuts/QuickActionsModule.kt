package com.example.feature.shortcuts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.compose.runtime.Immutable
import com.example.core.memory.BitmapCacheManager
import com.example.data.preferences.IslandSettingsRepository
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandSignal
import com.example.domain.model.QuickShortcutItem
import com.example.domain.statemachine.IslandStateMachine
import com.example.feature.IslandFeatureModule
import com.example.feature.system.RingerFlashlightModule
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class InstalledAppEntry(
    val packageName: String,
    val label: String,
    val iconCacheKey: String
)

/**
 * Queries launchable apps via Play-compliant <queries> MAIN/LAUNCHER intent filter,
 * monitors live app installs, updates, and uninstalls to auto-sync app lists, icons,
 * shortcuts, notification filters, and active Island states.
 */
@Singleton
class QuickActionsModule @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bitmapCache: BitmapCacheManager,
    private val stateMachine: IslandStateMachine,
    private val settingsRepository: IslandSettingsRepository,
    private val ringerFlashlight: RingerFlashlightModule,
    private val voiceRecorder: com.example.feature.recording.VoiceRecorderModule,
    private val screenRecorder: com.example.feature.recording.ScreenRecordController
) : IslandFeatureModule {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _signals = MutableSharedFlow<IslandSignal>(extraBufferCapacity = 16)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    private val _installedApps = MutableStateFlow<ImmutableList<InstalledAppEntry>>(persistentListOf())
    val installedApps: StateFlow<ImmutableList<InstalledAppEntry>> = _installedApps.asStateFlow()

    private var isPackageReceiverRegistered = false

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val pkg = intent.data?.schemeSpecificPart.orEmpty()
            val isReplacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)

            Timber.d("Package change detected: action=%s pkg=%s replacing=%b", action, pkg, isReplacing)
            scope.launch {
                if (pkg.isNotBlank()) {
                    bitmapCache.evictPackage(pkg)
                }
                if (action == Intent.ACTION_PACKAGE_REMOVED && !isReplacing && pkg.isNotBlank()) {
                    handlePackageUninstalled(pkg)
                }
                refreshInstalledApps()
                // If Quick Actions hub is currently visible, refresh its shortcuts live
                if (stateMachine.state.value.activeEvents.any { it is IslandEvent.QuickActions }) {
                    openQuickActionsHub(autoExpand = false)
                }
            }
        }
    }

    override fun start() {
        registerPackageReceiver()
        scope.launch { refreshInstalledApps() }
    }

    override fun stop() {
        if (isPackageReceiverRegistered) {
            runCatching { context.unregisterReceiver(packageChangeReceiver) }
            isPackageReceiverRegistered = false
        }
    }

    fun ensureMonitoring() {
        registerPackageReceiver()
        if (_installedApps.value.isEmpty()) {
            scope.launch { refreshInstalledApps() }
        }
    }

    private fun registerPackageReceiver() {
        if (isPackageReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(packageChangeReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(packageChangeReceiver, filter)
            }
            isPackageReceiverRegistered = true
        }.onFailure {
            Timber.w(it, "Unable to register package change receiver")
        }
    }

    private suspend fun handlePackageUninstalled(packageName: String) {
        stateMachine.removeEventsForPackage(packageName)
        settingsRepository.updateConfig { cfg ->
            val cleanedShortcuts = cfg.quickShortcutPackages.filterNot { it == packageName }
            val cleanedBlocked = cfg.blockedNotificationPackages - packageName
            if (cleanedShortcuts.size != cfg.quickShortcutPackages.size ||
                cleanedBlocked.size != cfg.blockedNotificationPackages.size
            ) {
                cfg.copy(
                    quickShortcutPackages = cleanedShortcuts,
                    blockedNotificationPackages = cleanedBlocked
                )
            } else {
                cfg
            }
        }
    }

    suspend fun refreshInstalledApps(): ImmutableList<InstalledAppEntry> {
        val loaded = loadLaunchableApps().toImmutableList()
        _installedApps.value = loaded
        return loaded
    }

    suspend fun loadLaunchableApps(): List<InstalledAppEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(mainIntent, 0)
            resolved
                .distinctBy { it.activityInfo.packageName }
                .filter { it.activityInfo.packageName != context.packageName }
                .map { info ->
                    val pkg = info.activityInfo.packageName
                    val label = info.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg }
                    val key = "app_icon_$pkg"
                    if (bitmapCache.getBitmap(key) == null) {
                        runCatching {
                            bitmapCache.putDrawable(key, info.loadIcon(pm), BitmapCacheManager.DEFAULT_ICON_SIZE_PX)
                        }
                    }
                    InstalledAppEntry(packageName = pkg, label = label, iconCacheKey = key)
                }
                .sortedBy { it.label.lowercase() }
        }.onFailure {
            Timber.w(it, "Failed to query launchable apps")
        }.getOrDefault(emptyList())
    }

    fun openQuickActionsHub(autoExpand: Boolean = true) {
        val cfg = stateMachine.state.value.config
        val selectedPkgs = cfg.quickShortcutPackages
        val shortcuts = selectedPkgs.mapNotNull { pkg ->
            runCatching {
                val pm = context.packageManager
                val appInfo = pm.getApplicationInfo(pkg, 0)
                val label = pm.getApplicationLabel(appInfo).toString()
                val key = "app_icon_$pkg"
                if (bitmapCache.getBitmap(key) == null) {
                    bitmapCache.putDrawable(key, pm.getApplicationIcon(appInfo), BitmapCacheManager.DEFAULT_ICON_SIZE_PX)
                }
                QuickShortcutItem(packageName = pkg, label = label, iconCacheKey = key)
            }.getOrNull()
        }.toImmutableList()

        val tools = cfg.favoriteTrayTools
            .ifEmpty { com.example.domain.model.IslandConfig.defaultFavoriteTrayTools() }
            .toImmutableList()

        _signals.tryEmit(
            IslandSignal.Upsert(
                event = IslandEvent.QuickActions(
                    isFlashlightOn = ringerFlashlight.isFlashlightOn,
                    isVoiceRecording = voiceRecorder.isRecording,
                    isScreenRecording = screenRecorder.isRecording,
                    ringerStatus = ringerFlashlight.currentRingerStatus(),
                    favoriteTools = tools,
                    shortcuts = shortcuts
                ),
                autoExpand = autoExpand
            )
        )
    }
}
