package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DailyReportEntity
import com.example.data.local.RouteSummaryTuple
import com.example.data.local.StayEntity
import com.example.data.local.UserEntity
import com.example.data.tracking.DailyReportNotifications
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.domain.AppThemeMode
import com.example.service.LocationTrackingService
import com.example.ui.MainViewModel
import com.example.ui.components.MapTileProvider
import com.example.ui.screens.ActivitySummaryScreen
import com.example.ui.screens.HistorySummaryScreen
import com.example.ui.screens.ProfileDialog
import com.example.ui.screens.RouteDetailDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TrackerScreen
import com.example.ui.theme.FigmaDividerColor
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
            val appThemeMode by viewModel.appThemeMode.collectAsStateWithLifecycle()

            MyApplicationTheme(darkTheme = appThemeMode == AppThemeMode.DARK) {
                val activePlannedRoute by viewModel.activePlannedRoute.collectAsStateWithLifecycle()
                val savedRouteSummaries by viewModel.savedRouteSummaries.collectAsStateWithLifecycle()
                val selectedRouteDetail by viewModel.selectedRouteDetail.collectAsStateWithLifecycle()
                val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
                val observedAreaCoords by viewModel.observedAreaCoords.collectAsStateWithLifecycle()

                val useMetricUnits by viewModel.useMetricUnits.collectAsStateWithLifecycle()
                val ecoAlertsEnabled by viewModel.ecoAlertsEnabled.collectAsStateWithLifecycle()
                val mapTileProvider by viewModel.mapTileProvider.collectAsStateWithLifecycle()
                val showGreenZones by viewModel.showGreenZones.collectAsStateWithLifecycle()
                val selectedGreenZone by viewModel.selectedGreenZone.collectAsStateWithLifecycle()
                val privacyZoneEnabled by viewModel.privacyZoneEnabled.collectAsStateWithLifecycle()
                val dataRetentionDays by viewModel.dataRetentionDays.collectAsStateWithLifecycle()

                val savedStays by viewModel.savedStays.collectAsStateWithLifecycle()
                val dailyReports by viewModel.dailyReports.collectAsStateWithLifecycle()
                val isServiceRunning by viewModel.isTrackingServiceRunning.collectAsStateWithLifecycle()

                val intentReportDate = remember(intent) {
                    intent?.getStringExtra(DailyReportNotifications.EXTRA_DAILY_REPORT_DATE_KEY)
                }

                // Strictly 4 tabs matching Figma: 0 = Map, 1 = Movements, 2 = Activity, 3 = Settings
                var currentTab by remember { mutableIntStateOf(if (intentReportDate != null) 1 else 0) }
                var showProfileDialog by remember { mutableStateOf(false) }
                var isSearchOpen by remember { mutableStateOf(false) }
                var resumeRefreshTick by remember { mutableIntStateOf(0) }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> viewModel.onAppForegroundChanged(true)
                            Lifecycle.Event.ON_RESUME -> {
                                resumeRefreshTick++
                                viewModel.onPermissionsUpdated()
                            }
                            Lifecycle.Event.ON_STOP -> viewModel.onAppForegroundChanged(false)
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    viewModel.onAppForegroundChanged(
                        lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                    )
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                LaunchedEffect(currentTab) {
                    viewModel.onMapTabActiveChanged(currentTab == 0)
                }

                // Step 2: Background location permission launcher (Android 10+ requires separate request after foreground granted)
                val backgroundPermLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ ->
                    if (LocationTrackingService.hasLocationPermission(this@MainActivity)) {
                        viewModel.startAutoTimelineTracking(useSimulation = false)
                    }
                    viewModel.onPermissionsUpdated()
                }

                // Step 1: Foreground location + activity recognition + Android 13 notification permissions
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { permissions ->
                    val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                    if (granted) {
                        viewModel.startAutoTimelineTracking(useSimulation = false)
                    }
                    viewModel.onPermissionsUpdated()
                }

                LaunchedEffect(Unit) {
                    val toRequest = mutableListOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        toRequest.add(Manifest.permission.ACTIVITY_RECOGNITION)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        toRequest.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    permissionLauncher.launch(toRequest.toTypedArray())
                }

                // Gesture back navigation inside app
                BackHandler(enabled = showProfileDialog) {
                    showProfileDialog = false
                }

                BackHandler(enabled = !showProfileDialog && selectedRouteDetail != null) {
                    viewModel.selectRouteDetail(null)
                }

                BackHandler(enabled = !showProfileDialog && selectedRouteDetail == null && selectedGreenZone != null) {
                    viewModel.selectGreenZone(null)
                }

                BackHandler(enabled = !showProfileDialog && selectedRouteDetail == null && selectedGreenZone == null && isSearchOpen) {
                    isSearchOpen = false
                }

                BackHandler(enabled = !showProfileDialog && selectedRouteDetail == null && selectedGreenZone == null && !isSearchOpen && activePlannedRoute != null) {
                    viewModel.clearActivePlannedRoute()
                }

                BackHandler(enabled = !showProfileDialog && selectedRouteDetail == null && selectedGreenZone == null && !isSearchOpen && activePlannedRoute == null && currentTab != 0) {
                    currentTab = 0
                }

                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        FigmaBottomNavigationBar(
                            currentTab = currentTab,
                            language = appLanguage,
                            onSelectTab = { currentTab = it }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = innerPadding.calculateBottomPadding())
                    ) {
                        // Scoped host isolates high-frequency GPS/trackingState updates from root Scaffold & bottom nav
                        TrackerTabHost(
                            viewModel = viewModel,
                            appLanguage = appLanguage,
                            useMetricUnits = useMetricUnits,
                            mapTileProvider = mapTileProvider,
                            showGreenZones = showGreenZones,
                            selectedGreenZone = selectedGreenZone,
                            activePlannedRoute = activePlannedRoute,
                            observedAreaCoords = observedAreaCoords,
                            isSearchOpen = isSearchOpen,
                            isMapTabActive = currentTab == 0,
                            onToggleSearch = { isSearchOpen = !isSearchOpen },
                            onCloseSearch = { isSearchOpen = false },
                            onOpenSearch = { isSearchOpen = true }
                        )

                        if (currentTab != 0) {
                            Surface(
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                when (currentTab) {
                                    1 -> HistoryTabHost(
                                        viewModel = viewModel,
                                        routeSummaries = savedRouteSummaries,
                                        stays = savedStays,
                                        dailyReports = dailyReports,
                                        appLanguage = appLanguage,
                                        useMetricUnits = useMetricUnits,
                                        initialReportDateKey = intentReportDate,
                                        onNavigateToTracker = { currentTab = 0 }
                                    )

                                    2 -> ActivityTabHost(
                                        viewModel = viewModel,
                                        routeSummaries = savedRouteSummaries,
                                        appLanguage = appLanguage,
                                        useMetricUnits = useMetricUnits,
                                        onNavigateToTracker = { currentTab = 0 }
                                    )

                                    3 -> {
                                        val hasBgPerm = remember(resumeRefreshTick) {
                                            LocationTrackingService.hasBackgroundLocationPermission(this@MainActivity)
                                        }
                                        val isBatteryExempt = remember(resumeRefreshTick) {
                                            runCatching {
                                                val pm = getSystemService(PowerManager::class.java)
                                                pm?.isIgnoringBatteryOptimizations(packageName) == true
                                            }.getOrDefault(false)
                                        }
                                        SettingsTabHost(
                                            viewModel = viewModel,
                                            currentUser = currentUser,
                                            savedRoutesCount = savedRouteSummaries.size,
                                            appLanguage = appLanguage,
                                            appThemeMode = appThemeMode,
                                            useMetricUnits = useMetricUnits,
                                            ecoAlertsEnabled = ecoAlertsEnabled,
                                            mapTileProvider = mapTileProvider,
                                            showGreenZones = showGreenZones,
                                            privacyZoneEnabled = privacyZoneEnabled,
                                            dataRetentionDays = dataRetentionDays,
                                            hasBgPerm = hasBgPerm,
                                            isBatteryExempt = isBatteryExempt,
                                            isServiceRunning = isServiceRunning,
                                            onOpenAccountDialog = { showProfileDialog = true },
                                            onNavigateToTracker = { currentTab = 0 },
                                            onRequestBackgroundLocation = {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                                    LocationTrackingService.hasLocationPermission(this@MainActivity)
                                                ) {
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                                        val intent = Intent(
                                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                            Uri.fromParts("package", packageName, null)
                                                        )
                                                        startActivity(intent)
                                                    } else {
                                                        backgroundPermLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                                                    }
                                                } else {
                                                    permissionLauncher.launch(
                                                        arrayOf(
                                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                                        )
                                                    )
                                                }
                                            },
                                            onOpenBatterySettings = {
                                                runCatching {
                                                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Detail Bottom Sheet when a route is clicked in Movements or Activity
                        selectedRouteDetail?.let { activeDetail ->
                            RouteDetailDialog(
                                route = activeDetail,
                                language = appLanguage,
                                onDismiss = { viewModel.selectRouteDetail(null) },
                                useMetricUnits = useMetricUnits,
                                mapTileProvider = mapTileProvider,
                                onUpdateActivity = { newAct ->
                                    viewModel.updateRouteActivityById(activeDetail.id, newAct)
                                },
                                onDeleteRoute = {
                                    viewModel.deleteRouteById(activeDetail.id)
                                }
                            )
                        }

                        // Auth & User Profile Modal (opened only from Settings screen)
                        if (showProfileDialog) {
                            val totalDist = remember(savedRouteSummaries) {
                                savedRouteSummaries.sumOf { it.distanceMeters.toLong() }
                            }
                            ProfileDialog(
                                currentUser = currentUser,
                                totalSavedRoutesCount = savedRouteSummaries.size,
                                totalDistanceMeters = totalDist,
                                currentLanguage = appLanguage,
                                currentThemeMode = appThemeMode,
                                onLanguageChange = { viewModel.setLanguage(it) },
                                onThemeModeChange = { viewModel.setThemeMode(it) },
                                onSignIn = { email, pass, onError ->
                                    viewModel.signIn(email, pass, onError)
                                },
                                onSignUp = { name, email, pass, onError ->
                                    viewModel.signUp(name, email, pass, onError)
                                },
                                onSignOut = { viewModel.signOut() },
                                onUpdateSettings = { metric, alerts ->
                                    viewModel.updateUserSettings(metric, alerts)
                                },
                                onDismiss = { showProfileDialog = false },
                                useMetricUnits = useMetricUnits
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackerTabHost(
    viewModel: MainViewModel,
    appLanguage: AppLanguage,
    useMetricUnits: Boolean,
    mapTileProvider: MapTileProvider,
    showGreenZones: Boolean,
    selectedGreenZone: com.example.data.model.GreenZone?,
    activePlannedRoute: com.example.data.model.EcoAlternativeRoute?,
    observedAreaCoords: Pair<Double, Double>,
    isSearchOpen: Boolean,
    isMapTabActive: Boolean,
    onToggleSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onOpenSearch: () -> Unit
) {
    val trackingState by viewModel.trackingState.collectAsStateWithLifecycle()
    val currentLocation by viewModel.locationTracker.currentLocation.collectAsStateWithLifecycle()
    val navigationSimulatedLocation by viewModel.navigationSimulatedLocation.collectAsStateWithLifecycle()
    val airQualityState by viewModel.airQualityState.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val weatherError by viewModel.weatherError.collectAsStateWithLifecycle()
    val navigationState by viewModel.navigationUiState.collectAsStateWithLifecycle()
    val alternativeRoutes by viewModel.alternativeRoutes.collectAsStateWithLifecycle()
    val routePlannerState by viewModel.routePlannerState.collectAsStateWithLifecycle()
    val mapAirGridSamples by viewModel.mapAirGridSamples.collectAsStateWithLifecycle()
    val routeAirProfileState by viewModel.routeAirProfileState.collectAsStateWithLifecycle()
    val greenZonesState by viewModel.greenZonesState.collectAsStateWithLifecycle()

    TrackerScreen(
        trackingState = trackingState,
        currentLocation = navigationSimulatedLocation ?: currentLocation,
        airQualityState = airQualityState,
        weather = weather,
        activePlannedRoute = activePlannedRoute,
        alternativeRoutes = alternativeRoutes,
        navigationState = navigationState,
        language = appLanguage,
        useMetricUnits = useMetricUnits,
        mapTileProvider = mapTileProvider,
        isSearchOpen = isSearchOpen,
        onToggleSearch = onToggleSearch,
        onCloseSearch = onCloseSearch,
        onPlanRoute = { name, lat, lon ->
            viewModel.planEcoRouteToAddress(name, lat, lon)
        },
        onClearPlannedRoute = { viewModel.clearActivePlannedRoute() },
        onStartNavigation = { viewModel.startNavigation(it) },
        onStopNavigation = { viewModel.stopNavigation() },
        onSelectPreset = { viewModel.regenerateAlternatives(it) },
        onApplyRouteToTracker = { alt -> viewModel.loadAlternativeIntoTracker(alt) },
        onToggleTrackingActive = { viewModel.toggleTrackingActive() },
        onRefreshAirQuality = {
            viewModel.fetchEnvironmentalData(
                observedAreaCoords.first,
                observedAreaCoords.second,
                forceRefresh = true
            )
        },
        routePlannerState = routePlannerState,
        mapAirGridSamples = mapAirGridSamples,
        routeAirProfileState = routeAirProfileState,
        onMapCameraMoved = { lat, lon, zoom ->
            viewModel.onMapCameraMoved(lat, lon, zoom)
        },
        onRecenterAirFetch = { lat, lon ->
            viewModel.fetchEnvironmentalData(lat, lon, forceRefresh = false)
        },
        onSearchFieldFocus = { viewModel.setSearchActiveField(it) },
        onUpdateSearchQuery = { field, q, immediate ->
            viewModel.updateSearchQuery(field, q, immediate)
        },
        onSelectGeocodedPlace = { viewModel.selectGeocodedPlace(it) },
        onUseCurrentLocationOrigin = { viewModel.useCurrentLocationAsOrigin() },
        onSwapOriginDestination = { viewModel.swapOriginDestination() },
        onTravelModeChange = { viewModel.setTravelMode(it) },
        onStartMapPick = { viewModel.startMapPick(it) },
        onCancelMapPick = { viewModel.cancelMapPick() },
        onMapCoordinateTapped = { lat, lon ->
            viewModel.onMapCoordinateTapped(lat, lon, onOpenSearch)
        },
        onSelectAlternativeRoute = { viewModel.selectAlternativeRoute(it) },
        onRetryBuildRoute = { viewModel.buildRealOsrmRoute() },
        isMapTabActive = isMapTabActive,
        weatherError = weatherError,
        showGreenZones = showGreenZones,
        greenZonesState = greenZonesState,
        selectedGreenZone = selectedGreenZone,
        onGreenZoneSelected = { viewModel.selectGreenZone(it) },
        onBuildRouteToGreenZone = { viewModel.buildEcoRouteToGreenZone(it) },
        onRefreshGreenZones = {
            viewModel.refreshGreenZonesForArea(
                observedAreaCoords.first,
                observedAreaCoords.second,
                forceRefresh = true
            )
        }
    )
}

@Composable
private fun HistoryTabHost(
    viewModel: MainViewModel,
    routeSummaries: List<RouteSummaryTuple>,
    stays: List<StayEntity>,
    dailyReports: List<DailyReportEntity>,
    appLanguage: AppLanguage,
    useMetricUnits: Boolean,
    initialReportDateKey: String?,
    onNavigateToTracker: () -> Unit
) {
    val trackingState by viewModel.trackingState.collectAsStateWithLifecycle()
    HistorySummaryScreen(
        routeSummaries = routeSummaries,
        trackingState = trackingState,
        language = appLanguage,
        useMetricUnits = useMetricUnits,
        onSelectRouteId = { viewModel.selectRouteDetailById(it) },
        onNavigateToTracker = onNavigateToTracker,
        stays = stays,
        dailyReports = dailyReports,
        initialReportDateKey = initialReportDateKey,
        onGenerateReportNow = { viewModel.generateTodayReportNow() }
    )
}

@Composable
private fun ActivityTabHost(
    viewModel: MainViewModel,
    routeSummaries: List<RouteSummaryTuple>,
    appLanguage: AppLanguage,
    useMetricUnits: Boolean,
    onNavigateToTracker: () -> Unit
) {
    val trackingState by viewModel.trackingState.collectAsStateWithLifecycle()
    ActivitySummaryScreen(
        routeSummaries = routeSummaries,
        trackingState = trackingState,
        language = appLanguage,
        useMetricUnits = useMetricUnits,
        onSelectRouteId = { viewModel.selectRouteDetailById(it) },
        onNavigateToTracker = onNavigateToTracker
    )
}

@Composable
private fun SettingsTabHost(
    viewModel: MainViewModel,
    currentUser: UserEntity?,
    savedRoutesCount: Int,
    appLanguage: AppLanguage,
    appThemeMode: AppThemeMode,
    useMetricUnits: Boolean,
    ecoAlertsEnabled: Boolean,
    mapTileProvider: MapTileProvider,
    showGreenZones: Boolean,
    privacyZoneEnabled: Boolean,
    dataRetentionDays: Int,
    hasBgPerm: Boolean,
    isBatteryExempt: Boolean,
    isServiceRunning: Boolean,
    onOpenAccountDialog: () -> Unit,
    onNavigateToTracker: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    val trackingState by viewModel.trackingState.collectAsStateWithLifecycle()
    SettingsScreen(
        currentUser = currentUser,
        savedRoutesCount = savedRoutesCount,
        trackingState = trackingState,
        language = appLanguage,
        themeMode = appThemeMode,
        useMetricUnits = useMetricUnits,
        ecoAlertsEnabled = ecoAlertsEnabled,
        mapTileProvider = mapTileProvider,
        showGreenZones = showGreenZones,
        privacyZoneEnabled = privacyZoneEnabled,
        dataRetentionDays = dataRetentionDays,
        onOpenAccountDialog = onOpenAccountDialog,
        onSignOut = { viewModel.signOut() },
        onLanguageChange = { viewModel.setLanguage(it) },
        onThemeModeChange = { viewModel.setThemeMode(it) },
        onUpdateUnitsAndAlerts = { metric, alerts ->
            viewModel.updateUserSettings(metric, alerts)
        },
        onMapTileProviderChange = { viewModel.setMapTileProvider(it) },
        onShowGreenZonesChange = { viewModel.setShowGreenZones(it) },
        onPrivacyZoneChange = { viewModel.setPrivacyZoneEnabled(it) },
        onDataRetentionChange = { viewModel.setDataRetentionDays(it) },
        onToggleTrackingActive = { viewModel.toggleTrackingActive() },
        onToggleSimulationMode = { viewModel.toggleSimulationMode(it) },
        onClearAllRoutes = { viewModel.clearAllRoutes() },
        onNavigateToTracker = onNavigateToTracker,
        hasBackgroundPermission = hasBgPerm,
        isBatteryUnrestricted = isBatteryExempt,
        isBackgroundServiceRunning = isServiceRunning,
        onRequestBackgroundLocation = onRequestBackgroundLocation,
        onOpenBatterySettings = onOpenBatterySettings
    )
}

private data class NavTabItem(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

@Composable
private fun FigmaBottomNavigationBar(
    currentTab: Int,
    language: AppLanguage,
    onSelectTab: (Int) -> Unit
) {
    val items = listOf(
        NavTabItem(AppStrings.navMap(language), Icons.Filled.Map, Icons.Outlined.Map, "tab_map"),
        NavTabItem(AppStrings.navMovements(language), Icons.Filled.History, Icons.Outlined.History, "tab_movements"),
        NavTabItem(AppStrings.navActivity(language), Icons.Filled.BarChart, Icons.Outlined.BarChart, "tab_activity"),
        NavTabItem(AppStrings.navSettings(language), Icons.Filled.Settings, Icons.Outlined.Settings, "tab_settings")
    )

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bottom_nav_bar")
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = FigmaDividerColor.copy(alpha = 0.7f), thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val selected = currentTab == index
                    val pillColor = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    }
                    val contentColor = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillColor)
                            .clickable { onSelectTab(index) }
                            .padding(vertical = 7.dp, horizontal = 4.dp)
                            .testTag(item.tag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.title,
                                tint = contentColor,
                                modifier = Modifier.size(23.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.title,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = contentColor,
                                maxLines = 1
                            )
                        }
                    }

                    if (index < items.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight(0.62f)
                                .background(FigmaDividerColor)
                        )
                    }
                }
            }
        }
    }
}
