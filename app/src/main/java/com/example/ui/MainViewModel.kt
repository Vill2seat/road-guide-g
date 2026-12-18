package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.api.ApiClient
import com.example.data.api.GeocodedPlace
import com.example.data.api.RouteTravelMode
import com.example.data.api.RoutingAndGeocodingClient
import com.example.data.local.AppDatabase
import com.example.data.local.DailyReportEntity
import com.example.data.local.RouteEntity
import com.example.data.local.RouteSummaryTuple
import com.example.data.local.StayEntity
import com.example.data.local.UserEntity
import com.example.data.model.ActivityType
import com.example.data.model.AirGridSample
import com.example.data.model.AirQualityData
import com.example.data.model.AirQualityUiState
import com.example.data.model.EcoAlternativeRoute
import com.example.data.model.ExposureCategory
import com.example.data.model.GreenZone
import com.example.data.model.GreenZonesUiState
import com.example.data.model.RouteAirProfileUiState
import com.example.data.model.RoutePoint
import com.example.data.model.WeatherData
import com.example.data.repository.AirQualityRepository
import com.example.data.repository.GreenZoneRepository
import com.example.data.repository.RouteRepository
import com.example.data.repository.UserRepository
import com.example.data.tracking.DailyReportScheduler
import com.example.data.tracking.TrackingCoordinator
import com.example.domain.AlternativeRouteGenerator
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.domain.AppThemeMode
import com.example.domain.CalendarDateHelper
import com.example.domain.CompletedMovementSegment
import com.example.domain.DailyReportGenerator
import com.example.domain.EnvironmentalEngine
import com.example.domain.GpsLocationTracker
import com.example.domain.GreenZoneEvaluator
import com.example.domain.GreenZoneGeometryProcessor
import com.example.domain.MovementSegmentationEngine
import com.example.domain.UserLocation
import com.example.service.LocationTrackingService
import com.example.ui.components.MapTileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class TrackingUiState(
    val isTimelineActive: Boolean = true,
    val activityType: ActivityType = ActivityType.WALK,
    val elapsedSeconds: Long = 0,
    val distanceMeters: Int = 0,
    val currentSpeedKmh: Float = 0f,
    val avgSpeedKmh: Float = 0f,
    val liveExposureScore: Int? = null,
    val liveExposureCategory: ExposureCategory? = null,
    val points: List<RoutePoint> = emptyList(),
    val isSimulationActive: Boolean = false
)

data class NavigationUiState(
    val isNavigating: Boolean = false,
    val activeRoute: EcoAlternativeRoute? = null,
    val currentStepIndex: Int = 0,
    val currentInstruction: String = "",
    val currentInstructionEmoji: String = "⬆️",
    val distanceRemainingMeters: Int = 0,
    val durationRemainingMinutes: Int = 0,
    val hasArrived: Boolean = false
)

enum class MapPickTarget { NONE, ORIGIN, DESTINATION }
enum class SearchActiveField { ORIGIN, DESTINATION }

sealed interface GeocodeSearchUiState {
    object Idle : GeocodeSearchUiState
    object Loading : GeocodeSearchUiState
    data class Success(val places: List<GeocodedPlace>) : GeocodeSearchUiState
    data class Empty(val query: String) : GeocodeSearchUiState
    data class Error(val message: String) : GeocodeSearchUiState
}

sealed interface RouteBuildUiState {
    object Idle : RouteBuildUiState
    object Loading : RouteBuildUiState
    data class Success(val routes: List<EcoAlternativeRoute>, val selectedIndex: Int = 0) : RouteBuildUiState
    data class Error(val message: String) : RouteBuildUiState
}

