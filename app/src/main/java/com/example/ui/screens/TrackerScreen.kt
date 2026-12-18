package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.api.GeocodedPlace
import com.example.data.api.RouteTravelMode
import com.example.data.model.AirGridSample
import com.example.data.model.AirQualityUiState
import com.example.data.model.CityAirBaseline
import com.example.data.model.EcoAlternativeRoute
import com.example.data.model.GreenZone
import com.example.data.model.GreenZonesUiState
import com.example.data.model.RouteAirProfileUiState
import com.example.data.model.WeatherData
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.domain.GreenZoneEvaluator
import com.example.domain.SolarCalculator
import com.example.domain.UserLocation
import com.example.ui.GeocodeSearchUiState
import com.example.ui.MapPickTarget
import com.example.ui.NavigationUiState
import com.example.ui.RouteBuildUiState
import com.example.ui.RoutePlannerUiState
import com.example.ui.SearchActiveField
import com.example.ui.TrackingUiState
import com.example.ui.components.EcoMapView
import com.example.ui.components.MapTileProvider
import com.example.ui.theme.BrandMoveGreenDark
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandSignalLime
import com.example.ui.theme.BrandSoftWhite
import com.example.ui.theme.FigmaDividerColor
import com.example.ui.theme.FigmaHandleColor
import com.example.ui.theme.FigmaMintContainer
import com.example.ui.theme.FigmaPrimaryGreen
import com.example.ui.theme.FigmaSubtleCard
import java.util.Locale

