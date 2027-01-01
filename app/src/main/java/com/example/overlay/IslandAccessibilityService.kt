package com.example.overlay

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.core.cutout.CutoutDetector
import com.example.core.haptics.IslandHaptics
import com.example.core.memory.BitmapCacheManager
import com.example.domain.model.CameraPlacementMode
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandMode
import com.example.domain.model.IslandUiState
import com.example.domain.statemachine.IslandStateMachine
import com.example.feature.IslandFeatureCoordinator
import com.example.overlay.ui.IslandOverlayRoot
import com.example.overlay.ui.IslandSizing
import com.example.ui.theme.IslandTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Production AccessibilityService hosting TYPE_ACCESSIBILITY_OVERLAY Dynamic Island.
 * - Dynamically resizes the touchable WindowManager bounds to the pill so outer touches pass through.
 * - Auto-collapses expanded views smoothly on outside touch (ACTION_OUTSIDE) or back press.
 * - Claims keyboard focus (clears FLAG_NOT_FOCUSABLE) ONLY during inline reply, then releases immediately.
 * - Handles multi-display DPI, fontScale, rotation, fullscreen apps, foldables, screen on/off, and onTrimMemory.
 */
@AndroidEntryPoint
class IslandAccessibilityService : AccessibilityService() {

    @Inject lateinit var stateMachine: IslandStateMachine
    @Inject lateinit var actionBridge: IslandActionBridge
    @Inject lateinit var cutoutDetector: CutoutDetector
    @Inject lateinit var bitmapCacheManager: BitmapCacheManager
    @Inject lateinit var haptics: IslandHaptics
    @Inject lateinit var featureCoordinator: IslandFeatureCoordinator
    @Inject lateinit var accessibilityActionsBridge: com.example.system.AccessibilityActionsBridge

