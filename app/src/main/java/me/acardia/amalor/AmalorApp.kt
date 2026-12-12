package me.acardia.amalor

import android.os.Build
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationItemIconPosition
import androidx.compose.material3.IconButton
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import io.github.libxposed.service.XposedService
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import me.acardia.amalor.ui.home.HomeScreen
import me.acardia.amalor.ui.config.ConfigScreen
import me.acardia.amalor.ui.config.SystemFrameworkScreen
import me.acardia.amalor.ui.config.SystemUiStyleScreen
import me.acardia.amalor.ui.config.ControlCenterScreen
import me.acardia.amalor.ui.config.StatusBarScreen
import me.acardia.amalor.ui.config.NetworkTypeIconScreen
import me.acardia.amalor.ui.config.SystemUiOtherScreen
import me.acardia.amalor.ui.config.BackGestureScreen
import me.acardia.amalor.ui.config.WeTypeScreen
import me.acardia.amalor.ui.config.WallpaperColorsScreen
import me.acardia.amalor.ui.config.AppThemeScreen
import me.acardia.amalor.ui.navigation.AmalorRoute
import me.acardia.amalor.ui.navigation.navigateTo
import me.acardia.amalor.ui.settings.SettingsScreen
import me.acardia.amalor.ui.settings.ThemeSettingsScreen
import me.acardia.amalor.ui.about.AboutScreen
import me.acardia.amalor.ui.about.OpenSourceLicenseScreen
import me.acardia.amalor.ui.animation.predictiveback.AmalorAospNavTransition
import me.acardia.amalor.ui.navigation.rememberMainPagerState
import top.yukonga.miuix.kmp.nav.core.NavController
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavCornerClipMode
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import kotlinx.serialization.Serializable