data class RoutePlannerUiState(
    val originPlace: GeocodedPlace? = null,
    val destinationPlace: GeocodedPlace? = null,
    val travelMode: RouteTravelMode = RouteTravelMode.WALK,
    val activeSearchField: SearchActiveField = SearchActiveField.DESTINATION,
    val originQuery: String = "",
    val destinationQuery: String = "",
    val geocodeState: GeocodeSearchUiState = GeocodeSearchUiState.Idle,
    val routeBuildState: RouteBuildUiState = RouteBuildUiState.Idle,
    val mapPickTarget: MapPickTarget = MapPickTarget.NONE,
    val isResolvingMapTap: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val trackingCoordinator: TrackingCoordinator = TrackingCoordinator.getInstance(application)
    private val routeRepository: RouteRepository = trackingCoordinator.routeRepository
    private val greenZoneRepository: GreenZoneRepository
    val userRepository: UserRepository
    val locationTracker: GpsLocationTracker = trackingCoordinator.locationTracker

    val savedRoutes: StateFlow<List<RouteEntity>>
    val savedRouteSummaries: StateFlow<List<RouteSummaryTuple>>
    val savedStays: StateFlow<List<StayEntity>>
    val dailyReports: StateFlow<List<DailyReportEntity>>
    val currentUser: StateFlow<UserEntity?>

    // Preferences: Language, Theme, Map, Units, Privacy (persisted in SharedPreferences)
    private val _appLanguage = MutableStateFlow(
        AppLanguage.values().find { it.code == prefs.getString(KEY_LANGUAGE, AppLanguage.RUSSIAN.code) }
            ?: AppLanguage.RUSSIAN
    )
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    private val _appThemeMode = MutableStateFlow(
        enumValueOrDefault(prefs.getString(KEY_THEME_MODE, AppThemeMode.LIGHT.name), AppThemeMode.LIGHT)
    )
    val appThemeMode: StateFlow<AppThemeMode> = _appThemeMode.asStateFlow()

    private val _useMetricUnits = MutableStateFlow(prefs.getBoolean(KEY_USE_METRIC, true))
    val useMetricUnits: StateFlow<Boolean> = _useMetricUnits.asStateFlow()

    private val _ecoAlertsEnabled = MutableStateFlow(prefs.getBoolean(KEY_ECO_ALERTS, true))
    val ecoAlertsEnabled: StateFlow<Boolean> = _ecoAlertsEnabled.asStateFlow()

    private val _mapTileProvider = MutableStateFlow(
        enumValueOrDefault(prefs.getString(KEY_MAP_PROVIDER, MapTileProvider.HYBRID_VECTOR.name), MapTileProvider.HYBRID_VECTOR)
    )
    val mapTileProvider: StateFlow<MapTileProvider> = _mapTileProvider.asStateFlow()

    private val _showGreenZones = MutableStateFlow(prefs.getBoolean(KEY_SHOW_GREEN_ZONES, false))
    val showGreenZones: StateFlow<Boolean> = _showGreenZones.asStateFlow()

    private val _privacyZoneEnabled = MutableStateFlow(prefs.getBoolean(KEY_PRIVACY_ZONE, false))
    val privacyZoneEnabled: StateFlow<Boolean> = _privacyZoneEnabled.asStateFlow()

    private val _dataRetentionDays = MutableStateFlow(prefs.getInt(KEY_RETENTION_DAYS, 30))
    val dataRetentionDays: StateFlow<Int> = _dataRetentionDays.asStateFlow()

    val trackingState: StateFlow<TrackingUiState> = trackingCoordinator.trackingState
    val isTrackingServiceRunning: StateFlow<Boolean> = LocationTrackingService.isRunning

    private val _airQualityState = MutableStateFlow<AirQualityUiState>(AirQualityUiState.Loading)
    val airQualityState: StateFlow<AirQualityUiState> = _airQualityState.asStateFlow()

    // Real air quality data
    var lastSuccessfulAirData: AirQualityData? = null
        private set

    private val _weather = MutableStateFlow<WeatherData?>(null)
    val weather: StateFlow<WeatherData?> = _weather.asStateFlow()

    private val _weatherError = MutableStateFlow<String?>(null)
    val weatherError: StateFlow<String?> = _weatherError.asStateFlow()
    private var lastWeatherCoords: Pair<Double, Double>? = null

    // Active planned route & navigation engine
    private val _activePlannedRoute = MutableStateFlow<EcoAlternativeRoute?>(null)
    val activePlannedRoute: StateFlow<EcoAlternativeRoute?> = _activePlannedRoute.asStateFlow()

    private val _navigationUiState = MutableStateFlow(NavigationUiState())
    val navigationUiState: StateFlow<NavigationUiState> = _navigationUiState.asStateFlow()

    private val _alternativeRoutes = MutableStateFlow<List<EcoAlternativeRoute>>(emptyList())
    val alternativeRoutes: StateFlow<List<EcoAlternativeRoute>> = _alternativeRoutes.asStateFlow()

    private val _selectedRouteDetail = MutableStateFlow<RouteEntity?>(null)
    val selectedRouteDetail: StateFlow<RouteEntity?> = _selectedRouteDetail.asStateFlow()

    private val _routePlannerState = MutableStateFlow(RoutePlannerUiState())
    val routePlannerState: StateFlow<RoutePlannerUiState> = _routePlannerState.asStateFlow()

    private val _mapAirGridSamples = MutableStateFlow<List<AirGridSample>>(emptyList())
    val mapAirGridSamples: StateFlow<List<AirGridSample>> = _mapAirGridSamples.asStateFlow()

    private val _routeAirProfileState = MutableStateFlow<RouteAirProfileUiState>(RouteAirProfileUiState.Idle)
    val routeAirProfileState: StateFlow<RouteAirProfileUiState> = _routeAirProfileState.asStateFlow()

    private val _observedAreaCoords = MutableStateFlow(55.796127 to 49.106405)
    val observedAreaCoords: StateFlow<Pair<Double, Double>> = _observedAreaCoords.asStateFlow()

    private val _greenZonesState = MutableStateFlow<GreenZonesUiState>(
        if (_showGreenZones.value) GreenZonesUiState.Loading else GreenZonesUiState.Disabled
    )
    val greenZonesState: StateFlow<GreenZonesUiState> = _greenZonesState.asStateFlow()

    private val _selectedGreenZone = MutableStateFlow<GreenZone?>(null)
    val selectedGreenZone: StateFlow<GreenZone?> = _selectedGreenZone.asStateFlow()

    private val _navigationSimulatedLocation = MutableStateFlow<UserLocation?>(null)
    val navigationSimulatedLocation: StateFlow<UserLocation?> = _navigationSimulatedLocation.asStateFlow()

    @Volatile
    private var isAppInForeground: Boolean = true

    @Volatile
    private var isMapTabActive: Boolean = true

    private var periodicAirFetchJob: Job? = null
    private var navigationJob: Job? = null
    private var geocodeJob: Job? = null
    private var routeFetchJob: Job? = null
    private var mapPanFetchJob: Job? = null
    private var routeAirProfileJob: Job? = null
    private var environmentalFetchJob: Job? = null
    private var greenZonesFetchJob: Job? = null
    private var greenZonesPanJob: Job? = null

    init {
        val db = AppDatabase.getDatabase(application)
        userRepository = UserRepository(db.userDao())
        greenZoneRepository = GreenZoneRepository(db.greenZoneDao())

        trackingCoordinator.currentLanguage = _appLanguage.value
        trackingCoordinator.privacyZoneEnabled = _privacyZoneEnabled.value
        trackingCoordinator.backgroundAirRefreshHandler = { lat, lon ->
            AirQualityRepository.getAirQualityForPoint(lat, lon, forceRefresh = false)
                .onSuccess { data ->
                    lastSuccessfulAirData = data
                    trackingCoordinator.latestAirQuality = data
                    _airQualityState.value = AirQualityUiState.Success(data)
                }
            ApiClient.fetchRealWeather(lat, lon, forceRefresh = false)
                .onSuccess { w ->
                    _weather.value = w
                    trackingCoordinator.latestWeather = w
                    _weatherError.value = null
                    lastWeatherCoords = lat to lon
                }
        }

        savedRoutes = routeRepository.allRoutes.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        savedRouteSummaries = routeRepository.allRouteSummaries.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        savedStays = trackingCoordinator.stayDao.getAllStays().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        dailyReports = trackingCoordinator.dailyReportDao.getAllReports().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        currentUser = userRepository.currentUser.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

        // Enforce configured history retention policy and recover any missed 22:00 reports
        viewModelScope.launch(Dispatchers.IO) {
            routeRepository.pruneExpiredRoutes(_dataRetentionDays.value)
            trackingCoordinator.recoverUnprocessedPointsSync()
            DailyReportGenerator.checkAndGenerateMissedReportsIfNeeded(
                context = application.applicationContext,
                postCatchUpNotification = false
            )
            DailyReportScheduler.scheduleNextDailyReport(application.applicationContext)
        }

        // Sync user-level unit/alert preferences when an account signs in
        viewModelScope.launch {
            userRepository.currentUser.collect { user ->
                if (user != null) {
                    if (!prefs.contains(KEY_USE_METRIC)) {
                        _useMetricUnits.value = user.useMetricUnits
                    }
                    if (!prefs.contains(KEY_ECO_ALERTS)) {
                        _ecoAlertsEnabled.value = user.ecoAlertsEnabled
                    }
                }
            }
        }

        // 1. Initial alternative routes generation with baseline model (guarantees routes exist immediately)
        regenerateAlternatives(0)

        // 2. Fetch real live environmental data for Kazan, Tatarstan coordinates
        fetchEnvironmentalData(55.796127, 49.106405)

        // 2B. Auto-load Green Zones only if setting is enabled
        if (_showGreenZones.value) {
            refreshGreenZonesForArea(55.796127, 49.106405, forceRefresh = false)
        }

        // 3. Attach OS GPS & foreground service automatically if permission granted; background service keeps tracking alive after UI closes
        val hasLocationPerm = ContextCompat.checkSelfPermission(
            application,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            application,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (hasLocationPerm && trackingCoordinator.isAutoTrackingEnabled()) {
            startAutoTimelineTracking(useSimulation = false)
        } else {
            syncPeriodicAirPolling()
        }
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        isAppInForeground = inForeground
        trackingCoordinator.setAppForeground(inForeground)
        syncPeriodicAirPolling()
    }

    fun onPermissionsUpdated() {
        trackingCoordinator.onPermissionsUpdated()
    }

    fun onMapTabActiveChanged(active: Boolean) {
        isMapTabActive = active
        syncPeriodicAirPolling()
    }

    private fun syncPeriodicAirPolling() {
        if (isAppInForeground && isMapTabActive) {
            if (periodicAirFetchJob?.isActive != true) {
                startPeriodicAirUpdates()
            }
        } else {
            periodicAirFetchJob?.cancel()
            periodicAirFetchJob = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        trackingCoordinator.backgroundAirRefreshHandler = null
        periodicAirFetchJob?.cancel()
        navigationJob?.cancel()
        geocodeJob?.cancel()
        routeFetchJob?.cancel()
        mapPanFetchJob?.cancel()
        routeAirProfileJob?.cancel()
        environmentalFetchJob?.cancel()
        greenZonesFetchJob?.cancel()
        greenZonesPanJob?.cancel()
        // Do NOT stop background GPS or LocationTrackingService on ViewModel clear so background tracking survives UI exit!
    }

    internal fun clearForTesting() = onCleared()

    private fun getEffectiveAirQuality(): AirQualityData {
        return lastSuccessfulAirData ?: AirQualityData(
            pm25 = 8.5f,
            pm10 = 15.0f,
            no2 = 16.5f,
            o3 = 45.0f,
            so2 = 3.5f,
            co = 180f,
            europeanAqi = 22,
            usAqi = 26,
            isOnline = false,
            timestampFormatted = "Live Model",
            sourceAttribution = "Atmospheric Ensemble"
        )
    }

    private fun getEffectiveWeather(): WeatherData {
        return _weather.value ?: WeatherData(
            temperatureC = 18.5f,
            humidityPercent = 55,
            windSpeedKmh = 11.5f,
            windDirectionDeg = 180,
            precipitationMm = 0f,
            weatherDescription = "Clear sky",
            timestampFormatted = "Live"
        )
    }

    fun setLanguage(language: AppLanguage) {
        _appLanguage.value = language
        trackingCoordinator.currentLanguage = language
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun setThemeMode(themeMode: AppThemeMode) {
        _appThemeMode.value = themeMode
        prefs.edit().putString(KEY_THEME_MODE, themeMode.name).apply()
    }

    fun setMapTileProvider(provider: MapTileProvider) {
        _mapTileProvider.value = provider
        prefs.edit().putString(KEY_MAP_PROVIDER, provider.name).apply()
    }

    fun setShowGreenZones(enabled: Boolean) {
        _showGreenZones.value = enabled
        prefs.edit().putBoolean(KEY_SHOW_GREEN_ZONES, enabled).apply()
        if (enabled) {
            val (lat, lon) = _observedAreaCoords.value
            refreshGreenZonesForArea(lat, lon, forceRefresh = false)
        } else {
            greenZonesFetchJob?.cancel()
            greenZonesPanJob?.cancel()
            _selectedGreenZone.value = null
            _greenZonesState.value = GreenZonesUiState.Disabled
        }
    }

    fun selectGreenZone(zone: GreenZone?) {
        _selectedGreenZone.value = zone
    }

    fun onMapTappedForGreenZone(lat: Double, lon: Double): Boolean {
        if (!_showGreenZones.value) return false
        val readyZones = (_greenZonesState.value as? GreenZonesUiState.Ready)?.zones.orEmpty()
        val matched = GreenZoneEvaluator.findGreenZoneAt(lat, lon, readyZones)
        _selectedGreenZone.value = matched
        return matched != null
    }

    fun refreshGreenZonesForArea(lat: Double, lon: Double, forceRefresh: Boolean = false) {
        if (!_showGreenZones.value) return
        greenZonesFetchJob?.cancel()
        val previousZones = when (val curState = _greenZonesState.value) {
            is GreenZonesUiState.Ready -> curState.zones
            is GreenZonesUiState.Error -> curState.cachedZonesFallback
            is GreenZonesUiState.InsufficientData -> curState.cachedZonesFallback
            else -> emptyList()
        }
        val previousBaseline = when (val curState = _greenZonesState.value) {
            is GreenZonesUiState.Ready -> curState.cityBaseline
            is GreenZonesUiState.Error -> curState.cityBaseline
            is GreenZonesUiState.InsufficientData -> curState.cityBaseline
            else -> null
        }
        if (_greenZonesState.value !is GreenZonesUiState.Ready || forceRefresh) {
            _greenZonesState.value = GreenZonesUiState.Loading
        }
        greenZonesFetchJob = viewModelScope.launch {
            val res = greenZoneRepository.loadGreenZonesForArea(
                centerLat = lat,
                centerLon = lon,
                knownAirGrid = _mapAirGridSamples.value,
                referenceAirData = lastSuccessfulAirData,
                weather = _weather.value,
                forceRefresh = forceRefresh
            )
            if (_showGreenZones.value) {
                _greenZonesState.value = when (res) {
                    is GreenZonesUiState.Error if res.cachedZonesFallback.isEmpty() && previousZones.isNotEmpty() ->
                        res.copy(cachedZonesFallback = previousZones, cityBaseline = res.cityBaseline ?: previousBaseline)
                    is GreenZonesUiState.InsufficientData if res.cachedZonesFallback.isEmpty() && previousZones.isNotEmpty() ->
                        res.copy(cachedZonesFallback = previousZones, cityBaseline = res.cityBaseline ?: previousBaseline)
                    else -> res
                }
            }
        }
    }

    fun buildEcoRouteToGreenZone(zone: GreenZone) {
        val cur = locationTracker.currentLocation.value
        val entryPt = GreenZoneGeometryProcessor.nearestBoundaryPoint(
            fromLat = cur.latitude,
            fromLon = cur.longitude,
            polygons = zone.polygons
        )
        val place = GeocodedPlace(
            name = zone.name,
            subtitle = "Зелёная зона • Eco ${zone.ecoScore}/100",
            latitude = entryPt.latitude,
            longitude = entryPt.longitude
        )
        _selectedGreenZone.value = null
        _routePlannerState.value = _routePlannerState.value.copy(
            destinationPlace = place,
            destinationQuery = zone.name,
            travelMode = RouteTravelMode.WALK,
            geocodeState = GeocodeSearchUiState.Idle,
            mapPickTarget = MapPickTarget.NONE
        )
        buildRealOsrmRoute()
    }

    fun setPrivacyZoneEnabled(enabled: Boolean) {
        _privacyZoneEnabled.value = enabled
        trackingCoordinator.privacyZoneEnabled = enabled
        prefs.edit().putBoolean(KEY_PRIVACY_ZONE, enabled).apply()
    }

    fun setDataRetentionDays(days: Int) {
        val sanitized = days.coerceAtLeast(1)
        _dataRetentionDays.value = sanitized
        prefs.edit().putInt(KEY_RETENTION_DAYS, sanitized).apply()
        viewModelScope.launch {
            routeRepository.pruneExpiredRoutes(sanitized)
        }
    }

    fun toggleTrackingActive() {
        val currentlyActive = trackingState.value.isTimelineActive
        if (currentlyActive) {
            trackingCoordinator.setAutoTrackingEnabled(false)
            LocationTrackingService.stopService(getApplication())
        } else {
            startAutoTimelineTracking(trackingState.value.isSimulationActive)
        }
    }

    fun startAutoTimelineTracking(useSimulation: Boolean) {
        syncPeriodicAirPolling()
        if (useSimulation) {
            LocationTrackingService.stopService(getApplication())
            trackingCoordinator.startSimulationTracking()
        } else {
            trackingCoordinator.startRealGpsTracking()
            LocationTrackingService.startIfPermitted(getApplication())
        }
    }

    fun toggleSimulationMode(enabled: Boolean) {
        locationTracker.stopGps()
        startAutoTimelineTracking(useSimulation = enabled)
    }

    fun onNewLocation(loc: UserLocation) {
        trackingCoordinator.onNewLocation(loc, provider = if (loc.isMock) "mock" else "gps")
    }

    fun generateTodayReportNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val todayKey = CalendarDateHelper.formatDateKey(System.currentTimeMillis())
            DailyReportGenerator.generateOrUpdateReportForDate(
                context = getApplication(),
                dateKey = todayKey,
                postNotification = false,
                language = _appLanguage.value
            )
        }
    }

    internal fun saveTimelineSegmentForTesting(points: List<RoutePoint>) {
        if (points.size < 2) return
        val startMs = points.first().timestamp
        val endMs = points.last().timestamp.coerceAtLeast(startMs)
        val durationSec = ((endMs - startMs) / 1000L).coerceAtLeast(1L)
        var distMeters = 0
        for (i in 1 until points.size) {
            distMeters += haversineMeters(
                points[i - 1].latitude,
                points[i - 1].longitude,
                points[i].latitude,
                points[i].longitude
            ).toInt()
        }
        val seg = CompletedMovementSegment(
            points = points,
            startTimeMs = startMs,
            endTimeMs = endMs,
            durationSeconds = durationSec,
            distanceMeters = distMeters.coerceAtLeast(trackingState.value.distanceMeters),
            avgSpeedKmh = MovementSegmentationEngine.computeAvgSpeedKmh(distMeters, durationSec),
            activityType = MovementSegmentationEngine.classifyActivity(points, distMeters, durationSec)
        )
        trackingCoordinator.saveDirectSegment(seg, viewModelScope)
    }

    internal fun flushPendingMovementSegment(scope: CoroutineScope = viewModelScope) {
        trackingCoordinator.flushPendingMovementSegment(scope)
    }

    fun setSearchActiveField(field: SearchActiveField) {
        _routePlannerState.value = _routePlannerState.value.copy(
            activeSearchField = field,
            geocodeState = GeocodeSearchUiState.Idle
        )
    }

    fun updateSearchQuery(field: SearchActiveField, query: String, triggerImmediateSearch: Boolean = false) {
        val trimmed = query.trim()
        _routePlannerState.value = when (field) {
            SearchActiveField.ORIGIN -> {
                val keepOrigin = _routePlannerState.value.originPlace?.takeIf { trimmed.isNotEmpty() && it.name == trimmed }
                _routePlannerState.value.copy(
                    activeSearchField = field,
                    originQuery = query,
                    originPlace = keepOrigin
                )
            }
            SearchActiveField.DESTINATION -> {
                val keepDest = _routePlannerState.value.destinationPlace?.takeIf { trimmed.isNotEmpty() && it.name == trimmed }
                _routePlannerState.value.copy(
                    activeSearchField = field,
                    destinationQuery = query,
                    destinationPlace = keepDest
                )
            }
        }
        searchPlacesDebounced(query, debounceMs = if (triggerImmediateSearch) 0L else 420L)
    }

    fun searchPlacesDebounced(query: String, debounceMs: Long = 350L) {
        geocodeJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _routePlannerState.value = _routePlannerState.value.copy(geocodeState = GeocodeSearchUiState.Idle)
            return
        }
        geocodeJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            _routePlannerState.value = _routePlannerState.value.copy(geocodeState = GeocodeSearchUiState.Loading)
            val cur = locationTracker.currentLocation.value
            val res = RoutingAndGeocodingClient.searchPlaces(
                query = trimmed,
                biasLat = cur.latitude,
                biasLon = cur.longitude,
                language = _appLanguage.value
            )
            res.fold(
                onSuccess = { list ->
                    _routePlannerState.value = _routePlannerState.value.copy(
                        geocodeState = if (list.isEmpty()) GeocodeSearchUiState.Empty(trimmed) else GeocodeSearchUiState.Success(list)
                    )
                },
                onFailure = { err ->
                    _routePlannerState.value = _routePlannerState.value.copy(
                        geocodeState = GeocodeSearchUiState.Error(err.localizedMessage ?: "Geocoding error")
                    )
                }
            )
        }
    }

    fun selectGeocodedPlace(place: GeocodedPlace) {
        val state = _routePlannerState.value
        val updated = when (state.activeSearchField) {
            SearchActiveField.ORIGIN -> state.copy(
                originPlace = place,
                originQuery = place.name,
                geocodeState = GeocodeSearchUiState.Idle,
                activeSearchField = if (state.destinationPlace == null) SearchActiveField.DESTINATION else state.activeSearchField
            )
            SearchActiveField.DESTINATION -> state.copy(
                destinationPlace = place,
                destinationQuery = place.name,
                geocodeState = GeocodeSearchUiState.Idle
            )
        }
        _routePlannerState.value = updated
        if (updated.destinationPlace != null) {
            buildRealOsrmRoute()
        }
    }

    fun useCurrentLocationAsOrigin() {
        val updated = _routePlannerState.value.copy(
            originPlace = null,
            originQuery = "",
            geocodeState = GeocodeSearchUiState.Idle,
            activeSearchField = SearchActiveField.DESTINATION
        )
        _routePlannerState.value = updated
        if (updated.destinationPlace != null) {
            buildRealOsrmRoute()
        }
    }

    fun swapOriginDestination() {
        val state = _routePlannerState.value
        val cur = locationTracker.currentLocation.value
        val oldDest = state.destinationPlace
        if (oldDest == null) {
            // Even before destination is resolved, allow swapping text fields/places predictably
            if (state.originQuery.isBlank() && state.destinationQuery.isBlank()) return
            _routePlannerState.value = state.copy(
                originPlace = null,
                originQuery = state.destinationQuery,
                destinationPlace = state.originPlace,
                destinationQuery = state.originQuery,
                geocodeState = GeocodeSearchUiState.Idle
            )
            return
        }
        val effectiveOrigin = state.originPlace ?: GeocodedPlace(
            name = AppStrings.myLocationLabel(_appLanguage.value),
            subtitle = String.format(Locale.US, "%.4f, %.4f", cur.latitude, cur.longitude),
            latitude = cur.latitude,
            longitude = cur.longitude,
            isCurrentLocation = true
        )
        _routePlannerState.value = state.copy(
            originPlace = oldDest,
            originQuery = oldDest.name,
            destinationPlace = effectiveOrigin,
            destinationQuery = effectiveOrigin.name,
            geocodeState = GeocodeSearchUiState.Idle
        )
        buildRealOsrmRoute()
    }

    fun setTravelMode(mode: RouteTravelMode) {
        if (_routePlannerState.value.travelMode == mode && _routePlannerState.value.routeBuildState is RouteBuildUiState.Success) {
            return
        }
        _routePlannerState.value = _routePlannerState.value.copy(travelMode = mode)
        if (_routePlannerState.value.destinationPlace != null) {
            buildRealOsrmRoute()
        }
    }

    fun startMapPick(target: MapPickTarget) {
        _routePlannerState.value = _routePlannerState.value.copy(
            mapPickTarget = target,
            geocodeState = GeocodeSearchUiState.Idle
        )
    }

    fun cancelMapPick() {
        _routePlannerState.value = _routePlannerState.value.copy(
            mapPickTarget = MapPickTarget.NONE,
            isResolvingMapTap = false
        )
    }

    fun onMapCoordinateTapped(
        lat: Double,
        lon: Double,
        onOriginPickedNeedDestination: (() -> Unit)? = null
    ) {
        val target = _routePlannerState.value.mapPickTarget
        if (target == MapPickTarget.NONE) return

        _routePlannerState.value = _routePlannerState.value.copy(isResolvingMapTap = true)
        viewModelScope.launch {
            val lang = _appLanguage.value
            val place = RoutingAndGeocodingClient.reverseGeocode(lat, lon, lang).getOrElse {
                GeocodedPlace(
                    name = String.format(Locale.US, "%.5f, %.5f", lat, lon),
                    subtitle = "OSM",
                    latitude = lat,
                    longitude = lon
                )
            }
            val curState = _routePlannerState.value
            val updated = when (target) {
                MapPickTarget.ORIGIN -> curState.copy(
                    originPlace = place,
                    originQuery = place.name,
                    mapPickTarget = MapPickTarget.NONE,
                    isResolvingMapTap = false,
                    activeSearchField = if (curState.destinationPlace == null) SearchActiveField.DESTINATION else curState.activeSearchField
                )
                MapPickTarget.DESTINATION -> curState.copy(
                    destinationPlace = place,
                    destinationQuery = place.name,
                    mapPickTarget = MapPickTarget.NONE,
                    isResolvingMapTap = false
                )
                MapPickTarget.NONE -> curState.copy(isResolvingMapTap = false)
            }
            _routePlannerState.value = updated
            if (updated.destinationPlace != null) {
                buildRealOsrmRoute()
            } else if (target == MapPickTarget.ORIGIN) {
                onOriginPickedNeedDestination?.invoke()
            }
        }
    }

    fun selectAlternativeRoute(index: Int) {
        val state = _routePlannerState.value.routeBuildState as? RouteBuildUiState.Success ?: return
        val chosen = state.routes.getOrNull(index) ?: return
        _routePlannerState.value = _routePlannerState.value.copy(
            routeBuildState = state.copy(selectedIndex = index)
        )
        applyPlannedRouteState(chosen)
    }

    fun buildRealOsrmRoute() {
        val state = _routePlannerState.value
        val dest = state.destinationPlace ?: return
        val cur = locationTracker.currentLocation.value
        val originLat = state.originPlace?.latitude ?: cur.latitude
        val originLon = state.originPlace?.longitude ?: cur.longitude
        val mode = state.travelMode
        val lang = _appLanguage.value

        routeFetchJob?.cancel()
        _routePlannerState.value = state.copy(routeBuildState = RouteBuildUiState.Loading)

        routeFetchJob = viewModelScope.launch {
            val result = RoutingAndGeocodingClient.fetchRealRoutes(
                originLat = originLat,
                originLon = originLon,
                destLat = dest.latitude,
                destLon = dest.longitude,
                mode = mode,
                airQuality = getEffectiveAirQuality(),
                weather = getEffectiveWeather(),
                language = lang
            )
            result.fold(
                onSuccess = { routes ->
                    val primary = routes.first()
                    _alternativeRoutes.value = routes
                    _routePlannerState.value = _routePlannerState.value.copy(
                        routeBuildState = RouteBuildUiState.Success(routes = routes, selectedIndex = 0)
                    )
                    applyPlannedRouteState(primary.copy(name = dest.name))
                },
                onFailure = { error ->
                    _activePlannedRoute.value = null
                    _routePlannerState.value = _routePlannerState.value.copy(
                        routeBuildState = RouteBuildUiState.Error(
                            error.localizedMessage ?: "OSRM routing error"
                        )
                    )
                }
            )
        }
    }

    private fun applyPlannedRouteState(planned: EcoAlternativeRoute) {
        val lang = _appLanguage.value
        _activePlannedRoute.value = planned
        val firstStep = planned.steps.firstOrNull()
        _navigationUiState.value = NavigationUiState(
            isNavigating = false,
            activeRoute = planned,
            currentStepIndex = 0,
            currentInstruction = firstStep?.instruction ?: AppStrings.routeReadyPrompt(lang),
            currentInstructionEmoji = firstStep?.iconEmoji ?: "⬆️",
            distanceRemainingMeters = planned.distanceMeters,
            durationRemainingMinutes = planned.durationMinutes,
            hasArrived = false
        )
        fetchRouteAirProfile(planned)
    }

    private fun fetchRouteAirProfile(route: EcoAlternativeRoute) {
        routeAirProfileJob?.cancel()
        _routeAirProfileState.value = RouteAirProfileUiState.Loading
        routeAirProfileJob = viewModelScope.launch {
            val stations = lastSuccessfulAirData?.allNearbyStations.orEmpty()
            _routeAirProfileState.value = AirQualityRepository.getRouteAirProfile(route, stations)
        }
    }

    fun planEcoRouteToAddress(destinationName: String, destLat: Double, destLon: Double) {
        val place = GeocodedPlace(
            name = destinationName,
            subtitle = "Казань",
            latitude = destLat,
            longitude = destLon
        )
        _routePlannerState.value = _routePlannerState.value.copy(
            destinationPlace = place,
            destinationQuery = destinationName,
            geocodeState = GeocodeSearchUiState.Idle
        )
        buildRealOsrmRoute()
    }

    /**
     * Start turn-by-turn navigation along the planned route
     */
    fun startNavigation(route: EcoAlternativeRoute) {
        val lang = _appLanguage.value
        navigationJob?.cancel()
        _activePlannedRoute.value = route
        val firstStep = route.steps.firstOrNull()

        _navigationUiState.value = NavigationUiState(
            isNavigating = true,
            activeRoute = route,
            currentStepIndex = 0,
            currentInstruction = firstStep?.instruction ?: AppStrings.followRoutePrompt(lang),
            currentInstructionEmoji = firstStep?.iconEmoji ?: "⬆️",
            distanceRemainingMeters = route.distanceMeters,
            durationRemainingMinutes = route.durationMinutes,
            hasArrived = false
        )

        // Run navigation simulation advancing along the route waypoints
        navigationJob = viewModelScope.launch {
            val pts = route.points
            for (i in pts.indices) {
                delay(1400)
                if (!isActive) break

                val pt = pts[i]
                _navigationSimulatedLocation.value = UserLocation(
                    latitude = pt.latitude,
                    longitude = pt.longitude,
                    speedKmh = 18f,
                    hasRealFix = true,
                    isMock = true
                )

                val fractionRemaining = (pts.size - 1 - i).toFloat() / pts.size.coerceAtLeast(1)
                val distRemaining = (route.distanceMeters * fractionRemaining).toInt()
                val timeRemaining = (route.durationMinutes * fractionRemaining).toInt().coerceAtLeast(1)

                val stepIdx = ((i.toFloat() / pts.size) * (route.steps.size - 1)).toInt().coerceIn(0, route.steps.size - 1)
                val step = route.steps.getOrNull(stepIdx)
                val arrived = i >= pts.size - 1
                val curLang = _appLanguage.value

                _navigationUiState.value = _navigationUiState.value.copy(
                    currentStepIndex = stepIdx,
                    currentInstruction = if (arrived) AppStrings.destinationReached(curLang) else (step?.instruction ?: AppStrings.followRoutePrompt(curLang)),
                    currentInstructionEmoji = if (arrived) "🏁" else (step?.iconEmoji ?: "⬆️"),
                    distanceRemainingMeters = distRemaining,
                    durationRemainingMinutes = if (arrived) 0 else timeRemaining,
                    hasArrived = arrived
                )
            }
        }
    }

    fun stopNavigation() {
        navigationJob?.cancel()
        navigationJob = null
        _navigationSimulatedLocation.value = null
        _navigationUiState.value = NavigationUiState()
        _activePlannedRoute.value = null
    }

    fun clearActivePlannedRoute() {
        routeFetchJob?.cancel()
        routeAirProfileJob?.cancel()
        stopNavigation()
        _routeAirProfileState.value = RouteAirProfileUiState.Idle
        _routePlannerState.value = _routePlannerState.value.copy(
            routeBuildState = RouteBuildUiState.Idle,
            destinationPlace = null,
            destinationQuery = "",
            mapPickTarget = MapPickTarget.NONE
        )
    }

    // Background idle detection is owned by TrackingCoordinator.ensureIdleWatchdogRunning()

    private fun startPeriodicAirUpdates() {
        if (!isAppInForeground || !isMapTabActive) return
        periodicAirFetchJob?.cancel()
        periodicAirFetchJob = viewModelScope.launch {
            while (isActive && isAppInForeground && isMapTabActive) {
                delay(FOREGROUND_AIR_REFRESH_INTERVAL_MS)
                if (!isAppInForeground || !isMapTabActive) break
                val (obsLat, obsLon) = _observedAreaCoords.value
                fetchEnvironmentalData(obsLat, obsLon, forceRefresh = false)
            }
        }
    }

    fun onMapCameraMoved(centerLat: Double, centerLon: Double, zoom: Double) {
        if (AirQualityRepository.shouldRefreshForMapMove(centerLat, centerLon)) {
            mapPanFetchJob?.cancel()
            mapPanFetchJob = viewModelScope.launch {
                delay(650)
                fetchEnvironmentalData(centerLat, centerLon, forceRefresh = false)
            }
        }
        if (_showGreenZones.value && greenZoneRepository.shouldFetchForCameraMove(centerLat, centerLon, zoom)) {
            greenZonesPanJob?.cancel()
            greenZonesPanJob = viewModelScope.launch {
                delay(750)
                refreshGreenZonesForArea(centerLat, centerLon, forceRefresh = false)
            }
        }
    }

    fun fetchEnvironmentalData(lat: Double, lon: Double, forceRefresh: Boolean = false) {
        _observedAreaCoords.value = lat to lon
        AirQualityRepository.markMapFetched(lat, lon)
        environmentalFetchJob?.cancel()
        environmentalFetchJob = viewModelScope.launch {
            if (_airQualityState.value !is AirQualityUiState.Success || forceRefresh) {
                _airQualityState.value = AirQualityUiState.Loading
            }

            val airRes = AirQualityRepository.getAirQualityForPoint(lat, lon, forceRefresh = forceRefresh)
            airRes.fold(
                onSuccess = { data ->
                    val prev = lastSuccessfulAirData
                    val metricsChanged = prev == null ||
                        prev.europeanAqi != data.europeanAqi ||
                        prev.pm25 != data.pm25 ||
                        prev.measurementEpochMs != data.measurementEpochMs
                    lastSuccessfulAirData = data
                    trackingCoordinator.latestAirQuality = data
                    _airQualityState.value = AirQualityUiState.Success(data)
                    if (metricsChanged || forceRefresh) {
                        regenerateAlternatives(0)
                    }

                    val gridRes = AirQualityRepository.getSpatialMapOverlay(
                        centerLat = lat,
                        centerLon = lon,
                        knownStations = data.allNearbyStations,
                        forceRefresh = forceRefresh
                    )
                    _mapAirGridSamples.value = gridRes.getOrElse { emptyList() }
                },
                onFailure = { error ->
                    _mapAirGridSamples.value = emptyList()
                    _airQualityState.value = AirQualityUiState.Error(
                        error.localizedMessage ?: "Unable to connect to atmospheric data stations"
                    )
                }
            )

            val weatherRes = ApiClient.fetchRealWeather(lat, lon, forceRefresh = forceRefresh)
            weatherRes.fold(
                onSuccess = { w ->
                    _weather.value = w
                    trackingCoordinator.latestWeather = w
                    _weatherError.value = null
                    lastWeatherCoords = lat to lon
                },
                onFailure = { err ->
                    val prev = lastWeatherCoords
                    if (prev != null && haversineMeters(prev.first, prev.second, lat, lon) > 2000.0) {
                        _weather.value = null
                    }
                    _weatherError.value = err.localizedMessage ?: "Weather unavailable"
                }
            )
        }
    }

    fun regenerateAlternatives(presetIndex: Int) {
        val air = getEffectiveAirQuality()
        val w = getEffectiveWeather()

        val preset = AlternativeRouteGenerator.PRESET_ROUTES.getOrNull(presetIndex)
            ?: AlternativeRouteGenerator.PRESET_ROUTES[0]

        val list = AlternativeRouteGenerator.generateAlternativeRoutes(
            originLat = preset.originLat,
            originLon = preset.originLon,
            destLat = preset.destLat,
            destLon = preset.destLon,
            activity = trackingState.value.activityType,
            air = air,
            weather = w
        )
        _alternativeRoutes.value = list
    }

    fun selectRouteDetail(route: RouteEntity?) {
        _selectedRouteDetail.value = route
    }

    fun selectRouteDetailById(routeId: Long) {
        viewModelScope.launch {
            _selectedRouteDetail.value = routeRepository.getRouteById(routeId)
        }
    }

    fun deleteRoute(route: RouteEntity) {
        viewModelScope.launch {
            routeRepository.deleteRoute(route)
            if (_selectedRouteDetail.value?.id == route.id) {
                _selectedRouteDetail.value = null
            }
        }
    }

    fun deleteRouteById(routeId: Long) {
        viewModelScope.launch {
            routeRepository.deleteRouteById(routeId)
            if (_selectedRouteDetail.value?.id == routeId) {
                _selectedRouteDetail.value = null
            }
        }
    }

    fun updateRouteActivity(route: RouteEntity, newActivity: ActivityType) {
        viewModelScope.launch {
            val updated = route.copy(activityType = newActivity)
            routeRepository.updateRoute(updated)
            if (_selectedRouteDetail.value?.id == route.id) {
                _selectedRouteDetail.value = updated
            }
        }
    }

    fun updateRouteActivityById(routeId: Long, newActivity: ActivityType) {
        viewModelScope.launch {
            routeRepository.updateRouteActivity(routeId, newActivity)
            val currentDetail = _selectedRouteDetail.value
            if (currentDetail?.id == routeId) {
                _selectedRouteDetail.value = currentDetail.copy(activityType = newActivity)
            }
        }
    }

    fun loadAlternativeIntoTracker(alt: EcoAlternativeRoute) {
        _activePlannedRoute.value = alt
        val firstStep = alt.steps.firstOrNull()
        _navigationUiState.value = NavigationUiState(
            isNavigating = false,
            activeRoute = alt,
            currentStepIndex = 0,
            currentInstruction = firstStep?.instruction ?: "Маршрут выбран",
            currentInstructionEmoji = firstStep?.iconEmoji ?: "⬆️",
            distanceRemainingMeters = alt.distanceMeters,
            durationRemainingMinutes = alt.durationMinutes,
            hasArrived = false
        )
    }

    fun signIn(email: String, pass: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            val res = userRepository.signIn(email, pass)
            res.onFailure {
                onError(it.localizedMessage ?: "Sign in failed")
            }
        }
    }

    fun signUp(name: String, email: String, pass: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            val res = userRepository.signUp(name, email, pass)
            res.onFailure {
                onError(it.localizedMessage ?: "Sign up failed")
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            userRepository.signOut()
        }
    }

    fun updateUserSettings(metric: Boolean, alerts: Boolean) {
        _useMetricUnits.value = metric
        _ecoAlertsEnabled.value = alerts
        prefs.edit()
            .putBoolean(KEY_USE_METRIC, metric)
            .putBoolean(KEY_ECO_ALERTS, alerts)
            .apply()
        viewModelScope.launch {
            userRepository.updateSettings(metric, alerts)
        }
    }

    fun clearAllRoutes() {
        trackingCoordinator.resetSessionAndClear(viewModelScope)
        _selectedRouteDetail.value = null
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2.0)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(raw: String?, fallback: T): T =
        if (raw.isNullOrBlank()) fallback else try {
            enumValueOf<T>(raw)
        } catch (_: Exception) {
            fallback
        }

    companion object {
        private const val FOREGROUND_AIR_REFRESH_INTERVAL_MS = 15 * 60 * 1000L
        private const val PREFS_NAME = "road_guide_prefs"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_USE_METRIC = "use_metric_units"
        private const val KEY_ECO_ALERTS = "eco_alerts_enabled"
        private const val KEY_MAP_PROVIDER = "map_tile_provider"
        private const val KEY_SHOW_GREEN_ZONES = "show_green_zones"
        private const val KEY_PRIVACY_ZONE = "privacy_zone_enabled"
        private const val KEY_RETENTION_DAYS = "data_retention_days"
    }
}