    private var windowManager: WindowManager? = null
    private var displayManager: DisplayManager? = null
    private var overlayContainer: android.widget.FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var serviceScope: CoroutineScope? = null
    private var isScreenReceiverRegistered = false
    private var isDisplayListenerRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    stateMachine.setScreenOn(false)
                    lifecycleOwner?.onPause()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    lifecycleOwner?.onResume()
                    stateMachine.setScreenOn(true)
                    refreshCutoutGeometry()
                }
            }
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshCutoutGeometry()
        override fun onDisplayRemoved(displayId: Int) = refreshCutoutGeometry()
        override fun onDisplayChanged(displayId: Int) = refreshCutoutGeometry()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Timber.i("IslandAccessibilityService connected")
        windowManager = getSystemService(WindowManager::class.java)
        displayManager = getSystemService(DisplayManager::class.java)
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        registerSystemListeners()
        accessibilityActionsBridge.attach { action -> performGlobalAction(action) }
        featureCoordinator.start()
        stateMachine.setServiceConnectionStatus(overlayConnected = true)
        refreshCutoutGeometry()
        attachOverlayWindow()
        observeWindowSizing()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            detectFullscreenWindow()
        }
    }

    override fun onInterrupt() {
        Timber.w("IslandAccessibilityService interrupted")
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshCutoutGeometry()
        updateWindowLayout(stateMachine.state.value)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        bitmapCacheManager.onTrimMemory(level)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun registerSystemListeners() {
        if (!isScreenReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(screenReceiver, filter)
            }
            isScreenReceiverRegistered = true
        }
        if (!isDisplayListenerRegistered) {
            displayManager?.registerDisplayListener(displayListener, null)
            isDisplayListenerRegistered = true
        }
    }

    private fun attachOverlayWindow() {
        if (overlayContainer != null) return
        val wm = windowManager ?: return

        val owner = OverlayLifecycleOwner().apply {
            onCreate()
            onStart()
            onResume()
        }
        lifecycleOwner = owner

        val params = createBaseLayoutParams()
        layoutParams = params

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                val uiState by stateMachine.state.collectAsState()
                IslandTheme(
                    darkTheme = true,
                    dynamicColor = uiState.config.useDynamicAppColors
                ) {
                    IslandOverlayRoot(
                        state = uiState,
                        bitmapCache = bitmapCacheManager,
                        haptics = haptics,
                        availableWidthDp = uiState.cutout.screenWidthDp,
                        onGesture = { actionBridge.handleGesture(it) },
                        onCommand = { actionBridge.send(it) },
                        onInlineReplyFocusChanged = { focused, eventId ->
                            stateMachine.setInlineReplyActive(focused, eventId)
                        },
                        onSelectEvent = { eventId ->
                            stateMachine.expand(eventId)
                        },
                        onCollapse = { stateMachine.collapse() }
                    )
                }
            }
        }

        val hostContainer = object : android.widget.FrameLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    if (stateMachine.onBackPressed()) {
                        return true
                    }
                }
                return super.dispatchKeyEvent(event)
            }

            override fun onTouchEvent(event: MotionEvent?): Boolean {
                if (event?.action == MotionEvent.ACTION_OUTSIDE) {
                    stateMachine.onOutsideTouch()
                    return true
                }
                return super.onTouchEvent(event)
            }
        }.apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(
                composeView,
                android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        runCatching {
            wm.addView(hostContainer, params)
            overlayContainer = hostContainer
            hostContainer.setOnApplyWindowInsetsListener { _, insets ->
                stateMachine.updateCutout(cutoutDetector.detect(insets))
                insets
            }
        }.onFailure {
            Timber.e(it, "Failed to attach TYPE_ACCESSIBILITY_OVERLAY window")
        }
    }

    private fun observeWindowSizing() {
        serviceScope?.launch {
            stateMachine.state.collectLatest { uiState ->
                updateWindowLayout(uiState)
            }
        }
    }

    private fun updateWindowLayout(uiState: IslandUiState) {
        val wm = windowManager ?: return
        val view = overlayContainer ?: return
        val params = layoutParams ?: return
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val fontScale = resources.configuration.fontScale.coerceIn(0.85f, 1.45f)

        val cfg = uiState.config
        val cutout = uiState.cutout
        val attachedNotch = uiState.useAttachedNotch
        val isAutoPlacement = cfg.autoDetectNotch && cfg.cameraPlacementMode == CameraPlacementMode.AUTO
        val isNotificationSneakPeek = uiState.mode == IslandMode.Compact &&
            uiState.primaryEvent is IslandEvent.Notification

        val screenWidthDp = cutout.screenWidthDp
        val contentWidthDp = IslandSizing.totalContentWidthDp(uiState, screenWidthDp, fontScale)
        val heightDp = IslandSizing.targetHeightDp(uiState, fontScale)
        val sideMarginDp = IslandSizing.sideMarginDp(uiState)
        val horizontalBufferDp = if (uiState.mode == IslandMode.Hidden) 0f else IslandSizing.SPRING_OVERSHOOT_PADDING_DP * 2f
        val maxWindowWidthDp = (screenWidthDp - (sideMarginDp - IslandSizing.SPRING_OVERSHOOT_PADDING_DP).coerceAtLeast(0f) * 2f)
            .coerceAtMost(screenWidthDp)
        val widthDp = (contentWidthDp + horizontalBufferDp).coerceAtMost(maxWindowWidthDp)

        val padV = when {
            uiState.mode == IslandMode.Hidden -> 0
            attachedNotch -> (10 * density).roundToInt()
            else -> (14 * density).roundToInt()
        }
        params.width = if (uiState.mode == IslandMode.Hidden) {
            1
        } else {
            (widthDp * density).roundToInt().coerceAtMost(cutout.screenWidthPx)
        }
        params.height = if (uiState.mode == IslandMode.Hidden) 1 else (heightDp * density).roundToInt() + padV

        // Clean, non-contradicting horizontal & vertical positioning for Auto vs Manual modes
        val baseCenterOffsetPx = if (isAutoPlacement && !attachedNotch && cutout.hasCutout) {
            cutout.centerOffsetXPx
        } else {
            0
        }
        val manualOffsetXPx = if (isAutoPlacement) 0 else (cfg.horizontalOffsetDp * density).roundToInt()

        params.x = when {
            uiState.mode == IslandMode.Expanded || isNotificationSneakPeek -> 0
            attachedNotch -> manualOffsetXPx
            else -> baseCenterOffsetPx + manualOffsetXPx
        }

        val minFloatingTopPx = (8 * density).roundToInt()
        params.y = when {
            attachedNotch -> 0
            isAutoPlacement && cutout.hasCutout -> cutout.topPx.coerceAtLeast(minFloatingTopPx)
            else -> (cfg.verticalOffsetDp * density).roundToInt().coerceAtLeast(minFloatingTopPx)
        }

        val baseFlags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        params.flags = when {
            uiState.mode == IslandMode.Hidden -> {
                baseFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            uiState.isInlineReplyActive -> {
                baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            }
            else -> {
                baseFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            }
        }

        params.softInputMode = if (uiState.isInlineReplyActive) {
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        } else {
            WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED
        }

        runCatching {
            wm.updateViewLayout(view, params)
        }.onFailure {
            Timber.w(it, "Unable to update overlay WindowManager layout")
        }
    }

    private fun createBaseLayoutParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun refreshCutoutGeometry() {
        val insets = overlayContainer?.rootWindowInsets
        stateMachine.updateCutout(cutoutDetector.detect(insets))
    }

    private fun detectFullscreenWindow() {
        val currentWindows = runCatching { windows }.getOrNull() ?: return
        val hasStatusBar = currentWindows.any { win ->
            win.type == AccessibilityWindowInfo.TYPE_SYSTEM &&
                win.title?.toString()?.contains("status", ignoreCase = true) == true
        }
        val cutout = stateMachine.state.value.cutout
        val hasFullAppWindow = currentWindows.any { win ->
            if (win.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                val rect = android.graphics.Rect()
                win.getBoundsInScreen(rect)
                rect.top <= 0 && rect.height() >= cutout.screenHeightPx - 8 && !hasStatusBar
            } else false
        }
        val anySystemBarVisible = currentWindows.any { it.type == AccessibilityWindowInfo.TYPE_SYSTEM }
        stateMachine.setFullscreenApp(hasFullAppWindow && !anySystemBarVisible)
    }

    private fun teardown() {
        Timber.i("IslandAccessibilityService tearing down")
        accessibilityActionsBridge.attach(null)
        stateMachine.setServiceConnectionStatus(overlayConnected = false)
        serviceScope?.cancel()
        serviceScope = null

        if (isScreenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            isScreenReceiverRegistered = false
        }
        if (isDisplayListenerRegistered) {
            runCatching { displayManager?.unregisterDisplayListener(displayListener) }
            isDisplayListenerRegistered = false
        }

        overlayContainer?.let { view ->
            runCatching { windowManager?.removeViewImmediate(view) }
        }
        overlayContainer = null
        layoutParams = null

        lifecycleOwner?.onPause()
        lifecycleOwner?.onStop()
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
    }
}
