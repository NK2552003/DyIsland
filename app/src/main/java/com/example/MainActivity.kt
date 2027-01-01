package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.metrics.performance.JankStats
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.IslandViewModel
import com.example.ui.navigation.DesignRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.ModulesRoute
import com.example.ui.navigation.OnboardingRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.StudioRoute
import com.example.ui.screens.DesignCustomizeScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ModulesScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.IslandTheme
import com.example.ui.theme.MonoDockSurface
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber

private data class NavTabItem(
    val route: Any,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: IslandViewModel by viewModels()
    private var jankStats: JankStats? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { !viewModel.isConfigLoaded.value }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        runCatching {
            jankStats = JankStats.createAndTrack(window) { frameData ->
                viewModel.recordJankFrame(frameData.isJank)
            }
        }.onFailure {
            Timber.v(it, "JankStats unavailable in current runtime environment")
        }

        setContent {
            val uiState by viewModel.islandState.collectAsStateWithLifecycle()
            IslandTheme(
                darkTheme = true,
                dynamicColor = uiState.config.useDynamicAppColors
            ) {
                IslandAppShell(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        jankStats?.isTrackingEnabled = true
        viewModel.refreshSystemStatus()
    }

    override fun onPause() {
        jankStats?.isTrackingEnabled = false
        super.onPause()
    }
}

@Composable
private fun IslandAppShell(viewModel: IslandViewModel) {
    val navController = rememberNavController()
    val isConfigLoaded by viewModel.isConfigLoaded.collectAsStateWithLifecycle()
    val uiState by viewModel.islandState.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val historyQuery by viewModel.historyQuery.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val perfHud by viewModel.perfHud.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSystemStatus()
    }

    // Wait for initial DataStore config before mounting NavHost so first-launch Onboarding
    // is never skipped or flickered by an async DataStore emission.
    if (!isConfigLoaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        return
    }

    val navTabs = remember {
        listOf(
            NavTabItem(StudioRoute, R.string.nav_home, Icons.Rounded.AutoAwesome, "nav_studio"),
            NavTabItem(ModulesRoute, R.string.nav_features, Icons.Rounded.Widgets, "nav_modules"),
            NavTabItem(DesignRoute, R.string.nav_customize, Icons.Rounded.Palette, "nav_design"),
            NavTabItem(HistoryRoute, R.string.nav_history, Icons.Rounded.History, "nav_history"),
            NavTabItem(SettingsRoute, R.string.nav_settings, Icons.Rounded.Settings, "nav_settings")
        )
    }

    val startDestination: Any = remember {
        if (uiState.config.onboardingCompleted) StudioRoute else OnboardingRoute
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isOnboarding = currentDestination?.hasRoute(OnboardingRoute::class)
        ?: (startDestination == OnboardingRoute)

    val navigateToTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = if (!isOnboarding && !useNavRail) 84.dp else 12.dp)
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (!isOnboarding && useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.statusBarsPadding()
                        ) {
                            navTabs.forEach { tab ->
                                val selected = currentDestination?.hasRoute(tab.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                    alwaysShowLabel = false,
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable<OnboardingRoute> {
                            OnboardingScreen(
                                permissions = permissions,
                                permissionChecker = viewModel.permissionIntents(),
                                onRefreshPermissions = { viewModel.refreshSystemStatus() },
                                onComplete = {
                                    viewModel.completeOnboarding()
                                    navController.navigate(StudioRoute) {
                                        popUpTo(OnboardingRoute) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<StudioRoute> {
                            StudioHomeScreen(
                                uiState = uiState,
                                permissions = permissions,
                                perfHud = perfHud,
                                bitmapCache = viewModel.bitmapCache,
                                haptics = viewModel.haptics,
                                permissionChecker = viewModel.permissionIntents(),
                                onToggleMaster = { enabled ->
                                    viewModel.updateConfig { it.copy(masterEnabled = enabled) }
                                },
                                onGesture = { viewModel.actionBridge.handleGesture(it) },
                                onCommand = { viewModel.actionBridge.send(it) },
                                onInlineReplyFocusChanged = { focused, id ->
                                    viewModel.onInlineReplyFocusChanged(focused, id)
                                },
                                onSelectEvent = { viewModel.onSelectOverlayEvent(it) },
                                onCollapse = { viewModel.onCollapseOverlay() },
                                onTogglePreviewExpand = { viewModel.togglePreviewExpand() },
                                onStartTimer = { mins -> viewModel.startRealTimer(mins) },
                                onToggleStopwatch = { viewModel.toggleRealStopwatch() },
                                onToggleFlashlight = { viewModel.toggleRealFlashlight() },
                                onCycleRinger = { viewModel.cycleRealRinger() },
                                onCheckBattery = { viewModel.inspectRealBattery() },
                                onOpenQuickHub = { viewModel.openRealQuickActions() }
                            )
                        }

                        composable<ModulesRoute> {
                            ModulesScreen(
                                config = uiState.config,
                                installedApps = installedApps,
                                bitmapCache = viewModel.bitmapCache,
                                onUpdateConfig = { viewModel.updateConfig(it) },
                                onToggleBlockedApp = { viewModel.toggleBlockedNotificationPackage(it) },
                                onToggleShortcutApp = { viewModel.toggleQuickShortcutPackage(it) },
                                onToggleFavoriteTrayTool = { viewModel.toggleFavoriteTrayTool(it) }
                            )
                        }

                        composable<DesignRoute> {
                            DesignCustomizeScreen(
                                config = uiState.config,
                                cutout = uiState.cutout,
                                onUpdateConfig = { viewModel.updateConfig(it) },
                                onSetAutoDetect = { viewModel.setAutoDetectNotch(it) },
                                onSetNotchShape = { viewModel.setNotchShape(it) },
                                onSetPlacementMode = { viewModel.setCameraPlacementMode(it) },
                                onSetIdlePillStyle = { viewModel.setIdlePillStyle(it) },
                                onSetBorderStyle = { viewModel.setBorderStyle(it) },
                                onSetVisualizerStyle = { viewModel.setVisualizerStyle(it) },
                                onSetGesture = { g, a -> viewModel.setGestureMapping(g, a) }
                            )
                        }

                        composable<HistoryRoute> {
                            HistoryScreen(
                                history = history,
                                query = historyQuery,
                                bitmapCache = viewModel.bitmapCache,
                                onQueryChange = { viewModel.setHistoryQuery(it) },
                                onDeleteItem = { viewModel.deleteHistoryItem(it) },
                                onPruneNow = { viewModel.pruneHistoryNow() },
                                onClearAll = { viewModel.clearHistory() }
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                config = uiState.config,
                                permissions = permissions,
                                permissionChecker = viewModel.permissionIntents(),
                                onUpdateConfig = { viewModel.updateConfig(it) },
                                onExportJson = { viewModel.exportBackupJson() },
                                onImportJson = { viewModel.importBackupJson(it) },
                                onResetDefaults = { viewModel.resetConfigDefaults() },
                                onOpenOnboarding = { navController.navigate(OnboardingRoute) }
                            )
                        }
                    }
                }

                // iOS 27 Bottom-First Icon-Only Monochrome Liquid-Glass Dock
                if (!isOnboarding && !useNavRail) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                                    )
                                )
                            )
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        FloatingMonochromeDock(
                            tabs = navTabs,
                            isSelected = { tab -> currentDestination?.hasRoute(tab.route::class) == true },
                            onSelect = { tab -> navigateToTab(tab.route) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingMonochromeDock(
    tabs: List<NavTabItem>,
    isSelected: (NavTabItem) -> Boolean,
    onSelect: (NavTabItem) -> Unit
) {
    val dockShape = RoundedCornerShape(34.dp)
    Surface(
        shape = dockShape,
        color = Color.Transparent,
        shadowElevation = 18.dp,
        modifier = Modifier
            .widthIn(max = 336.dp)
            .fillMaxWidth()
            .clip(dockShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        MonoDockSurface.copy(alpha = 0.92f),
                        Color(0xF509090B)
                    )
                )
            )
            .border(
                width = 0.85.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.28f),
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.04f)
                    )
                ),
                shape = dockShape
            )
            .testTag("floating_bottom_dock")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isTabSelected = isSelected(tab)
                val label = stringResource(tab.labelRes)
                val pillColor by animateColorAsState(
                    targetValue = if (isTabSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        Color.Transparent
                    },
                    label = "dock_pill_bg"
                )
                val pillBorderColor by animateColorAsState(
                    targetValue = if (isTabSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    } else {
                        Color.Transparent
                    },
                    label = "dock_pill_border"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isTabSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    },
                    label = "dock_icon_tint"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (isTabSelected) 1.12f else 0.96f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "dock_icon_scale"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(50.dp)
                        .clip(CircleShape)
                        .background(pillColor)
                        .border(
                            width = 0.65.dp,
                            color = pillBorderColor,
                            shape = CircleShape
                        )
                        .semantics {
                            contentDescription = label
                            selected = isTabSelected
                        }
                        .clickable(role = Role.Tab) { onSelect(tab) }
                        .testTag(tab.testTag)
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    )
                }
            }
        }
    }
}