enum class MapDetailSheetType {
    NONE,
    WEATHER,
    WIND,
    AIR_QUALITY,
    RAIN,
    SUN
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerScreen(
    trackingState: TrackingUiState,
    currentLocation: UserLocation,
    airQualityState: AirQualityUiState,
    weather: WeatherData?,
    activePlannedRoute: EcoAlternativeRoute?,
    alternativeRoutes: List<EcoAlternativeRoute>,
    navigationState: NavigationUiState,
    language: AppLanguage,
    useMetricUnits: Boolean,
    mapTileProvider: MapTileProvider,
    isSearchOpen: Boolean,
    onToggleSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onPlanRoute: (name: String, lat: Double, lon: Double) -> Unit,
    onClearPlannedRoute: () -> Unit,
    onStartNavigation: (EcoAlternativeRoute) -> Unit,
    onStopNavigation: () -> Unit,
    onSelectPreset: (Int) -> Unit,
    onApplyRouteToTracker: (EcoAlternativeRoute) -> Unit,
    onToggleTrackingActive: () -> Unit,
    onRefreshAirQuality: () -> Unit,
    routePlannerState: RoutePlannerUiState = RoutePlannerUiState(),
    mapAirGridSamples: List<AirGridSample> = emptyList(),
    routeAirProfileState: RouteAirProfileUiState = RouteAirProfileUiState.Idle,
    onMapCameraMoved: ((Double, Double, Double) -> Unit)? = null,
    onRecenterAirFetch: ((Double, Double) -> Unit)? = null,
    onSearchFieldFocus: (SearchActiveField) -> Unit = {},
    onUpdateSearchQuery: (SearchActiveField, String, Boolean) -> Unit = { _, _, _ -> },
    onSelectGeocodedPlace: (GeocodedPlace) -> Unit = {},
    onUseCurrentLocationOrigin: () -> Unit = {},
    onSwapOriginDestination: () -> Unit = {},
    onTravelModeChange: (RouteTravelMode) -> Unit = {},
    onStartMapPick: (MapPickTarget) -> Unit = {},
    onCancelMapPick: () -> Unit = {},
    onMapCoordinateTapped: (Double, Double) -> Unit = { _, _ -> },
    onSelectAlternativeRoute: (Int) -> Unit = {},
    onRetryBuildRoute: () -> Unit = {},
    isMapTabActive: Boolean = true,
    weatherError: String? = null,
    mapBearingDegreesOverride: Float? = null,
    onMapBearingUpdated: ((Float) -> Unit)? = null,
    showGreenZones: Boolean = false,
    greenZonesState: GreenZonesUiState = GreenZonesUiState.Disabled,
    selectedGreenZone: GreenZone? = null,
    onGreenZoneSelected: (GreenZone?) -> Unit = {},
    onBuildRouteToGreenZone: (GreenZone) -> Unit = {},
    onRefreshGreenZones: () -> Unit = {}
) {
    var isCardsExpanded by remember { mutableStateOf(false) }
    var activeDetailSheet by remember { mutableStateOf(MapDetailSheetType.NONE) }
    var greenZoneAirDetailZone by remember { mutableStateOf<GreenZone?>(null) }
    var zoomLevel by remember { mutableIntStateOf(15) }
    var internalMapBearingDegrees by remember { mutableFloatStateOf(0f) }
    val mapBearingDegrees = mapBearingDegreesOverride ?: internalMapBearingDegrees
    var resetNorthTrigger by remember { mutableIntStateOf(0) }
    val focusManager = LocalFocusManager.current

    val displayedGreenZones: List<GreenZone> = when {
        !showGreenZones -> emptyList()
        greenZonesState is GreenZonesUiState.Ready -> greenZonesState.zones
        greenZonesState is GreenZonesUiState.InsufficientData -> greenZonesState.cachedZonesFallback
        greenZonesState is GreenZonesUiState.Error -> greenZonesState.cachedZonesFallback
        else -> emptyList()
    }
    val activeCityBaseline: CityAirBaseline? = when (greenZonesState) {
        is GreenZonesUiState.Ready -> greenZonesState.cityBaseline
        is GreenZonesUiState.InsufficientData -> greenZonesState.cityBaseline
        is GreenZonesUiState.Error -> greenZonesState.cityBaseline
        else -> null
    }

    // Gesture back navigation inside Map screen (active only when Map tab is foreground)
    BackHandler(
        enabled = isMapTabActive && (
            greenZoneAirDetailZone != null ||
                selectedGreenZone != null ||
                activeDetailSheet != MapDetailSheetType.NONE ||
                routePlannerState.mapPickTarget != MapPickTarget.NONE ||
                isCardsExpanded ||
                isSearchOpen
            )
    ) {
        when {
            greenZoneAirDetailZone != null -> greenZoneAirDetailZone = null
            selectedGreenZone != null -> onGreenZoneSelected(null)
            activeDetailSheet != MapDetailSheetType.NONE -> activeDetailSheet = MapDetailSheetType.NONE
            routePlannerState.mapPickTarget != MapPickTarget.NONE -> onCancelMapPick()
            isSearchOpen -> onCloseSearch()
            isCardsExpanded -> isCardsExpanded = false
        }
    }

    val destinationSuggestions = remember {
        listOf(
            GeocodedPlace("Казанский Кремль", "Кремлёвская ул., Казань", 55.7985, 49.1052),
            GeocodedPlace("Улица Баумана", "Вахитовский район, Казань", 55.7915, 49.1155),
            GeocodedPlace("Парк Горького", "ул. Николая Ершова, Казань", 55.7972, 49.1517),
            GeocodedPlace("КФУ (Главное здание)", "Кремлёвская ул., 18, Казань", 55.7908, 49.1218),
            GeocodedPlace("Озеро Нижний Кабан", "Набережная Кабана, Казань", 55.7820, 49.1210)
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tracker_fullscreen_container")
    ) {
        val screenHeight = maxHeight

        // 1. FULLSCREEN EDGE-TO-EDGE REAL MAPLIBRE MAP
        // Главная карта показывает только текущую геопозицию и явно построенный маршрут планировщика;
        // история перемещений и трек движения в реальном времени не рисуются на главной карте.
        val displayPoints = activePlannedRoute?.points.orEmpty()
        val originLat = routePlannerState.originPlace?.latitude
            ?: activePlannedRoute?.points?.firstOrNull()?.latitude
        val originLon = routePlannerState.originPlace?.longitude
            ?: activePlannedRoute?.points?.firstOrNull()?.longitude
        val destLat = routePlannerState.destinationPlace?.latitude
            ?: activePlannedRoute?.points?.lastOrNull()?.latitude
        val destLon = routePlannerState.destinationPlace?.longitude
            ?: activePlannedRoute?.points?.lastOrNull()?.longitude

        val routeAlternativesForMap = (routePlannerState.routeBuildState as? RouteBuildUiState.Success)?.routes
            ?: emptyList()

        EcoMapView(
            modifier = Modifier.fillMaxSize(),
            points = displayPoints,
            alternativeRoutes = routeAlternativesForMap,
            selectedRouteId = activePlannedRoute?.id,
            currentLat = currentLocation.latitude,
            currentLon = currentLocation.longitude,
            originLat = originLat,
            originLon = originLon,
            destinationLat = destLat,
            destinationLon = destLon,
            isRecording = trackingState.isTimelineActive,
            externalZoomLevel = zoomLevel,
            onZoomLevelChange = { zoomLevel = it },
            externalMapProvider = mapTileProvider,
            showBuiltInControls = false,
            roundedCorners = false,
            resetNorthTrigger = resetNorthTrigger,
            onBearingChanged = { newBearing ->
                internalMapBearingDegrees = newBearing
                onMapBearingUpdated?.invoke(newBearing)
            },
            airGridSamples = mapAirGridSamples,
            isMapVisible = isMapTabActive,
            onMapCameraMoved = onMapCameraMoved,
            onMapClick = if (routePlannerState.mapPickTarget != MapPickTarget.NONE) {
                { lat, lon -> onMapCoordinateTapped(lat, lon) }
            } else {
                null
            },
            greenZones = displayedGreenZones,
            showGreenZones = showGreenZones,
            selectedGreenZoneId = selectedGreenZone?.id,
            onGreenZoneClick = onGreenZoneSelected
        )

        // 2. TOP FLOATING OVERLAYS (Respectfully padded below status bar & camera cutout)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Top-Left: Road Guide Brand + Tracking Status Pill
            Column(
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                    shadowElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RoadGuidePinLogo(sizeDp = 24.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Road Guide",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (MaterialTheme.colorScheme.primary == BrandSignalLime) BrandSignalLime else FigmaPrimaryGreen
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onToggleTrackingActive() }
                        .testTag("tracking_status_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    if (trackingState.isTimelineActive) FigmaPrimaryGreen
                                    else Color(0xFF9AA7A0)
                                )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (trackingState.isTimelineActive)
                                AppStrings.trackingActiveShort(language)
                            else AppStrings.trackingOffShort(language),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (showGreenZones) {
                    val isRu = language == AppLanguage.RUSSIAN
                    val statusBannerText = when (greenZonesState) {
                        is GreenZonesUiState.Loading -> if (isRu) "Загрузка зелёных зон..." else "Loading green zones..."
                        is GreenZonesUiState.InsufficientData -> greenZonesState.reason
                        is GreenZonesUiState.Error -> greenZonesState.message
                        is GreenZonesUiState.Ready -> when {
                            greenZonesState.statusNote != null -> greenZonesState.statusNote
                            greenZonesState.isFromOfflineCache -> if (isRu) "Зелёные зоны (офлайн-кэш)" else "Green Zones (offline cache)"
                            else -> null
                        }
                        GreenZonesUiState.Disabled -> null
                    }
                    if (!statusBannerText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .clickable { onRefreshGreenZones() }
                                .testTag("green_zones_status_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (greenZonesState is GreenZonesUiState.Loading) {
                                    CircularProgressIndicator(
                                        color = FigmaPrimaryGreen,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(13.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Eco,
                                        contentDescription = null,
                                        tint = FigmaPrimaryGreen,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = statusBannerText,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2A. CENTER-RIGHT VERTICAL MAP CONTROLS (+, -, Search, and Dynamic Compass when rotated)
        val isMapRotated = kotlin.math.abs(mapBearingDegrees) >= 1.5f
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(end = 16.dp)
                .semantics {
                    stateDescription = "zoom=$zoomLevel,bearing=${kotlin.math.round(mapBearingDegrees).toInt()}"
                }
                .testTag("map_controls_column"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MapCircleControlButton(
                icon = Icons.Default.Add,
                contentDescription = "Zoom In",
                tag = "zoom_in_button",
                onClick = { zoomLevel = (zoomLevel + 1).coerceAtMost(19) }
            )
            Spacer(modifier = Modifier.height(10.dp))
            MapCircleControlButton(
                icon = Icons.Default.Remove,
                contentDescription = "Zoom Out",
                tag = "zoom_out_button",
                onClick = { zoomLevel = (zoomLevel - 1).coerceAtLeast(3) }
            )
            Spacer(modifier = Modifier.height(10.dp))
            MapCircleControlButton(
                icon = Icons.Default.Search,
                contentDescription = "Search Address",
                tag = "top_search_button",
                isHighlighted = isSearchOpen,
                onClick = onToggleSearch
            )
            AnimatedVisibility(
                visible = isMapRotated,
                enter = fadeIn(animationSpec = tween(220)) + expandVertically(animationSpec = tween(220)),
                exit = fadeOut(animationSpec = tween(220)) + shrinkVertically(animationSpec = tween(220))
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(modifier = Modifier.height(10.dp))
                    MapCompassControlButton(
                        bearingDegrees = mapBearingDegrees,
                        contentDescription = AppStrings.compassNorthUpLabel(language),
                        onClick = { resetNorthTrigger++ }
                    )
                }
            }
        }

        // 2B. MAP COORDINATE PICKING MODE BANNER
        AnimatedVisibility(
            visible = routePlannerState.mapPickTarget != MapPickTarget.NONE,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 96.dp, start = 16.dp, end = 72.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF2E7D32),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth().testTag("map_pick_mode_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        if (routePlannerState.isResolvingMapTap) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.Default.EditLocationAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = when {
                                routePlannerState.isResolvingMapTap -> AppStrings.reverseGeocodingLabel(language)
                                routePlannerState.mapPickTarget == MapPickTarget.ORIGIN -> AppStrings.tapMapOriginHint(language)
                                else -> AppStrings.tapMapDestinationHint(language)
                            },
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onCancelMapPick() }
                            .testTag("cancel_map_pick_button")
                    ) {
                        Text(
                            text = AppStrings.cancelLabel(language),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 3. ORIGIN / DESTINATION SEARCH & ROUTE PLANNER OVERLAY
        AnimatedVisibility(
            visible = isSearchOpen && routePlannerState.mapPickTarget == MapPickTarget.NONE,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 96.dp, start = 16.dp, end = 72.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = (screenHeight - 114.dp).coerceAtLeast(220.dp))
                    .testTag("floating_search_card")
            ) {
                Column(
                    modifier = Modifier
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AppStrings.planEcoRouteAction(language),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = FigmaPrimaryGreen
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onSwapOriginDestination,
                                modifier = Modifier.testTag("swap_origin_dest_button")
                            ) {
                                Icon(Icons.Default.SwapVert, contentDescription = "Swap", tint = FigmaPrimaryGreen, modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = onCloseSearch,
                                modifier = Modifier.testTag("close_search_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close Search", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // ORIGIN INPUT (Откуда)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = routePlannerState.originQuery,
                            onValueChange = { onUpdateSearchQuery(SearchActiveField.ORIGIN, it, false) },
                            placeholder = {
                                Text(
                                    text = "${AppStrings.originLabel(language)}: ${AppStrings.myLocationLabel(language)}",
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.TripOrigin, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(16.dp))
                            },
                            trailingIcon = {
                                if (routePlannerState.originQuery.isNotEmpty() || routePlannerState.originPlace != null) {
                                    IconButton(
                                        onClick = onUseCurrentLocationOrigin,
                                        modifier = Modifier.testTag("reset_origin_gps_button")
                                    ) {
                                        Icon(Icons.Default.MyLocation, contentDescription = "Use GPS", tint = FigmaPrimaryGreen, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                onUpdateSearchQuery(SearchActiveField.ORIGIN, routePlannerState.originQuery, true)
                                focusManager.clearFocus()
                            }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FigmaPrimaryGreen,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { if (it.isFocused) onSearchFieldFocus(SearchActiveField.ORIGIN) }
                                .testTag("origin_search_input")
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = FigmaMintContainer,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    focusManager.clearFocus()
                                    onCloseSearch()
                                    onStartMapPick(MapPickTarget.ORIGIN)
                                }
                                .testTag("pick_origin_on_map_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.EditLocationAlt, contentDescription = AppStrings.pickOnMapLabel(language), tint = FigmaPrimaryGreen, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // DESTINATION INPUT (Куда)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = routePlannerState.destinationQuery,
                            onValueChange = { onUpdateSearchQuery(SearchActiveField.DESTINATION, it, false) },
                            placeholder = {
                                Text(
                                    text = "${AppStrings.destinationLabel(language)}: Казанский Кремль, Баумана...",
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Place, contentDescription = null, tint = BrandOrange, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                if (routePlannerState.destinationQuery.isNotEmpty() || routePlannerState.destinationPlace != null) {
                                    IconButton(
                                        onClick = {
                                            onUpdateSearchQuery(SearchActiveField.DESTINATION, "", false)
                                        },
                                        modifier = Modifier.testTag("clear_dest_search_button")
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = AppStrings.cancelLabel(language), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                onUpdateSearchQuery(SearchActiveField.DESTINATION, routePlannerState.destinationQuery, true)
                                focusManager.clearFocus()
                            }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FigmaPrimaryGreen,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { if (it.isFocused) onSearchFieldFocus(SearchActiveField.DESTINATION) }
                                .testTag("address_search_input")
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = FigmaMintContainer,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    focusManager.clearFocus()
                                    onCloseSearch()
                                    onStartMapPick(MapPickTarget.DESTINATION)
                                }
                                .testTag("pick_dest_on_map_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.EditLocationAlt, contentDescription = AppStrings.pickOnMapLabel(language), tint = BrandOrange, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // TRAVEL MODE SELECTOR (Пешком / Вело / Авто)
                    TravelModeRow(
                        selectedMode = routePlannerState.travelMode,
                        language = language,
                        onSelectMode = onTravelModeChange
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // LIVE NOMINATIM / PHOTON RESULTS OR QUICK KAZAN SUGGESTIONS
                    when (val geo = routePlannerState.geocodeState) {
                        is GeocodeSearchUiState.Loading -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp)
                                    .testTag("search_loading_indicator"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(color = FigmaPrimaryGreen, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(AppStrings.searchingPlacesLabel(language), fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        is GeocodeSearchUiState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFFF0F0),
                                modifier = Modifier.fillMaxWidth().testTag("search_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFD32F2F), modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(geo.message, fontSize = 12.sp, color = Color(0xFFD32F2F), maxLines = 2)
                                    }
                                    IconButton(
                                        onClick = {
                                            val q = if (routePlannerState.activeSearchField == SearchActiveField.ORIGIN) {
                                                routePlannerState.originQuery
                                            } else {
                                                routePlannerState.destinationQuery
                                            }
                                            onUpdateSearchQuery(routePlannerState.activeSearchField, q, true)
                                        }
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Retry", tint = Color(0xFFD32F2F), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        is GeocodeSearchUiState.Empty -> {
                            Text(
                                text = AppStrings.emptySearchResultsLabel(language),
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp).testTag("search_empty_state")
                            )
                        }

                        is GeocodeSearchUiState.Success -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_results_list"),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                geo.places.forEachIndexed { idx, place ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = FigmaSubtleCard,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                onSelectGeocodedPlace(place)
                                                focusManager.clearFocus()
                                            }
                                            .testTag("search_result_item_$idx")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Place, contentDescription = null, tint = FigmaPrimaryGreen, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = place.name,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (place.subtitle.isNotBlank()) {
                                                    Text(
                                                        text = place.subtitle,
                                                        fontSize = 11.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        is GeocodeSearchUiState.Idle -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(destinationSuggestions) { place ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = FigmaMintContainer,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                onSelectGeocodedPlace(place)
                                                onCloseSearch()
                                                focusManager.clearFocus()
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Place, contentDescription = null, tint = FigmaPrimaryGreen, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(place.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = FigmaPrimaryGreen)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (routePlannerState.destinationPlace != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF2E7D32),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onRetryBuildRoute()
                                    onCloseSearch()
                                    focusManager.clearFocus()
                                }
                                .testTag("build_route_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.AltRoute, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = AppStrings.buildRouteButtonLabel(language),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. TURN-BY-TURN NAVIGATION HUD (WHEN NAVIGATING)
        if (navigationState.isNavigating) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = BrandMoveGreenDark,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 92.dp, start = 16.dp, end = 68.dp)
                    .fillMaxWidth()
                    .testTag("turn_by_turn_navigation_hud")
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Surface(shape = CircleShape, color = BrandSignalLime, modifier = Modifier.size(38.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(navigationState.currentInstructionEmoji, fontSize = 18.sp)
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = navigationState.currentInstruction.ifEmpty { activePlannedRoute?.name ?: "" },
                                    color = BrandSoftWhite,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 2
                                )
                                Text(
                                    text = "${AppStrings.distanceShort(language, navigationState.distanceRemainingMeters, useMetricUnits)} • ~${AppStrings.minutesShort(language, navigationState.durationRemainingMinutes)}",
                                    color = BrandSignalLime,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BrandOrange,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onStopNavigation() }
                                .testTag("stop_navigation_button")
                        ) {
                            Text(
                                text = AppStrings.stopNavigation(language),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (navigationState.hasArrived) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "🎉 ${AppStrings.destinationReached(language)}",
                            color = BrandSignalLime,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // 5. BOTTOM SHEET: ROUTE PLANNER SUMMARY CARD OR COLLAPSIBLE WEATHER CARDS
        val showRoutePanel = !isSearchOpen &&
            !navigationState.isNavigating &&
            (routePlannerState.routeBuildState !is RouteBuildUiState.Idle || activePlannedRoute != null)

        if (showRoutePanel) {
            BottomRouteSummaryCard(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                routePlannerState = routePlannerState,
                activePlannedRoute = activePlannedRoute,
                routeAirProfileState = routeAirProfileState,
                language = language,
                useMetricUnits = useMetricUnits,
                onTravelModeChange = onTravelModeChange,
                onSelectAlternative = onSelectAlternativeRoute,
                onEditRoute = onToggleSearch,
                onClearRoute = onClearPlannedRoute,
                onRetry = onRetryBuildRoute,
                onStartNavigation = onStartNavigation
            )
        } else {
            val expandedMaxHeight = (screenHeight * 0.65f).coerceAtLeast(360.dp)

            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, dragAmount ->
                            if (dragAmount > 18) isCardsExpanded = false
                            else if (dragAmount < -18) isCardsExpanded = true
                        }
                    }
                    .testTag("collapsible_bottom_container")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(animationSpec = tween(durationMillis = 260))
                        .padding(horizontal = 16.dp)
                        .padding(top = 10.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                // Drag Handle Pill
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(FigmaHandleColor.copy(alpha = 0.65f))
                        .clickable { isCardsExpanded = !isCardsExpanded }
                        .testTag("bottom_handle_bar")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // COLLAPSED STATE: Compact single Weather Row Card
                if (!isCardsExpanded) {
                    val tempStr = weather?.let {
                        if (useMetricUnits) String.format(Locale.US, "%.1f°C", it.temperatureC)
                        else String.format(Locale.US, "%.0f°F", it.temperatureC * 9f / 5f + 32f)
                    } ?: "—"
                    val condStr = weather?.let { AppStrings.weatherConditionLocalized(language, it.weatherDescription) }
                        ?: AppStrings.noData(language)

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (MaterialTheme.colorScheme.surface == Color.White) FigmaSubtleCard
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { isCardsExpanded = true }
                            .testTag("collapsed_weather_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WeatherSunCloudGlyph(sizeDp = 42.dp)
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = tempStr,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = condStr,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Expand",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    // EXPANDED STATE (70% Figma Panel: Weather, Wind, Air Quality, Rain, Sun)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = expandedMaxHeight)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val tempStr = weather?.let {
                            if (useMetricUnits) String.format(Locale.US, "%.1f°C", it.temperatureC)
                            else String.format(Locale.US, "%.0f°F", it.temperatureC * 9f / 5f + 32f)
                        } ?: "—"
                        val condStr = weather?.let { AppStrings.weatherConditionLocalized(language, it.weatherDescription) }
                            ?: AppStrings.noData(language)

                        // 1. WEATHER ROW -> opens WeatherDetailSheet
                        ExpandedMetricRow(
                            icon = { WeatherSunCloudGlyph(sizeDp = 38.dp) },
                            title = tempStr,
                            subtitle = condStr,
                            trailingValue = null,
                            onClick = { activeDetailSheet = MapDetailSheetType.WEATHER },
                            tag = "expanded_weather_row"
                        )

                        HorizontalDivider(color = FigmaDividerColor.copy(alpha = 0.7f), modifier = Modifier.padding(horizontal = 8.dp))

                        // 2. WIND ROW -> opens WindDetailSheet
                        val windMs = weather?.let { it.windSpeedKmh / 3.6f }
                        val windStr = windMs?.let {
                            if (useMetricUnits) String.format(Locale.US, "%.1f m/s", it)
                            else String.format(Locale.US, "%.1f mph", weather.windSpeedKmh * 0.621371f)
                        } ?: "—"
                        val windDir = weather?.let { SolarCalculator.cardinalDirection(it.windDirectionDeg, language) }
                            ?: AppStrings.noData(language)

                        ExpandedMetricRow(
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.Air,
                                    contentDescription = "Wind",
                                    tint = FigmaPrimaryGreen,
                                    modifier = Modifier.size(34.dp)
                                )
                            },
                            title = windStr,
                            subtitle = windDir,
                            trailingValue = null,
                            onClick = { activeDetailSheet = MapDetailSheetType.WIND },
                            tag = "expanded_wind_row"
                        )

                        HorizontalDivider(color = FigmaDividerColor.copy(alpha = 0.7f), modifier = Modifier.padding(horizontal = 8.dp))

                        // 3. AIR QUALITY ROW -> opens AirQualityDetailSheet (uniform style with other cards)
                        val aqData = (airQualityState as? AirQualityUiState.Success)?.data
                        val aqiValue = aqData?.europeanAqi
                        val aqiDotColor = aqiLevelColor(aqiValue)
                        val aqSubtitle = when (airQualityState) {
                            is AirQualityUiState.Loading -> if (language == AppLanguage.RUSSIAN) "Загрузка..." else "Loading..."
                            is AirQualityUiState.Error -> AppStrings.dataOffline(language)
                            is AirQualityUiState.Success -> {
                                val baseStatus = AppStrings.aqiShortStatus(language, aqiValue)
                                val staleNote = if (aqData?.isStale == true) " • ${AppStrings.dataStaleLabel(language)}" else ""
                                val srcNote = if (aqData?.nearbyStation != null) " • CAMS + ${AppStrings.stationShortLabel(language)}" else " • CAMS"
                                "$baseStatus$staleNote$srcNote"
                            }
                        }
                        val aqTrailing = when (airQualityState) {
                            is AirQualityUiState.Loading -> "—"
                            is AirQualityUiState.Error -> AppStrings.noData(language)
                            is AirQualityUiState.Success -> aqiValue?.let { "$it AQI" } ?: AppStrings.noData(language)
                        }

                        ExpandedMetricRow(
                            icon = {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Eco,
                                        contentDescription = "Air Quality",
                                        tint = aqiDotColor,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            },
                            title = AppStrings.airQualityTitle(language),
                            subtitle = aqSubtitle,
                            trailingValue = aqTrailing,
                            onClick = { activeDetailSheet = MapDetailSheetType.AIR_QUALITY },
                            tag = "expanded_air_quality_row"
                        )

                        HorizontalDivider(color = FigmaDividerColor.copy(alpha = 0.7f), modifier = Modifier.padding(horizontal = 8.dp))

                        // 4. RAIN ROW -> opens RainDetailSheet
                        val rainMm = weather?.precipitationMm
                        val rainDesc = when {
                            rainMm == null -> AppStrings.noData(language)
                            rainMm <= 0.05f -> AppStrings.noPrecipitation(language)
                            else -> AppStrings.rainActiveDesc(language)
                        }
                        val rainValStr = rainMm?.let { String.format(Locale.US, "%.1f %s", it, AppStrings.mmUnit(language)) } ?: "—"

                        ExpandedMetricRow(
                            icon = { WeatherRainCloudGlyph(sizeDp = 38.dp) },
                            title = AppStrings.rainTitle(language),
                            subtitle = rainDesc,
                            trailingValue = rainValStr,
                            onClick = { activeDetailSheet = MapDetailSheetType.RAIN },
                            tag = "expanded_rain_row"
                        )

                        HorizontalDivider(color = FigmaDividerColor.copy(alpha = 0.7f), modifier = Modifier.padding(horizontal = 8.dp))

                        // 5. SUN ROW -> opens SunDetailSheet
                        val (calcSunrise, calcSunset) = remember(currentLocation.latitude, currentLocation.longitude) {
                            SolarCalculator.getSunriseSunsetFormatted(currentLocation.latitude, currentLocation.longitude)
                        }
                        val sunrise = weather?.sunriseFormatted ?: calcSunrise
                        val sunset = weather?.sunsetFormatted ?: calcSunset

                        ExpandedMetricRow(
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.WbSunny,
                                    contentDescription = "Sun",
                                    tint = Color(0xFFF5A623),
                                    modifier = Modifier.size(34.dp)
                                )
                            },
                            title = AppStrings.sunTitle(language),
                            subtitle = AppStrings.sunriseSunsetLine(language, sunrise, sunset),
                            trailingValue = null,
                            onClick = { activeDetailSheet = MapDetailSheetType.SUN },
                            tag = "expanded_sun_row"
                        )
                    }
                }
            }
            }
        }
    }

    // DEDICATED DETAIL MODALS FOR ALL 5 CARDS
    when (activeDetailSheet) {
        MapDetailSheetType.WEATHER -> {
            WeatherDetailSheet(
                weather = weather,
                language = language,
                useMetricUnits = useMetricUnits,
                onRefresh = onRefreshAirQuality,
                onDismiss = { activeDetailSheet = MapDetailSheetType.NONE },
                weatherError = weatherError
            )
        }
        MapDetailSheetType.WIND -> {
            WindDetailSheet(
                weather = weather,
                language = language,
                useMetricUnits = useMetricUnits,
                onRefresh = onRefreshAirQuality,
                onDismiss = { activeDetailSheet = MapDetailSheetType.NONE },
                weatherError = weatherError
            )
        }
        MapDetailSheetType.AIR_QUALITY -> {
            AirQualityDetailSheet(
                airQualityState = airQualityState,
                language = language,
                onRefresh = onRefreshAirQuality,
                onDismiss = { activeDetailSheet = MapDetailSheetType.NONE }
            )
        }
        MapDetailSheetType.RAIN -> {
            RainDetailSheet(
                weather = weather,
                language = language,
                onRefresh = onRefreshAirQuality,
                onDismiss = { activeDetailSheet = MapDetailSheetType.NONE },
                weatherError = weatherError
            )
        }
        MapDetailSheetType.SUN -> {
            SunDetailSheet(
                latitude = currentLocation.latitude,
                longitude = currentLocation.longitude,
                weather = weather,
                language = language,
                onRefresh = onRefreshAirQuality,
                onDismiss = { activeDetailSheet = MapDetailSheetType.NONE },
                weatherError = weatherError
            )
        }
        MapDetailSheetType.NONE -> {}
    }

    if (showGreenZones && selectedGreenZone != null && greenZoneAirDetailZone == null) {
        GreenZoneInfoSheet(
            zone = selectedGreenZone,
            cityBaseline = activeCityBaseline,
            language = language,
            useMetricUnits = useMetricUnits,
            onBuildRoute = { zone ->
                onBuildRouteToGreenZone(zone)
                onGreenZoneSelected(null)
            },
            onOpenAirDetails = { zone ->
                greenZoneAirDetailZone = zone
            },
            onDismiss = { onGreenZoneSelected(null) }
        )
    }

    greenZoneAirDetailZone?.let { detailZone ->
        val isRu = language == AppLanguage.RUSSIAN
        val delta = kotlin.math.abs(detailZone.airMetrics.deltaVsCityCompositePercent)
        val comparisonNote = buildString {
            if (isRu) {
                append("${detailZone.name}: загрязнение ниже среднего по городу на ")
                append(String.format(Locale.US, "%.1f%%", delta))
                activeCityBaseline?.cityMeanPm25?.let { cityPm ->
                    append(String.format(Locale.US, " (сред. PM2.5 по городу %.1f µg/m³)", cityPm))
                }
            } else {
                append("${detailZone.name}: pollution ")
                append(String.format(Locale.US, "%.1f%%", delta))
                append(" below city average")
                activeCityBaseline?.cityMeanPm25?.let { cityPm ->
                    append(String.format(Locale.US, " (city mean PM2.5 %.1f µg/m³)", cityPm))
                }
            }
        }
        AirQualityDetailSheet(
            airQualityState = AirQualityUiState.Success(
                GreenZoneEvaluator.toAirQualityData(detailZone, activeCityBaseline)
            ),
            language = language,
            onRefresh = onRefreshGreenZones,
            onDismiss = { greenZoneAirDetailZone = null },
            cityAverageComparisonNote = comparisonNote
        )
    }
}

@Composable
private fun MapCircleControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tag: String,
    isHighlighted: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Surface(
            shape = CircleShape,
            color = if (isHighlighted) FigmaMintContainer else MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun MapCompassControlButton(
    bearingDegrees: Float,
    contentDescription: String,
    onClick: () -> Unit
) {
    val normalizedAngle = kotlin.math.round(bearingDegrees).toInt()
    val northColor = Color(0xFFE53935)
    val southColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)
    val centerBorder = MaterialTheme.colorScheme.primary

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                this.stateDescription = "${normalizedAngle}°"
            }
            .testTag("map_compass_button")
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = -bearingDegrees }
                        .semantics {
                            this.contentDescription = contentDescription
                            this.stateDescription = "${normalizedAngle}°"
                        }
                        .testTag("map_compass_needle")
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val halfNeedleW = size.width * 0.21f
                    val topY = size.height * 0.08f
                    val bottomY = size.height * 0.92f

                    val northNeedle = Path().apply {
                        moveTo(cx, topY)
                        lineTo(cx + halfNeedleW, cy)
                        lineTo(cx - halfNeedleW, cy)
                        close()
                    }
                    drawPath(path = northNeedle, color = northColor)

                    val southNeedle = Path().apply {
                        moveTo(cx, bottomY)
                        lineTo(cx + halfNeedleW, cy)
                        lineTo(cx - halfNeedleW, cy)
                        close()
                    }
                    drawPath(path = southNeedle, color = southColor)

                    drawCircle(
                        color = Color.White,
                        radius = size.minDimension * 0.095f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = centerBorder,
                        radius = size.minDimension * 0.095f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.6f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedMetricRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    trailingValue: String?,
    onClick: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                icon()
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (trailingValue != null) {
                Text(
                    text = trailingValue,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun RoadGuidePinLogo(sizeDp: androidx.compose.ui.unit.Dp = 28.dp) {
    val green = FigmaPrimaryGreen
    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        // Outer Pin Path
        val pinPath = Path().apply {
            moveTo(w * 0.5f, h * 0.96f)
            cubicTo(w * 0.14f, h * 0.62f, w * 0.12f, h * 0.25f, w * 0.5f, h * 0.08f)
            cubicTo(w * 0.88f, h * 0.25f, w * 0.86f, h * 0.62f, w * 0.5f, h * 0.96f)
            close()
        }
        drawPath(
            path = pinPath,
            color = green,
            style = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        )
        // Inner Leaf shape
        val leafPath = Path().apply {
            moveTo(w * 0.5f, h * 0.62f)
            cubicTo(w * 0.30f, h * 0.54f, w * 0.33f, h * 0.30f, w * 0.52f, h * 0.26f)
            cubicTo(w * 0.68f, h * 0.32f, w * 0.68f, h * 0.56f, w * 0.5f, h * 0.62f)
            close()
        }
        drawPath(path = leafPath, color = green)
        drawLine(
            color = Color.White,
            start = Offset(w * 0.44f, h * 0.52f),
            end = Offset(w * 0.55f, h * 0.34f),
            strokeWidth = w * 0.055f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun WeatherSunCloudGlyph(sizeDp: androidx.compose.ui.unit.Dp = 40.dp) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val sunCenter = Offset(w * 0.62f, h * 0.36f)
        // Sun circle
        drawCircle(color = Color(0xFFF5A623), radius = w * 0.18f, center = sunCenter)
        // Cloud shape
        val cloudColor = Color(0xFF4596E6)
        drawCircle(color = Color.White, radius = w * 0.22f, center = Offset(w * 0.46f, h * 0.58f))
        drawCircle(color = Color.White, radius = w * 0.16f, center = Offset(w * 0.29f, h * 0.65f))
        drawCircle(color = Color.White, radius = w * 0.16f, center = Offset(w * 0.65f, h * 0.65f))

        drawArc(
            color = cloudColor,
            startAngle = 175f,
            sweepAngle = 190f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.36f),
            size = Size(w * 0.42f, h * 0.42f),
            style = Stroke(width = w * 0.075f, cap = StrokeCap.Round)
        )
        drawLine(
            color = cloudColor,
            start = Offset(w * 0.24f, h * 0.78f),
            end = Offset(w * 0.74f, h * 0.78f),
            strokeWidth = w * 0.075f,
            cap = StrokeCap.Round
        )
        drawArc(
            color = cloudColor,
            startAngle = -80f,
            sweepAngle = 170f,
            useCenter = false,
            topLeft = Offset(w * 0.54f, h * 0.52f),
            size = Size(w * 0.24f, h * 0.26f),
            style = Stroke(width = w * 0.075f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun WeatherRainCloudGlyph(sizeDp: androidx.compose.ui.unit.Dp = 38.dp) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val cloudGrey = Color(0xFF6B7B84)
        val rainBlue = Color(0xFF3E95E8)
        // Cloud outline
        drawArc(
            color = cloudGrey,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.20f),
            size = Size(w * 0.46f, h * 0.42f),
            style = Stroke(width = w * 0.07f, cap = StrokeCap.Round)
        )
        drawLine(
            color = cloudGrey,
            start = Offset(w * 0.20f, h * 0.62f),
            end = Offset(w * 0.76f, h * 0.62f),
            strokeWidth = w * 0.07f,
            cap = StrokeCap.Round
        )
        drawArc(
            color = cloudGrey,
            startAngle = -80f,
            sweepAngle = 170f,
            useCenter = false,
            topLeft = Offset(w * 0.58f, h * 0.36f),
            size = Size(w * 0.22f, h * 0.26f),
            style = Stroke(width = w * 0.07f, cap = StrokeCap.Round)
        )
        // Rain drops
        listOf(0.30f, 0.46f, 0.62f).forEach { rx ->
            drawLine(
                color = rainBlue,
                start = Offset(w * rx, h * 0.70f),
                end = Offset(w * (rx - 0.05f), h * 0.86f),
                strokeWidth = w * 0.065f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun TravelModeRow(
    selectedMode: RouteTravelMode,
    language: AppLanguage,
    onSelectMode: (RouteTravelMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val modes = listOf(
            Triple(RouteTravelMode.WALK, Icons.Default.DirectionsWalk, AppStrings.modeWalkLabel(language)),
            Triple(RouteTravelMode.BIKE, Icons.Default.DirectionsBike, AppStrings.modeBikeLabel(language)),
            Triple(RouteTravelMode.CAR, Icons.Default.DirectionsCar, AppStrings.modeCarLabel(language))
        )
        modes.forEach { (mode, icon, label) ->
            val selected = selectedMode == mode
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) Color(0xFF2E7D32) else FigmaSubtleCard,
                border = if (selected) null else BorderStroke(1.dp, FigmaDividerColor),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectMode(mode) }
                    .testTag("mode_chip_${mode.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) Color.White else FigmaPrimaryGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomRouteSummaryCard(
    modifier: Modifier = Modifier,
    routePlannerState: RoutePlannerUiState,
    activePlannedRoute: EcoAlternativeRoute?,
    routeAirProfileState: RouteAirProfileUiState,
    language: AppLanguage,
    useMetricUnits: Boolean,
    onTravelModeChange: (RouteTravelMode) -> Unit,
    onSelectAlternative: (Int) -> Unit,
    onEditRoute: () -> Unit,
    onClearRoute: () -> Unit,
    onRetry: () -> Unit,
    onStartNavigation: (EcoAlternativeRoute) -> Unit
) {
    var showAirSegmentsExpanded by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = modifier
            .animateContentSize(animationSpec = tween(240))
            .testTag("bottom_route_summary_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(FigmaHandleColor.copy(alpha = 0.65f))
                    .align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(10.dp))

            when (val build = routePlannerState.routeBuildState) {
                is RouteBuildUiState.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp)
                            .testTag("route_loading_card"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            CircularProgressIndicator(
                                color = Color(0xFF2E7D32),
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = AppStrings.buildingRouteLabel(language),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(onClick = onClearRoute) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                is RouteBuildUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("route_error_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFD32F2F))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = AppStrings.routeBuildErrorTitle(language),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFD32F2F)
                                    )
                                    Text(
                                        text = build.message,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                            IconButton(onClick = onClearRoute) {
                                Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        TravelModeRow(
                            selectedMode = routePlannerState.travelMode,
                            language = language,
                            onSelectMode = onTravelModeChange
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF2E7D32),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onRetry() }
                                .testTag("retry_route_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(AppStrings.retryConnection(language), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            }
                        }
                    }
                }

                else -> {
                    val route = activePlannedRoute
                    if (route != null) {
                        val routesList = (build as? RouteBuildUiState.Success)?.routes ?: listOf(route)
                        val selectedIdx = (build as? RouteBuildUiState.Success)?.selectedIndex ?: 0

                        val originTitle = routePlannerState.originPlace?.name ?: AppStrings.myLocationLabel(language)
                        val destTitle = routePlannerState.destinationPlace?.name ?: route.name
                        val distLabel = AppStrings.distanceShort(language, route.distanceMeters, useMetricUnits)

                        Column(modifier = Modifier.fillMaxWidth().testTag("route_summary_card")) {
                            // Top Endpoints + Edit / Clear
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onEditRoute() }
                                ) {
                                    Text(
                                        text = "$originTitle → $destTitle",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = AppStrings.minutesShort(language, route.durationMinutes),
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF2E7D32)
                                        )
                                        Text(
                                            text = " • $distLabel",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = FigmaMintContainer
                                        ) {
                                            Text(
                                                text = "Eco ${route.exposureScore}",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF2E7D32),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = onClearRoute,
                                    modifier = Modifier.testTag("clear_route_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear Route", modifier = Modifier.size(20.dp))
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Travel Mode Quick Switcher
                            TravelModeRow(
                                selectedMode = routePlannerState.travelMode,
                                language = language,
                                onSelectMode = onTravelModeChange
                            )

                            // Alternative Routes Selector (when OSRM returns >= 2 routes)
                            if (routesList.size > 1) {
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.testTag("alternative_routes_row")
                                ) {
                                    itemsIndexed(routesList) { idx, alt ->
                                        val isChosen = idx == selectedIdx
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isChosen) FigmaMintContainer else FigmaSubtleCard,
                                            border = BorderStroke(
                                                width = if (isChosen) 1.5.dp else 1.dp,
                                                color = if (isChosen) Color(0xFF2E7D32) else FigmaDividerColor
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onSelectAlternative(idx) }
                                                .testTag("route_alt_chip_$idx")
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                                Text(
                                                    text = alt.name,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isChosen) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${AppStrings.minutesShort(language, alt.durationMinutes)} • ${AppStrings.distanceShort(language, alt.distanceMeters, useMetricUnits)}",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Route Air Quality Segment Breakdown (CAMS along route + nearby stations)
                            RouteAirProfileSection(
                                state = routeAirProfileState,
                                language = language,
                                expanded = showAirSegmentsExpanded,
                                onToggleExpand = { showAirSegmentsExpanded = !showAirSegmentsExpanded }
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF2E7D32),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onStartNavigation(route) }
                                    .testTag("start_navigation_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 11.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = AppStrings.startNavigation(language),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteAirProfileSection(
    state: RouteAirProfileUiState,
    language: AppLanguage,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    when (state) {
        is RouteAirProfileUiState.Idle -> Unit
        is RouteAirProfileUiState.Loading -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FigmaSubtleCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("route_air_profile_loading")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = FigmaPrimaryGreen,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = AppStrings.routeAirLoadingLabel(language),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is RouteAirProfileUiState.Error -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFFF4F4),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("route_air_profile_error")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFD32F2F),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${AppStrings.routeAirProfileTitle(language)}: ${AppStrings.noData(language)}",
                        fontSize = 12.sp,
                        color = Color(0xFFD32F2F)
                    )
                }
            }
        }

        is RouteAirProfileUiState.Success -> {
            val avgCol = aqiLevelColor(state.avgAqi)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FigmaSubtleCard,
                border = BorderStroke(1.dp, FigmaDividerColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleExpand() }
                            .padding(vertical = 4.dp)
                            .testTag("route_air_profile_card"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(avgCol)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = AppStrings.routeAirProfileTitle(language),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = state.avgAqi?.let { "EAQI ~$it (${state.segments.size})" }
                                ?: AppStrings.noData(language),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = avgCol
                        )
                    }

                    if (expanded) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 140.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            state.segments.forEach { seg ->
                                val segColor = aqiLevelColor(seg.europeanAqi)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("route_air_segment_${seg.segmentIndex}"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${seg.startKm}–${seg.endKm} км • CAMS" +
                                            (seg.nearbyStation?.let { " + #${it.stationId}" } ?: ""),
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (seg.isAvailable) {
                                            "AQI ${seg.europeanAqi ?: "—"} • PM2.5 ${seg.pm25 ?: "—"}"
                                        } else {
                                            AppStrings.noData(language)
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = segColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