private enum class Page { HOME, CONFIG, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AmalorApp(
    themeSettings: AppThemeSettings,
    xposedService: XposedService? = null,
    onThemeSettingsChange: (AppThemeSettings) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { Page.entries.size })
    val mainPagerState = rememberMainPagerState(pagerState)
    LaunchedEffect(pagerState.currentPage) {
        mainPagerState.syncPage()
    }
    val selectedPage = mainPagerState.selectedPage
    var statusBarMode by rememberSaveable { mutableIntStateOf(0) }
    var networkBold by remember { mutableStateOf(false) }
    var networkFont by remember { mutableIntStateOf(NetworkTypeOptions.OFFICIAL) }
    var packageUpdateM3e by remember { mutableStateOf(false) }
    var otaCardCustomized by remember { mutableStateOf(false) }
    var nativeFeatures by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var batteryBodyFill by remember { mutableStateOf(BatteryOptions.DEFAULT_ENABLED) }
    var brightnessIconClipBypass by remember { mutableStateOf(BrightnessOptions.DEFAULT_ENABLED) }
    var tileAnimationsDisabled by remember { mutableStateOf(AnimationOptions.DEFAULT_DISABLED) }
    var logLevel by remember { mutableIntStateOf(LogOptions.INFO) }
    var launcherLanding by remember { mutableIntStateOf(0) }
    var launcherWidgets by remember { mutableStateOf(false) }
    var launcherColorfulDots by remember { mutableStateOf(false) }
    var weTypeFollowSystemFont by remember { mutableStateOf(false) }
    var wallpaperColors2025 by remember { mutableStateOf(false) }
    var appThemeOverrides by remember { mutableStateOf<Map<AppThemeTarget, Boolean>>(emptyMap()) }
    var statusBarMargins by remember { mutableStateOf(false) }
    var statusBarLeft by remember { mutableIntStateOf(0) }
    var statusBarRight by remember { mutableIntStateOf(0) }
    var networkPreferences by remember { mutableStateOf<android.content.SharedPreferences?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val localNetworkPreferences = remember(context) {
        context.getSharedPreferences("network_type_local", android.content.Context.MODE_PRIVATE)
    }
    fun saveNetworkOption(update: android.content.SharedPreferences.Editor.() -> Unit): Boolean {
        val saved = runCatching {
            localNetworkPreferences.edit().apply(update).putBoolean("pending_sync", true).commit()
        }.getOrDefault(false)
        if (saved && networkPreferences != null) {
            val synced = runCatching {
                networkPreferences!!.edit().apply {
                    NativeFeatureOptions.KEYS.forEach { putBoolean(it, localNetworkPreferences.getBoolean(it, false)) }
                    AppThemeTarget.entries.forEach { putBoolean(it.preferenceKey, localNetworkPreferences.getBoolean(it.preferenceKey, false)) }
                    StatusBarMarginOptions.copyTo(localNetworkPreferences, this)
                    LauncherIconOptions.copyTo(localNetworkPreferences, this)
                }
                    .putInt(STATUS_BAR_MODE_KEY, localNetworkPreferences.getInt(STATUS_BAR_MODE_KEY, 0))
                    .putBoolean(NetworkTypeOptions.BOLD, localNetworkPreferences.getBoolean(NetworkTypeOptions.BOLD, false))
                    .putInt(NetworkTypeOptions.FONT, localNetworkPreferences.getInt(NetworkTypeOptions.FONT, 0))
                    .putBoolean(PackageUpdateOptions.ENABLED, localNetworkPreferences.getBoolean(PackageUpdateOptions.ENABLED, false))
                    .putBoolean(OtaCardOptions.ENABLED, localNetworkPreferences.getBoolean(OtaCardOptions.ENABLED, false))
                    .putBoolean(BatteryOptions.ENABLED, localNetworkPreferences.getBoolean(BatteryOptions.ENABLED, BatteryOptions.DEFAULT_ENABLED))
                    .putBoolean(BrightnessOptions.ENABLED, localNetworkPreferences.getBoolean(BrightnessOptions.ENABLED, BrightnessOptions.DEFAULT_ENABLED))
                    .putBoolean(AnimationOptions.DISABLE_TILE_ANIMATIONS, localNetworkPreferences.getBoolean(AnimationOptions.DISABLE_TILE_ANIMATIONS, AnimationOptions.DEFAULT_DISABLED))
                    .putInt(LogOptions.KEY, localNetworkPreferences.getInt(LogOptions.KEY, LogOptions.INFO))
                    .putInt(LauncherOptions.LANDING, localNetworkPreferences.getInt(LauncherOptions.LANDING, 0))
                    .putBoolean(WeTypeOptions.FOLLOW_SYSTEM_FONT, localNetworkPreferences.getBoolean(WeTypeOptions.FOLLOW_SYSTEM_FONT, false))
                    .putBoolean(WallpaperColorOptions.SPEC_2025, localNetworkPreferences.getBoolean(WallpaperColorOptions.SPEC_2025, false))
                    .commit()
            }.getOrDefault(false)
            if (synced) localNetworkPreferences.edit().putBoolean("pending_sync", false).apply()
        }
        if (!saved) android.widget.Toast.makeText(context, R.string.config_save_failed, android.widget.Toast.LENGTH_SHORT).show()
        return saved
    }
    LaunchedEffect(xposedService) {
        networkPreferences = null
        statusBarMode = localNetworkPreferences.getInt(STATUS_BAR_MODE_KEY, 0).coerceIn(0, 3)
        networkBold = localNetworkPreferences.getBoolean(NetworkTypeOptions.BOLD, false)
        networkFont = NetworkTypeOptions.supportedFont(localNetworkPreferences.getInt(NetworkTypeOptions.FONT, 0))
        packageUpdateM3e = localNetworkPreferences.getBoolean(PackageUpdateOptions.ENABLED, false)
        otaCardCustomized = localNetworkPreferences.getBoolean(OtaCardOptions.ENABLED, false)
        nativeFeatures = NativeFeatureOptions.KEYS.associateWith { localNetworkPreferences.getBoolean(it, false) }
        appThemeOverrides = AppThemeTarget.entries.associateWith { localNetworkPreferences.getBoolean(it.preferenceKey, false) }
        batteryBodyFill = localNetworkPreferences.getBoolean(BatteryOptions.ENABLED, BatteryOptions.DEFAULT_ENABLED)
        brightnessIconClipBypass = localNetworkPreferences.getBoolean(BrightnessOptions.ENABLED, BrightnessOptions.DEFAULT_ENABLED)
        tileAnimationsDisabled = localNetworkPreferences.getBoolean(AnimationOptions.DISABLE_TILE_ANIMATIONS, AnimationOptions.DEFAULT_DISABLED)
        logLevel = localNetworkPreferences.getInt(LogOptions.KEY, LogOptions.INFO).coerceIn(0, 2)
        launcherLanding = localNetworkPreferences.getInt(LauncherOptions.LANDING, 0).coerceIn(0, 10)
        launcherWidgets = localNetworkPreferences.getBoolean(LauncherIconOptions.WIDGETS, false)
        launcherColorfulDots = localNetworkPreferences.getBoolean(LauncherIconOptions.COLORFUL_DOTS, false)
        weTypeFollowSystemFont = localNetworkPreferences.getBoolean(WeTypeOptions.FOLLOW_SYSTEM_FONT, false)
        wallpaperColors2025 = localNetworkPreferences.getBoolean(WallpaperColorOptions.SPEC_2025, false)
        statusBarMargins = localNetworkPreferences.getBoolean(StatusBarMarginOptions.ENABLED, false)
        statusBarLeft = StatusBarMarginOptions.offset(localNetworkPreferences.getInt(StatusBarMarginOptions.LEFT, 0))
        statusBarRight = StatusBarMarginOptions.offset(localNetworkPreferences.getInt(StatusBarMarginOptions.RIGHT, 0))
        xposedService?.let { service ->
            val preferences = runCatching { service.getRemotePreferences(STATUS_BAR_PREFERENCES_GROUP) }
                .getOrNull() ?: return@let
            if (localNetworkPreferences.getBoolean("pending_sync", false)) {
                val synced = runCatching {
                    preferences.edit().apply {
                        NativeFeatureOptions.KEYS.forEach { putBoolean(it, nativeFeatures[it] == true) }
                        AppThemeTarget.entries.forEach { putBoolean(it.preferenceKey, appThemeOverrides[it] == true) }
                        StatusBarMarginOptions.copyTo(localNetworkPreferences, this)
                        LauncherIconOptions.copyTo(localNetworkPreferences, this)
                    }.putInt(STATUS_BAR_MODE_KEY, statusBarMode)
                        .putBoolean(NetworkTypeOptions.BOLD, networkBold)
                        .putInt(NetworkTypeOptions.FONT, networkFont)
                        .putBoolean(PackageUpdateOptions.ENABLED, packageUpdateM3e)
                        .putBoolean(OtaCardOptions.ENABLED, otaCardCustomized)
                        .putBoolean(BatteryOptions.ENABLED, batteryBodyFill)
                        .putBoolean(BrightnessOptions.ENABLED, brightnessIconClipBypass)
                        .putBoolean(AnimationOptions.DISABLE_TILE_ANIMATIONS, tileAnimationsDisabled)
                        .putInt(LogOptions.KEY, logLevel)
                        .putInt(LauncherOptions.LANDING, launcherLanding)
                        .putBoolean(WeTypeOptions.FOLLOW_SYSTEM_FONT, weTypeFollowSystemFont)
                        .putBoolean(WallpaperColorOptions.SPEC_2025, wallpaperColors2025).commit()
                }.getOrDefault(false)
                if (!synced) return@let
                localNetworkPreferences.edit().putBoolean("pending_sync", false).apply()
            }
            statusBarMode = preferences
                .getInt(STATUS_BAR_MODE_KEY, 0)
                .coerceIn(0, 3)
            networkBold = preferences.getBoolean(NetworkTypeOptions.BOLD, false)
            networkFont = NetworkTypeOptions.supportedFont(preferences.getInt(NetworkTypeOptions.FONT, NetworkTypeOptions.OFFICIAL))
            packageUpdateM3e = preferences.getBoolean(PackageUpdateOptions.ENABLED, false)
            otaCardCustomized = preferences.getBoolean(OtaCardOptions.ENABLED, false)
            nativeFeatures = NativeFeatureOptions.KEYS.associateWith { preferences.getBoolean(it, false) }
            appThemeOverrides = AppThemeTarget.entries.associateWith { preferences.getBoolean(it.preferenceKey, false) }
            batteryBodyFill = preferences.getBoolean(BatteryOptions.ENABLED, BatteryOptions.DEFAULT_ENABLED)
            brightnessIconClipBypass = preferences.getBoolean(BrightnessOptions.ENABLED, BrightnessOptions.DEFAULT_ENABLED)
            tileAnimationsDisabled = preferences.getBoolean(AnimationOptions.DISABLE_TILE_ANIMATIONS, AnimationOptions.DEFAULT_DISABLED)
            logLevel = preferences.getInt(LogOptions.KEY, LogOptions.INFO).coerceIn(0, 2)
            launcherLanding = preferences.getInt(LauncherOptions.LANDING, 0).coerceIn(0, 10)
            launcherWidgets = preferences.getBoolean(LauncherIconOptions.WIDGETS, false)
            launcherColorfulDots = preferences.getBoolean(LauncherIconOptions.COLORFUL_DOTS, false)
            weTypeFollowSystemFont = preferences.getBoolean(WeTypeOptions.FOLLOW_SYSTEM_FONT, false)
            wallpaperColors2025 = preferences.getBoolean(WallpaperColorOptions.SPEC_2025, false)
            statusBarMargins = preferences.getBoolean(StatusBarMarginOptions.ENABLED, false)
            statusBarLeft = StatusBarMarginOptions.offset(preferences.getInt(StatusBarMarginOptions.LEFT, 0))
            statusBarRight = StatusBarMarginOptions.offset(preferences.getInt(StatusBarMarginOptions.RIGHT, 0))
            networkPreferences = preferences
            localNetworkPreferences.edit().apply {
                NativeFeatureOptions.KEYS.forEach { putBoolean(it, nativeFeatures[it] == true) }
                AppThemeTarget.entries.forEach { putBoolean(it.preferenceKey, appThemeOverrides[it] == true) }
                StatusBarMarginOptions.copyTo(preferences, this)
                LauncherIconOptions.copyTo(preferences, this)
            }.putInt(STATUS_BAR_MODE_KEY, statusBarMode)
                .putBoolean(NetworkTypeOptions.BOLD, networkBold)
                .putInt(NetworkTypeOptions.FONT, networkFont)
                .putBoolean(PackageUpdateOptions.ENABLED, packageUpdateM3e)
                .putBoolean(OtaCardOptions.ENABLED, otaCardCustomized)
                .putBoolean(BatteryOptions.ENABLED, batteryBodyFill)
                .putBoolean(BrightnessOptions.ENABLED, brightnessIconClipBypass)
                .putBoolean(AnimationOptions.DISABLE_TILE_ANIMATIONS, tileAnimationsDisabled)
                .putInt(LogOptions.KEY, logLevel)
                .putInt(LauncherOptions.LANDING, launcherLanding)
                .putBoolean(WeTypeOptions.FOLLOW_SYSTEM_FONT, weTypeFollowSystemFont)
                .putBoolean(WallpaperColorOptions.SPEC_2025, wallpaperColors2025).apply()
        }
    }
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val windowWidthDp = with(density) { windowInfo.containerSize.width.toDp().value }
    val windowHeightDp = with(density) { windowInfo.containerSize.height.toDp().value }
    val windowType = when {
        windowWidthDp >= 840f -> 2
        windowWidthDp >= 600f -> 1
        else -> 0
    }
    val showNavigationRail = windowType == 2 || (windowType == 1 && windowWidthDp > windowHeightDp)
    val railState = rememberWideNavigationRailState()
    val railExpanded = railState.targetValue == WideNavigationRailValue.Expanded
    var rootState by remember { mutableStateOf<RootState?>(null) }
    val backStack = rememberNavBackStack<AmalorRoute>(AmalorRoute.Main)
    val navigator = remember(backStack) { NavController(backStack) }

    LaunchedEffect(Unit) {
        rootState = withContext(Dispatchers.IO) { RootState.detect() }
    }

        NavDisplay(
            backStack = backStack,
            onBack = { navigator.pop() },
            transition = AmalorAospNavTransition,
            effects = NavDisplayEffects(
                enableCornerClip = true,
                cornerClipRadius = 32.dp,
                cornerClipMode = NavCornerClipMode.All,
                dimAmount = 0.5f,
                backdropColor = MaterialTheme.colorScheme.surfaceContainer,
                blockInputDuringTransition = false,
            ),
        ) {
            entry<AmalorRoute.Main> {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val wideLayout = showNavigationRail
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        contentWindowInsets = WindowInsets(),
                        bottomBar = {
                            if (!wideLayout) {
                                ShortNavigationBar(
                                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    arrangement = ShortNavigationBarArrangement.EqualWeight,
                                ) {
                                    MainNavigationItems(selectedPage, mainPagerState, compact = true)
                                }
                            }
                        },
                    ) { mainPadding ->
                        Row(Modifier.fillMaxSize()) {
                            if (wideLayout) {
                                WideNavigationRail(
                                    modifier = Modifier.fillMaxHeight(),
                                    state = railState,
                                    colors = WideNavigationRailDefaults.colors().copy(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
                                    header = {
                                        IconButton(
                                            modifier = Modifier.padding(start = 24.dp),
                                            onClick = {
                                                scope.launch {
                                                    if (railExpanded) railState.collapse() else railState.expand()
                                                }
                                            },
                                        ) {
                                            Icon(
                                                if (railExpanded) Icons.AutoMirrored.Filled.MenuOpen else Icons.Filled.Menu,
                                                null,
                                            )
                                        }
                                    },
                                ) {
                                    MainNavigationItems(selectedPage, mainPagerState, compact = false, railExpanded = railExpanded)
                                }
                            }
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.weight(1f).fillMaxSize().consumeWindowInsets(mainPadding),
                                overscrollEffect = null,
                            ) { targetPage ->
                    when (Page.entries[targetPage]) {
                         Page.HOME -> HomeScreen(outerPadding = mainPadding, isActive = xposedService != null, isRootAuthorized = rootState?.authorized == true, isModuleInstalled = rootState?.moduleInstalled == true, moduleVersion = rootState?.moduleVersion, activePrivilegeSource = rootState?.source, deviceName = rootState?.deviceName ?: "",
                             logLevel = logLevel,
                             onLogLevelChange = { value ->
                                 if (saveNetworkOption { putInt(LogOptions.KEY, value) }) logLevel = value
                             })
                         Page.CONFIG -> ConfigScreen(
                             outerPadding = mainPadding,
                             onOpenSystemFramework = { navigator.navigateTo(AmalorRoute.SystemFramework) },
                              onOpenSystemUi = { navigator.navigateTo(AmalorRoute.SystemUiStyle) },
                              onOpenLauncher = { navigator.navigateTo(AmalorRoute.Launcher) },
                              onOpenWeType = { navigator.navigateTo(AmalorRoute.WeType) },
                              onOpenWallpaperColors = { navigator.navigateTo(AmalorRoute.WallpaperColors) },
                             onOpenAppTheme = { target ->
                                  navigator.navigateTo(if (target == AppThemeTarget.SETTINGS) AmalorRoute.SettingsAppTheme else AmalorRoute.PermissionsAppTheme)
                             },
                        )
                         Page.SETTINGS -> SettingsScreen(
                             outerPadding = mainPadding, settings = themeSettings,
                             onOpenThemeSettings = { navigator.navigateTo(AmalorRoute.ThemeSettings) },
                              onOpenAbout = { navigator.navigateTo(AmalorRoute.About) },
                         )
                    }
                            }
                        }
                    }
                }
            }
            entry<AmalorRoute.SystemFramework>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                SystemFrameworkScreen(
                    screenOffVolumeTracks = nativeFeatures[NativeFeatureOptions.SCREEN_OFF_VOLUME_TRACKS] == true,
                    onScreenOffVolumeTracksChange = { value ->
                        if (saveNetworkOption { putBoolean(NativeFeatureOptions.SCREEN_OFF_VOLUME_TRACKS, value) })
                            nativeFeatures = nativeFeatures + (NativeFeatureOptions.SCREEN_OFF_VOLUME_TRACKS to value)
                    },
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.Launcher>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                me.acardia.amalor.ui.config.LauncherScreen(
                    onOpenPages = { navigator.navigateTo(AmalorRoute.LauncherPages) },
                    onOpenIcons = { navigator.navigateTo(AmalorRoute.LauncherIcons) },
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.BackGesture>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                BackGestureScreen(
                    checked = nativeFeatures[NativeFeatureOptions.BACK_PANEL] == true,
                    predictive = nativeFeatures[NativeFeatureOptions.BACK_PREDICTIVE_ANIMATION] == true,
                    onCheckedChange = { value ->
                        if (saveNetworkOption { putBoolean(NativeFeatureOptions.BACK_PANEL, value) })
                            nativeFeatures = nativeFeatures + (NativeFeatureOptions.BACK_PANEL to value)
                    },
                    onPredictiveChange = { value ->
                        if (saveNetworkOption { putBoolean(NativeFeatureOptions.BACK_PREDICTIVE_ANIMATION, value) })
                            nativeFeatures = nativeFeatures + (NativeFeatureOptions.BACK_PREDICTIVE_ANIMATION to value)
                    },
                    canRestart = rootState?.authorized == true,
                    onRestart = ::restartBackGesture,
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.WeType>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                WeTypeScreen(
                    followSystemFont = weTypeFollowSystemFont,
                    onFollowSystemFontChange = { value ->
                        if (saveNetworkOption { putBoolean(WeTypeOptions.FOLLOW_SYSTEM_FONT, value) }) weTypeFollowSystemFont = value
                    },
                    canRestart = rootState?.authorized == true,
                    onRestart = ::restartWeType,
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.WallpaperColors>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                WallpaperColorsScreen(
                    enabled = wallpaperColors2025,
                    onEnabledChange = { value ->
                        if (saveNetworkOption { putBoolean(WallpaperColorOptions.SPEC_2025, value) }) wallpaperColors2025 = value
                    },
                    canRestart = rootState?.authorized == true,
                    onRestart = ::restartWallpaperColors,
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.SettingsAppTheme>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                AppThemeScreen(
                    target = AppThemeTarget.SETTINGS,
                    enabled = appThemeOverrides[AppThemeTarget.SETTINGS] == true,
                    onEnabledChange = { value ->
                        if (saveNetworkOption { putBoolean(AppThemeTarget.SETTINGS.preferenceKey, value) })
                            appThemeOverrides = appThemeOverrides + (AppThemeTarget.SETTINGS to value)
                    },
                    otaCardCustomized = otaCardCustomized,
                    onOtaCardCustomizedChange = { value ->
                        if (saveNetworkOption { putBoolean(OtaCardOptions.ENABLED, value) }) otaCardCustomized = value
                    },
                    canRestart = rootState?.authorized == true,
                    onRestart = { restartAppTheme(AppThemeTarget.SETTINGS) },
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.PermissionsAppTheme>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                AppThemeScreen(
                    target = AppThemeTarget.PERMISSIONS,
                    enabled = appThemeOverrides[AppThemeTarget.PERMISSIONS] == true,
                    onEnabledChange = { value ->
                        if (saveNetworkOption { putBoolean(AppThemeTarget.PERMISSIONS.preferenceKey, value) })
                            appThemeOverrides = appThemeOverrides + (AppThemeTarget.PERMISSIONS to value)
                    },
                    canRestart = rootState?.authorized == true,
                    onRestart = { restartAppTheme(AppThemeTarget.PERMISSIONS) },
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.LauncherPages>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                var expanded by remember {
                    mutableStateOf(localNetworkPreferences.getBoolean(LauncherOptions.EXPANDED, false))
                }
                me.acardia.amalor.ui.config.LauncherPagesScreen(
                    landing = launcherLanding,
                    expanded = expanded,
                    canRestartLauncher = rootState?.authorized == true,
                    onRestartLauncher = ::restartLauncher,
                    onLandingChange = { value ->
                        if (saveNetworkOption { putInt(LauncherOptions.LANDING, value) }) launcherLanding = value
                    },
                    onExpandedChange = { value ->
                        localNetworkPreferences.edit().putBoolean(LauncherOptions.EXPANDED, value).apply()
                        expanded = value
                    },
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.LauncherIcons>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                me.acardia.amalor.ui.config.LauncherIconsScreen(
                    widgets = launcherWidgets,
                    colorfulDots = launcherColorfulDots,
                    onWidgetsChange = { value ->
                        if (saveNetworkOption { putBoolean(LauncherIconOptions.WIDGETS, value) }) launcherWidgets = value
                    },
                    onColorfulDotsChange = { value ->
                        if (saveNetworkOption { putBoolean(LauncherIconOptions.COLORFUL_DOTS, value) }) launcherColorfulDots = value
                    },
                    canRestartLauncher = rootState?.authorized == true,
                    onRestartLauncher = ::restartLauncher,
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.SystemUiStyle>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                SystemUiStyleScreen(
                    onBack = { navigator.pop() },
                    onOpenStatusBar = { navigator.navigateTo(AmalorRoute.StatusBar) },
                    onOpenControlCenter = { navigator.navigateTo(AmalorRoute.ControlCenter) },
                    onOpenOther = { navigator.navigateTo(AmalorRoute.SystemUiOther) },
                    materialEnabled = nativeFeatures[NativeFeatureOptions.QS_TILE_NATIVE_APPEARANCE] == true,
                    onMaterialChange = { value ->
                        if ((nativeFeatures[NativeFeatureOptions.QS_TILE_NATIVE_APPEARANCE] == true) != value &&
                            saveNetworkOption { putBoolean(NativeFeatureOptions.QS_TILE_NATIVE_APPEARANCE, value) }) {
                            nativeFeatures = nativeFeatures + (NativeFeatureOptions.QS_TILE_NATIVE_APPEARANCE to value)
                        }
                    },
                    canRestartSystemUi = rootState?.authorized == true,
                    onRestartSystemUi = ::restartSystemUi,
                )
            }
            entry<AmalorRoute.ControlCenter>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                ControlCenterScreen(
                    materialEnabled = nativeFeatures[NativeFeatureOptions.QS_TILE_NATIVE_APPEARANCE] == true,
                    clockDateColors = nativeFeatures[NativeFeatureOptions.NOTIFICATION_CLOCK_DATE_COLORS] == true,
                    onClockDateColorsChange = { value ->
                        if (nativeFeatures[NativeFeatureOptions.QS_TILE_NATIVE_APPEARANCE] == true &&
                            saveNetworkOption { putBoolean(NativeFeatureOptions.NOTIFICATION_CLOCK_DATE_COLORS, value) }) {
                            nativeFeatures = nativeFeatures + (NativeFeatureOptions.NOTIFICATION_CLOCK_DATE_COLORS to value)
                        }
                    },
                    brightnessIconClipBypass = brightnessIconClipBypass,
                    onBrightnessIconClipBypassChange = { value ->
                        if (saveNetworkOption { putBoolean(BrightnessOptions.ENABLED, value) }) brightnessIconClipBypass = value
                    },
                    tileAnimationsDisabled = tileAnimationsDisabled,
                    onTileAnimationsDisabledChange = { value ->
                        if (saveNetworkOption { putBoolean(AnimationOptions.DISABLE_TILE_ANIMATIONS, value) }) tileAnimationsDisabled = value
                    },
                    canRestartSystemUi = rootState?.authorized == true,
                    onRestartSystemUi = ::restartSystemUi,
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.SystemUiOther>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                SystemUiOtherScreen(
                    packageUpdateM3e = packageUpdateM3e,
                    nativeFeatures = nativeFeatures,
                    onNativeFeatureChange = { key, value ->
                        if (saveNetworkOption { putBoolean(key, value) }) nativeFeatures = nativeFeatures + (key to value)
                    },
                    canRestartSystemUi = rootState?.authorized == true,
                    onRestartSystemUi = ::restartSystemUi,
                    onPackageUpdateM3eChange = { value ->
                        if (saveNetworkOption { putBoolean(PackageUpdateOptions.ENABLED, value) }) packageUpdateM3e = value
                    },
                    onBack = { navigator.pop() },
                    onOpenBackGesture = { navigator.navigateTo(AmalorRoute.BackGesture) },
                )
            }
            entry<AmalorRoute.StatusBar>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                var marginsExpanded by remember {
                    mutableStateOf(localNetworkPreferences.getBoolean(StatusBarMarginOptions.EXPANDED, false))
                }
                StatusBarScreen(
                    mode = statusBarMode,
                    marginsExpanded = marginsExpanded,
                    onMarginsExpandedChange = { value ->
                        localNetworkPreferences.edit().putBoolean(StatusBarMarginOptions.EXPANDED, value).apply()
                        marginsExpanded = value
                    },
                    leftMargin = statusBarLeft,
                    rightMargin = statusBarRight,
                    onMarginsEnabledChange = { value ->
                        if (saveNetworkOption { putBoolean(StatusBarMarginOptions.ENABLED, value) }) statusBarMargins = value
                    },
                    onLeftMarginChange = { value ->
                        val offset = StatusBarMarginOptions.offset(value)
                        if (saveNetworkOption { putInt(StatusBarMarginOptions.LEFT, offset) }) statusBarLeft = offset
                    },
                    onRightMarginChange = { value ->
                        val offset = StatusBarMarginOptions.offset(value)
                        if (saveNetworkOption { putInt(StatusBarMarginOptions.RIGHT, offset) }) statusBarRight = offset
                    },
                    batteryBodyFill = batteryBodyFill,
                    onBatteryBodyFillChange = { value ->
                        if (saveNetworkOption { putBoolean(BatteryOptions.ENABLED, value) }) batteryBodyFill = value
                    },
                    hideNonDataSim = nativeFeatures[NativeFeatureOptions.HIDE_NON_DATA_SIM] == true,
                    onHideNonDataSimChange = { value ->
                        if (saveNetworkOption { putBoolean(NativeFeatureOptions.HIDE_NON_DATA_SIM, value) })
                            nativeFeatures = nativeFeatures + (NativeFeatureOptions.HIDE_NON_DATA_SIM to value)
                    },
                    onBack = { navigator.pop() },
                    canRestartSystemUi = rootState?.authorized == true,
                    onRestartSystemUi = ::restartSystemUi,
                    onOpenNetworkType = { navigator.navigateTo(AmalorRoute.NetworkTypeIcon) },
                    onModeChange = { mode ->
                        if (saveNetworkOption { putInt(STATUS_BAR_MODE_KEY, mode) }) statusBarMode = mode
                    },
                )
            }
            entry<AmalorRoute.NetworkTypeIcon>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                NetworkTypeIconScreen(
                    enabled = true,
                    canRestartSystemUi = rootState?.authorized == true,
                    onRestartSystemUi = ::restartSystemUi,
                    checked = statusBarMode != 0,
                    bold = networkBold,
                    font = networkFont,
                    onLeft = nativeFeatures[NativeFeatureOptions.NETWORK_TYPE_ON_LEFT] == true,
                    onLeftChange = { value ->
                        if (saveNetworkOption { putBoolean(NativeFeatureOptions.NETWORK_TYPE_ON_LEFT, value) })
                            nativeFeatures = nativeFeatures + (NativeFeatureOptions.NETWORK_TYPE_ON_LEFT to value)
                    },
                    onBoldChange = { value ->
                        if (saveNetworkOption { putBoolean(NetworkTypeOptions.BOLD, value) }) networkBold = value
                    },
                    onFontChange = { value ->
                        if (saveNetworkOption { putInt(NetworkTypeOptions.FONT, value) }) networkFont = value
                    },
                    onBack = { navigator.pop() },
                    onCheckedChange = { checked ->
                        val mode = if (checked) 1 else 0
                        if (saveNetworkOption { putInt(STATUS_BAR_MODE_KEY, mode) }) statusBarMode = mode
                    },
                )
            }
            entry<AmalorRoute.About>(swipeDismiss = NavSwipeDirection.LeftToRight) { AboutScreen(onBack = { navigator.pop() }, onOpenLicenses = { navigator.navigateTo(AmalorRoute.Licenses) }) }
            entry<AmalorRoute.ThemeSettings>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                ThemeSettingsScreen(
                    settings = themeSettings,
                    onSettingsChange = onThemeSettingsChange,
                    onBack = { navigator.pop() },
                )
            }
            entry<AmalorRoute.Licenses>(swipeDismiss = NavSwipeDirection.LeftToRight) { OpenSourceLicenseScreen(onBack = { navigator.pop() }) }
        }
}

private fun restartLauncher(): Boolean = runCatching {
    Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.launcher")).waitFor() == 0
}.getOrDefault(false)

private fun restartWeType(): Boolean = runCatching {
    Runtime.getRuntime().exec(arrayOf("su", "-c", "killall ${WeTypeOptions.PACKAGE_NAME} ${WeTypeOptions.IME_PROCESS}")).waitFor() == 0
}.getOrDefault(false)

private fun restartWallpaperColors(): Boolean = runCatching {
    Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop ${WallpaperColorOptions.PACKAGE_NAME}")).waitFor() == 0
}.getOrDefault(false)

private fun restartAppTheme(target: AppThemeTarget): Boolean = runCatching {
    Runtime.getRuntime().exec(arrayOf("su", "-c", "killall ${target.packageName}")).waitFor() == 0
}.getOrDefault(false)

private fun restartSystemUi(): Boolean = runCatching {
    Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui")).waitFor() == 0
}.getOrDefault(false)

private fun restartBackGesture(): Boolean = runCatching {
    Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui com.android.launcher")).waitFor() == 0
}.getOrDefault(false)

private const val STATUS_BAR_PREFERENCES_GROUP = NetworkTypeOptions.GROUP
private const val STATUS_BAR_MODE_KEY = NetworkTypeOptions.MODE

@Composable
private fun MainNavigationItems(
    selectedPage: Int,
    pagerState: me.acardia.amalor.ui.navigation.MainPagerState,
    compact: Boolean,
    railExpanded: Boolean = true,
) {
    val items = listOf(
        Triple(R.string.home, R.drawable.ic_home_filled, R.drawable.ic_home),
        Triple(R.string.config, R.drawable.ic_config_filled, R.drawable.ic_config),
        Triple(R.string.settings, R.drawable.ic_settings_filled, R.drawable.ic_settings),
    )
    items.forEachIndexed { index, (label, selectedIcon, unselectedIcon) ->
        val selected = selectedPage == index
        val labelWeight = if (selected) FontWeight.Bold else null
        if (compact) {
            ShortNavigationBarItem(
                selected = selected,
                onClick = { pagerState.animateToPage(index) },
                iconPosition = NavigationItemIconPosition.Top,
                icon = { Icon(painterResource(if (selected) selectedIcon else unselectedIcon), null) },
                label = { Text(stringResource(label), fontWeight = labelWeight) },
            )
        } else {
            WideNavigationRailItem(
                railExpanded = railExpanded,
                selected = selected,
                onClick = { pagerState.animateToPage(index) },
                icon = { Icon(painterResource(if (selected) selectedIcon else unselectedIcon), null) },
                label = { Text(stringResource(label), fontWeight = labelWeight) },
            )
        }
    }
}

data class ModuleConfig(val style: Int) {
    companion object { val default = ModuleConfig(0) }
}

private data class RootState(
    val authorized: Boolean = false,
    val moduleInstalled: Boolean = false,
    val moduleVersion: String? = null,
    val privilege: Privilege = Privilege.NONE,
    val source: String? = null,
    val deviceName: String = "",
    val config: ModuleConfig = ModuleConfig.default,
) {
    companion object {
        fun detect(): RootState {
            val authorized = runCatching {
                Runtime.getRuntime().exec(arrayOf("su", "-c", "id")).inputStream.bufferedReader().use { reader ->
                    reader.readText().contains("uid=0")
                }
            }.getOrDefault(false)
            val deviceName = detectDeviceName()
            if (!authorized) return RootState(deviceName = deviceName, privilege = Privilege.NONE)

            val source = runCatching {
                Runtime.getRuntime().exec(arrayOf("su", "-c", "su -v"))
                    .inputStream.bufferedReader().use { reader ->
                        reader.readLines()
                            .firstOrNull { it.isNotBlank() }
                            ?.trim()
                            ?.let(::normalizeRootSource)
                    }
            }.getOrNull()

            val modulePath = "/data/adb/modules/material_you_for_coloros"
            val moduleInstalled = runCatching {
                Runtime.getRuntime().exec(arrayOf("su", "-c", "test -d $modulePath")).waitFor() == 0
            }.getOrDefault(false)
            val version = runCatching {
                Runtime.getRuntime().exec(arrayOf("su", "-c", "cat /data/adb/modules/material_you_for_coloros/module.prop"))
                    .inputStream.bufferedReader().use { reader ->
                        reader.readLines()
                            .firstOrNull { it.startsWith("version=") }
                            ?.substringAfter('=')
                            ?.takeIf { it.isNotBlank() }
                    }
            }.getOrNull()
            return RootState(authorized, moduleInstalled, version, Privilege.ROOT, source, deviceName, readModuleConfig())
        }
    }
}

private fun readModuleConfig(): ModuleConfig = runCatching {
    Runtime.getRuntime().exec(arrayOf("su", "-c", "cat /data/adb/modules/material_you_for_coloros/config.conf"))
        .inputStream.bufferedReader().use { reader ->
            val values = reader.readLines().mapNotNull { it.substringAfter('=', "").trim().trim('"').toIntOrNull() }
            values.firstOrNull()?.let(::ModuleConfig) ?: ModuleConfig.default
        }
}.getOrDefault(ModuleConfig.default)

private fun detectDeviceName(): String {
    val marketName = runCatching {
        listOf(
            "ro.product.marketname",
            "ro.vendor.oplus.market.name",
            "ro.vivo.market.name",
            "ro.config.marketing_name",
        ).firstNotNullOfOrNull { key ->
            Runtime.getRuntime().exec(arrayOf("getprop", key)).inputStream.bufferedReader().use { reader ->
                reader.readText().trim().takeIf { it.isNotBlank() && it != "unknown" }
            }
        }
    }.getOrNull()
    return marketName ?: "${Build.MANUFACTURER} ${Build.MODEL}"
}

private fun normalizeRootSource(raw: String): String? = when {
    raw.contains("kernelsu", ignoreCase = true) -> "KernelSU"
    raw.contains("magisk", ignoreCase = true) -> "Magisk"
    raw.contains("apatch", ignoreCase = true) -> "APatch"
    else -> raw.substringAfterLast(':').trim().takeIf { it.isNotBlank() && it.any(Char::isLetter) }
}

private enum class Privilege { NONE, ROOT }

@Composable
private fun PlaceholderScreen(modifier: Modifier) {
    androidx.compose.foundation.layout.Box(modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
        Text(stringResource(R.string.placeholder_page), style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
    }
}
