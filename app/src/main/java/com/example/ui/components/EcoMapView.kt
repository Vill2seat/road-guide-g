package com.example.ui.components

import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.api.SharedNetworkClient
import com.example.data.model.AirDataOrigin
import com.example.data.model.AirGridSample
import com.example.data.model.EcoAlternativeRoute
import com.example.data.model.GreenZone
import com.example.data.model.GreenZoneType
import com.example.data.model.RoutePoint
import com.example.domain.GreenZoneEvaluator
import com.example.ui.theme.BrandMoveGreenDark
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandSignalLime
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.roundToInt
import kotlin.math.tan

enum class MapTileProvider(val title: String, val badge: String) {
    HYBRID_VECTOR("OpenFreeMap Liberty", "Вектор"),
    VOYAGER("OpenFreeMap Bright", "Светлая"),
    OPEN_STREET_MAP("OpenStreetMap", "OSM")
}

fun normalizeMapBearingDegrees(rawDegrees: Double): Float {
    var deg = rawDegrees % 360.0
    if (deg > 180.0) deg -= 360.0
    if (deg <= -180.0) deg += 360.0
    val normalized = deg.toFloat()
    return if (kotlin.math.abs(normalized) < 0.25f) 0f else normalized
}

private object MapLibreLayerIds {
    const val GREEN_ZONES_SOURCE = "roadguide-green-zones-source"
    const val GREEN_ZONES_FILL_LAYER = "roadguide-green-zones-fill-layer"
    const val GREEN_ZONES_OUTLINE_LAYER = "roadguide-green-zones-outline-layer"
    const val GREEN_ZONES_SELECTED_SOURCE = "roadguide-green-zones-selected-source"
    const val GREEN_ZONES_SELECTED_LAYER = "roadguide-green-zones-selected-layer"
    const val AQ_GRID_SOURCE = "roadguide-aq-grid-source"
    const val AQ_GRID_LAYER = "roadguide-aq-grid-layer"
    const val AQ_STATION_SOURCE = "roadguide-aq-station-source"
    const val AQ_STATION_LAYER = "roadguide-aq-station-layer"
    const val ALT_ROUTES_SOURCE = "roadguide-alt-routes-source"
    const val ALT_ROUTES_LAYER = "roadguide-alt-routes-layer"
    const val ACTIVE_ROUTE_SOURCE = "roadguide-active-route-source"
    const val ACTIVE_ROUTE_CASING_LAYER = "roadguide-active-route-casing"
    const val ACTIVE_ROUTE_LAYER = "roadguide-active-route-layer"
    const val ORIGIN_SOURCE = "roadguide-origin-source"
    const val ORIGIN_LAYER = "roadguide-origin-layer"
    const val DEST_SOURCE = "roadguide-dest-source"
    const val DEST_LAYER = "roadguide-dest-layer"
    const val USER_SOURCE = "roadguide-user-source"
    const val USER_HALO_LAYER = "roadguide-user-halo-layer"
    const val USER_CORE_LAYER = "roadguide-user-core-layer"
}

private object OpenFreeMapStyles {
    const val LIBERTY = "https://tiles.openfreemap.org/styles/liberty"
    const val BRIGHT = "https://tiles.openfreemap.org/styles/bright"

    val OSM_RASTER_FALLBACK_JSON = """
        {
          "version": 8,
          "name": "OSM Raster Fallback",
          "sources": {
            "osm-tiles": {
              "type": "raster",
              "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
              "tileSize": 256,
              "attribution": "© OpenStreetMap contributors"
            }
          },
          "layers": [
            {
              "id": "osm-raster-layer",
              "type": "raster",
              "source": "osm-tiles",
              "minzoom": 0,
              "maxzoom": 19
            }
          ]
        }
    """.trimIndent()
}

private object MapLibreRuntimeGuard {
    @Volatile
    private var initialized: Boolean? = null

    fun ensureInitialized(context: Context): Boolean {
        initialized?.let { return it }
        return synchronized(this) {
            initialized?.let { return it }
            val appCtx = context.applicationContext
            val ok = try {
                MapLibre.getInstance(appCtx)
                HttpRequestUtil.setOkHttpClient(SharedNetworkClient.forMapLibre(appCtx))
                true
            } catch (_: Throwable) {
                false
            }
            initialized = ok
            ok
        }
    }
}

private class MapViewLifecycleState {
    var started = false
    var resumed = false
    var destroyed = false

    fun sync(mapView: MapView, hostLifecycleState: Lifecycle.State, isVisible: Boolean) {
        if (destroyed) return
        val shouldStart = isVisible && hostLifecycleState.isAtLeast(Lifecycle.State.STARTED)
        val shouldResume = isVisible && hostLifecycleState.isAtLeast(Lifecycle.State.RESUMED)

        val targetVisibility = if (isVisible) View.VISIBLE else View.GONE
        if (mapView.visibility != targetVisibility) {
            mapView.visibility = targetVisibility
        }

        if (shouldStart && !started) {
            mapView.onStart()
            started = true
        }
        if (shouldResume && !resumed) {
            if (!started) {
                mapView.onStart()
                started = true
            }
            mapView.onResume()
            resumed = true
        }
        if (!shouldResume && resumed) {
            mapView.onPause()
            resumed = false
        }
        if (!shouldStart && started) {
            if (resumed) {
                mapView.onPause()
                resumed = false
            }
            mapView.onStop()
            started = false
        }
    }

    fun destroy(mapView: MapView) {
        if (destroyed) return
        if (resumed) {
            mapView.onPause()
            resumed = false
        }
        if (started) {
            mapView.onStop()
            started = false
        }
        mapView.onDestroy()
        destroyed = true
    }
}

@Composable
fun EcoMapView(
    modifier: Modifier = Modifier,
    points: List<RoutePoint>,
    alternativeRoutes: List<EcoAlternativeRoute> = emptyList(),
    selectedRouteId: String? = null,
    currentLat: Double,
    currentLon: Double,
    originLat: Double? = null,
    originLon: Double? = null,
    destinationLat: Double? = null,
    destinationLon: Double? = null,
    isRecording: Boolean = false,
    showEnvironmentalZones: Boolean = true,
    showLegend: Boolean = false,
    roundedCorners: Boolean = false,
    externalZoomLevel: Int? = null,
    onZoomLevelChange: ((Int) -> Unit)? = null,
    externalMapProvider: MapTileProvider? = null,
    showBuiltInControls: Boolean = true,
    recenterTrigger: Int = 0,
    resetNorthTrigger: Int = 0,
    onBearingChanged: ((Float) -> Unit)? = null,
    airGridSamples: List<AirGridSample> = emptyList(),
    isMapVisible: Boolean = true,
    onMapCameraMoved: ((Double, Double, Double) -> Unit)? = null,
    onMapClick: ((Double, Double) -> Unit)? = null,
    greenZones: List<GreenZone> = emptyList(),
    showGreenZones: Boolean = false,
    selectedGreenZoneId: String? = null,
    onGreenZoneClick: ((GreenZone?) -> Unit)? = null,
    useLightweightCanvas: Boolean = false
) {
    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current
    val isMapLibreReady = remember(context, isInspection, useLightweightCanvas) {
        !useLightweightCanvas && !isInspection && MapLibreRuntimeGuard.ensureInitialized(context)
    }

    var internalZoomLevel by remember { mutableIntStateOf(15) }
    val zoomLevel = externalZoomLevel ?: internalZoomLevel
    val setZoom: (Int) -> Unit = { newZ ->
        val clamped = newZ.coerceIn(3, 19)
        if (onZoomLevelChange != null) onZoomLevelChange(clamped) else internalZoomLevel = clamped
    }

    var internalMapProvider by remember { mutableStateOf(MapTileProvider.HYBRID_VECTOR) }
    val mapProvider = externalMapProvider ?: internalMapProvider
    var internalRecenterCount by remember { mutableIntStateOf(0) }
    val combinedRecenterTrigger = recenterTrigger + internalRecenterCount
    val showAqLayer = showEnvironmentalZones
    val displayedGreenZones = if (showGreenZones) greenZones else emptyList()

    val containerModifier = if (roundedCorners) {
        modifier.clip(RoundedCornerShape(22.dp))
    } else {
        modifier
    }

    Box(
        modifier = containerModifier
            .background(Color(0xFFEFF4F1))
            .testTag("eco_map_container")
    ) {
        if (isMapLibreReady) {
            MapLibreNativeCanvas(
                modifier = Modifier.fillMaxSize(),
                points = points,
                alternativeRoutes = alternativeRoutes,
                selectedRouteId = selectedRouteId,
                currentLat = currentLat,
                currentLon = currentLon,
                originLat = originLat,
                originLon = originLon,
                destinationLat = destinationLat,
                destinationLon = destinationLon,
                zoomLevel = zoomLevel,
                onZoomChanged = setZoom,
                mapProvider = mapProvider,
                recenterTrigger = combinedRecenterTrigger,
                resetNorthTrigger = resetNorthTrigger,
                onBearingChanged = onBearingChanged,
                airGridSamples = if (showAqLayer) airGridSamples else emptyList(),
                isMapVisible = isMapVisible,
                onMapCameraMoved = onMapCameraMoved,
                onMapClick = onMapClick,
                greenZones = displayedGreenZones,
                showGreenZones = showGreenZones,
                selectedGreenZoneId = selectedGreenZoneId,
                onGreenZoneClick = onGreenZoneClick
            )
        } else {
            // Safe fallback canvas for Compose Preview, RouteDetailDialog lightweight preview, & Robolectric JVM tests
            RobolectricPreviewMapFallback(
                modifier = Modifier.fillMaxSize(),
                points = points,
                currentLat = currentLat,
                currentLon = currentLon,
                originLat = originLat,
                originLon = originLon,
                destinationLat = destinationLat,
                destinationLon = destinationLon,
                airGridSamples = if (showAqLayer) airGridSamples else emptyList(),
                zoomLevel = zoomLevel,
                resetNorthTrigger = resetNorthTrigger,
                onBearingChanged = onBearingChanged,
                onMapClick = onMapClick,
                greenZones = displayedGreenZones,
                showGreenZones = showGreenZones,
                selectedGreenZoneId = selectedGreenZoneId,
                onGreenZoneClick = onGreenZoneClick,
                autoFitPoints = useLightweightCanvas
            )
        }

        if (showBuiltInControls) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        internalMapProvider = when (mapProvider) {
                            MapTileProvider.HYBRID_VECTOR -> MapTileProvider.VOYAGER
                            MapTileProvider.VOYAGER -> MapTileProvider.OPEN_STREET_MAP
                            MapTileProvider.OPEN_STREET_MAP -> MapTileProvider.HYBRID_VECTOR
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = BrandMoveGreenDark,
                    modifier = Modifier.size(40.dp).testTag("toggle_map_provider_button")
                ) {
                    Icon(Icons.Default.Layers, contentDescription = "Switch Map Style", modifier = Modifier.size(18.dp))
                }

                Spacer(modifier = Modifier.height(6.dp))

                SmallFloatingActionButton(
                    onClick = {
                        setZoom(15)
                        internalRecenterCount++
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = BrandMoveGreenDark,
                    modifier = Modifier.size(40.dp).testTag("recenter_map_button")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Recenter", modifier = Modifier.size(18.dp))
                }

                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 3.dp,
                    modifier = Modifier.width(40.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { setZoom(zoomLevel + 1) },
                            modifier = Modifier.size(38.dp).testTag("zoom_in_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = BrandMoveGreenDark, modifier = Modifier.size(18.dp))
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE2EBE5)))
                        IconButton(
                            onClick = { setZoom(zoomLevel - 1) },
                            modifier = Modifier.size(38.dp).testTag("zoom_out_button")
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = BrandMoveGreenDark, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapLibreNativeCanvas(
    modifier: Modifier,
    points: List<RoutePoint>,
    alternativeRoutes: List<EcoAlternativeRoute>,
    selectedRouteId: String?,
    currentLat: Double,
    currentLon: Double,
    originLat: Double?,
    originLon: Double?,
    destinationLat: Double?,
    destinationLon: Double?,
    zoomLevel: Int,
    onZoomChanged: (Int) -> Unit,
    mapProvider: MapTileProvider,
    recenterTrigger: Int,
    resetNorthTrigger: Int,
    onBearingChanged: ((Float) -> Unit)?,
    airGridSamples: List<AirGridSample>,
    isMapVisible: Boolean,
    onMapCameraMoved: ((Double, Double, Double) -> Unit)?,
    onMapClick: ((Double, Double) -> Unit)?,
    greenZones: List<GreenZone>,
    showGreenZones: Boolean,
    selectedGreenZoneId: String?,
    onGreenZoneClick: ((GreenZone?) -> Unit)?
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val latestOnMapClick by rememberUpdatedState(onMapClick)
    val latestOnMapCameraMoved by rememberUpdatedState(onMapCameraMoved)
    val latestOnZoomChanged by rememberUpdatedState(onZoomChanged)
    val latestOnBearingChanged by rememberUpdatedState(onBearingChanged)
    val latestZoomLevel by rememberUpdatedState(zoomLevel)
    val latestIsVisible by rememberUpdatedState(isMapVisible)
    val latestPoints by rememberUpdatedState(points)
    val latestAlts by rememberUpdatedState(alternativeRoutes)
    val latestSelectedId by rememberUpdatedState(selectedRouteId)
    val latestCurrentLat by rememberUpdatedState(currentLat)
    val latestCurrentLon by rememberUpdatedState(currentLon)
    val latestOriginLat by rememberUpdatedState(originLat)
    val latestOriginLon by rememberUpdatedState(originLon)
    val latestDestLat by rememberUpdatedState(destinationLat)
    val latestDestLon by rememberUpdatedState(destinationLon)
    val latestAirSamples by rememberUpdatedState(airGridSamples)
    val latestGreenZones by rememberUpdatedState(greenZones)
    val latestShowGreenZones by rememberUpdatedState(showGreenZones)
    val latestSelectedGreenZoneId by rememberUpdatedState(selectedGreenZoneId)
    val latestOnGreenZoneClick by rememberUpdatedState(onGreenZoneClick)

    val mapView = remember(context) {
        MapView(context).apply {
            onCreate(null)
        }
    }
    val lifecycleTracker = remember(mapView) { MapViewLifecycleState() }

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var layersInitializedForStyle by remember { mutableStateOf<Style?>(null) }
    var styleFallbackTier by remember { mutableIntStateOf(0) }
    var styleRequestId by remember { mutableIntStateOf(0) }
    var lastFittedRouteSignature by remember { mutableStateOf<String?>(null) }
    var isProgrammaticZoom by remember { mutableStateOf(false) }
    var lastGestureZoomReported by remember { mutableStateOf<Int?>(null) }
    var lastHandledRecenterTrigger by remember { mutableIntStateOf(0) }
    var lastHandledResetNorthTrigger by remember { mutableIntStateOf(0) }
    var lastReportedBearing by remember { mutableFloatStateOf(0f) }

    // Synchronize Android host lifecycle + active tab visibility cleanly to MapView
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { source, event ->
            if (event == Lifecycle.Event.ON_DESTROY) {
                loadedStyle = null
                layersInitializedForStyle = null
                mapLibreMap = null
                lifecycleTracker.destroy(mapView)
            } else {
                lifecycleTracker.sync(mapView, source.lifecycle.currentState, latestIsVisible)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        lifecycleTracker.sync(mapView, lifecycleOwner.lifecycle.currentState, latestIsVisible)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            loadedStyle = null
            layersInitializedForStyle = null
            mapLibreMap = null
            lifecycleTracker.destroy(mapView)
        }
    }

    LaunchedEffect(mapView, isMapVisible) {
        lifecycleTracker.sync(mapView, lifecycleOwner.lifecycle.currentState, isMapVisible)
    }

    // Automatic fallback if remote OpenFreeMap style URL fails to load before style is ready
    DisposableEffect(mapView) {
        val failListener = MapView.OnDidFailLoadingMapListener {
            if (loadedStyle == null && styleFallbackTier < 2) {
                styleFallbackTier++
            }
        }
        mapView.addOnDidFailLoadingMapListener(failListener)
        onDispose {
            mapView.removeOnDidFailLoadingMapListener(failListener)
        }
    }

    // Reset fallback tier when user explicitly selects another map provider
    LaunchedEffect(mapProvider) {
        styleFallbackTier = 0
    }

    fun applyStyle(map: MapLibreMap, provider: MapTileProvider, tier: Int) {
        val requestId = ++styleRequestId
        loadedStyle = null
        layersInitializedForStyle = null
        val builder = when (provider) {
            MapTileProvider.OPEN_STREET_MAP -> Style.Builder().fromJson(OpenFreeMapStyles.OSM_RASTER_FALLBACK_JSON)
            MapTileProvider.VOYAGER -> when {
                tier >= 1 -> Style.Builder().fromJson(OpenFreeMapStyles.OSM_RASTER_FALLBACK_JSON)
                else -> Style.Builder().fromUri(OpenFreeMapStyles.BRIGHT)
            }
            MapTileProvider.HYBRID_VECTOR -> when {
                tier >= 2 -> Style.Builder().fromJson(OpenFreeMapStyles.OSM_RASTER_FALLBACK_JSON)
                tier == 1 -> Style.Builder().fromUri(OpenFreeMapStyles.BRIGHT)
                else -> Style.Builder().fromUri(OpenFreeMapStyles.LIBERTY)
            }
        }
        map.setStyle(builder) { style ->
            if (requestId != styleRequestId || !style.isFullyLoaded || map.style !== style) {
                return@setStyle
            }
            try {
                ensureRoadGuideLayers(style)
                layersInitializedForStyle = style
                loadedStyle = style
                updateGreenZonesSources(
                    style = style,
                    greenZones = latestGreenZones,
                    showGreenZones = latestShowGreenZones,
                    selectedGreenZoneId = latestSelectedGreenZoneId
                )
                updateAirQualitySources(style = style, airGridSamples = latestAirSamples)
                updateAltRoutesSource(
                    style = style,
                    alternativeRoutes = latestAlts,
                    selectedRouteId = latestSelectedId
                )
                updateActiveRouteAndMarkersSources(
                    style = style,
                    points = latestPoints,
                    originLat = latestOriginLat,
                    originLon = latestOriginLon,
                    destLat = latestDestLat,
                    destLon = latestDestLon
                )
                updateUserLocationSource(
                    style = style,
                    currentLat = latestCurrentLat,
                    currentLon = latestCurrentLon
                )
            } catch (_: IllegalStateException) {
                loadedStyle = null
                layersInitializedForStyle = null
            }
        }
    }

    // Initialize MapLibreMap once (style is loaded by the LaunchedEffect below once mapLibreMap is set)
    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            map.uiSettings.apply {
                isCompassEnabled = false
                isRotateGesturesEnabled = true
                isTiltGesturesEnabled = true
                isZoomGesturesEnabled = true
                isScrollGesturesEnabled = true
                isLogoEnabled = false
                isAttributionEnabled = true
            }

            val initialLat = if (latestPoints.isNotEmpty()) latestPoints.first().latitude else latestCurrentLat
            val initialLon = if (latestPoints.isNotEmpty()) latestPoints.first().longitude else latestCurrentLon
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(initialLat, initialLon))
                .zoom(latestZoomLevel.toDouble())
                .build()

            map.addOnMapClickListener { latLng ->
                val handler = latestOnMapClick
                if (handler != null) {
                    handler(latLng.latitude, latLng.longitude)
                    true
                } else {
                    val zoneClickHandler = latestOnGreenZoneClick
                    if (latestShowGreenZones && latestGreenZones.isNotEmpty() && zoneClickHandler != null) {
                        val hit = GreenZoneEvaluator.findGreenZoneAt(
                            lat = latLng.latitude,
                            lon = latLng.longitude,
                            zones = latestGreenZones
                        )
                        if (hit != null) {
                            zoneClickHandler(hit)
                            true
                        } else if (latestSelectedGreenZoneId != null) {
                            zoneClickHandler(null)
                            false
                        } else {
                            false
                        }
                    } else {
                        false
                    }
                }
            }

            map.addOnCameraMoveListener {
                val normalized = normalizeMapBearingDegrees(map.cameraPosition.bearing)
                if (kotlin.math.abs(normalized - lastReportedBearing) >= 0.4f ||
                    (normalized == 0f && lastReportedBearing != 0f)
                ) {
                    lastReportedBearing = normalized
                    latestOnBearingChanged?.invoke(normalized)
                }
            }

            map.addOnCameraIdleListener {
                val camPos = map.cameraPosition
                val normalized = normalizeMapBearingDegrees(camPos.bearing)
                if (kotlin.math.abs(normalized - lastReportedBearing) >= 0.1f ||
                    (normalized == 0f && lastReportedBearing != 0f)
                ) {
                    lastReportedBearing = normalized
                    latestOnBearingChanged?.invoke(normalized)
                }
                if (!isProgrammaticZoom) {
                    val camZoom = camPos.zoom.roundToInt().coerceIn(3, 19)
                    if (camZoom != latestZoomLevel) {
                        lastGestureZoomReported = camZoom
                        latestOnZoomChanged(camZoom)
                    }
                    camPos.target?.let { target ->
                        latestOnMapCameraMoved?.invoke(target.latitude, target.longitude, camPos.zoom)
                    }
                }
                isProgrammaticZoom = false
            }

            mapLibreMap = map
        }
    }

    // Load / reload style once when MapLibreMap becomes ready or user switches tile provider / fallback tier
    LaunchedEffect(mapLibreMap, mapProvider, styleFallbackTier) {
        val map = mapLibreMap ?: return@LaunchedEffect
        applyStyle(map, mapProvider, styleFallbackTier)
    }

    fun withReadyOverlayStyle(block: (Style) -> Unit) {
        val activeStyle = mapLibreMap?.style ?: return
        if (activeStyle !== loadedStyle || !activeStyle.isFullyLoaded) return
        try {
            if (layersInitializedForStyle !== activeStyle) {
                ensureRoadGuideLayers(activeStyle)
                layersInitializedForStyle = activeStyle
            }
            block(activeStyle)
        } catch (_: IllegalStateException) {
            loadedStyle = null
            layersInitializedForStyle = null
        }
    }

    // 1. Live GPS Marker updates independently from heavy polygon/route overlays
    LaunchedEffect(loadedStyle, currentLat, currentLon) {
        withReadyOverlayStyle { style ->
            updateUserLocationSource(style, currentLat, currentLon)
        }
    }

    // 2. Green Zones polygons update only when green zones visibility, dataset, or selection changes
    LaunchedEffect(loadedStyle, greenZones, showGreenZones, selectedGreenZoneId) {
        withReadyOverlayStyle { style ->
            updateGreenZonesSources(style, greenZones, showGreenZones, selectedGreenZoneId)
        }
    }

    // 3. Spatial air quality grid & station markers
    LaunchedEffect(loadedStyle, airGridSamples) {
        withReadyOverlayStyle { style ->
            updateAirQualitySources(style, airGridSamples)
        }
    }

    // 4. Alternative routes
    LaunchedEffect(loadedStyle, alternativeRoutes, selectedRouteId) {
        withReadyOverlayStyle { style ->
            updateAltRoutesSource(style, alternativeRoutes, selectedRouteId)
        }
    }

    // 5. Active route & origin/destination pins
    LaunchedEffect(loadedStyle, points, originLat, originLon, destinationLat, destinationLon) {
        withReadyOverlayStyle { style ->
            updateActiveRouteAndMarkersSources(
                style = style,
                points = points,
                originLat = originLat,
                originLon = originLon,
                destLat = destinationLat,
                destLon = destinationLon
            )
        }
    }

    // Coordinate Recenter and explicit +/- zoom button presses cleanly without colliding animations
    LaunchedEffect(mapLibreMap, zoomLevel, recenterTrigger) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (recenterTrigger > lastHandledRecenterTrigger) {
            lastHandledRecenterTrigger = recenterTrigger
            lastGestureZoomReported = null
            isProgrammaticZoom = true
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(currentLat, currentLon), 15.5),
                450
            )
            return@LaunchedEffect
        }
        if (lastGestureZoomReported == zoomLevel) {
            lastGestureZoomReported = null
            return@LaunchedEffect
        }
        val currentMapZoom = map.cameraPosition.zoom
        if (kotlin.math.abs(currentMapZoom - zoomLevel.toDouble()) >= 0.4) {
            isProgrammaticZoom = true
            map.animateCamera(CameraUpdateFactory.zoomTo(zoomLevel.toDouble()), 260)
        }
    }

    // Smoothly reset map orientation to North Up (0° bearing) when user taps the dynamic compass
    LaunchedEffect(mapLibreMap, resetNorthTrigger) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (resetNorthTrigger > lastHandledResetNorthTrigger) {
            lastHandledResetNorthTrigger = resetNorthTrigger
            val currentCam = map.cameraPosition
            val northCam = CameraPosition.Builder(currentCam)
                .bearing(0.0)
                .build()
            isProgrammaticZoom = true
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(northCam),
                360,
                object : MapLibreMap.CancelableCallback {
                    override fun onCancel() {
                        isProgrammaticZoom = false
                        val remaining = normalizeMapBearingDegrees(map.cameraPosition.bearing)
                        lastReportedBearing = remaining
                        latestOnBearingChanged?.invoke(remaining)
                    }

                    override fun onFinish() {
                        isProgrammaticZoom = false
                        lastReportedBearing = 0f
                        latestOnBearingChanged?.invoke(0f)
                    }
                }
            )
        }
    }

    // Automatically fit camera bounds when a new planned route arrives
    LaunchedEffect(mapLibreMap, points) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (points.size >= 2) {
            val sig = "${points.first().latitude},${points.first().longitude}->${points.last().latitude},${points.last().longitude}:${points.size}"
            if (sig != lastFittedRouteSignature) {
                lastFittedRouteSignature = sig
                val boundsBuilder = LatLngBounds.Builder()
                points.forEach { pt -> boundsBuilder.include(LatLng(pt.latitude, pt.longitude)) }
                try {
                    val bounds = boundsBuilder.build()
                    isProgrammaticZoom = true
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngBounds(bounds, 120, 220, 120, 280),
                        550
                    )
                } catch (_: Exception) {
                    // Bounds degenerate (identical points): fall back to centering
                    isProgrammaticZoom = true
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(points.first().latitude, points.first().longitude),
                            15.0
                        ),
                        400
                    )
                }
            }
        } else {
            lastFittedRouteSignature = null
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier.testTag("maplibre_native_view")
    )
}

private fun ensureRoadGuideLayers(style: Style) {
    if (!style.isFullyLoaded) return

    // Keep street names, park names, and road labels readable above polygon fills
    val firstSymbolLayerId = style.layers.firstOrNull { it is SymbolLayer }?.id
    fun addBelowLabels(layer: Layer) {
        if (firstSymbolLayerId != null && style.getLayer(firstSymbolLayerId) != null) {
            style.addLayerBelow(layer, firstSymbolLayerId)
        } else {
            style.addLayer(layer)
        }
    }

    // -1. Interactive Green Zones polygons (OSM geometry, placed below street/POI text labels)
    if (style.getSource(MapLibreLayerIds.GREEN_ZONES_SOURCE) == null) {
        style.addSource(GeoJsonSource(MapLibreLayerIds.GREEN_ZONES_SOURCE))
    }
    if (style.getLayer(MapLibreLayerIds.GREEN_ZONES_FILL_LAYER) == null) {
        addBelowLabels(
            FillLayer(MapLibreLayerIds.GREEN_ZONES_FILL_LAYER, MapLibreLayerIds.GREEN_ZONES_SOURCE).withProperties(
                fillColor(Expression.get("fillColor")),
                fillOpacity(Expression.get("fillOpacity"))
            )
        )
    }
    if (style.getLayer(MapLibreLayerIds.GREEN_ZONES_OUTLINE_LAYER) == null) {
        addBelowLabels(
            LineLayer(MapLibreLayerIds.GREEN_ZONES_OUTLINE_LAYER, MapLibreLayerIds.GREEN_ZONES_SOURCE).withProperties(
                lineColor(Expression.get("strokeColor")),
                lineWidth(2.0f),
                lineOpacity(0.88f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getSource(MapLibreLayerIds.GREEN_ZONES_SELECTED_SOURCE) == null) {
        style.addSource(GeoJsonSource(MapLibreLayerIds.GREEN_ZONES_SELECTED_SOURCE))
    }
    if (style.getLayer(MapLibreLayerIds.GREEN_ZONES_SELECTED_LAYER) == null) {
        addBelowLabels(
            LineLayer(MapLibreLayerIds.GREEN_ZONES_SELECTED_LAYER, MapLibreLayerIds.GREEN_ZONES_SELECTED_SOURCE).withProperties(
                lineColor(AndroidColor.parseColor("#1B5E20")),
                lineWidth(3.8f),
                lineOpacity(0.96f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    // 0. Real CAMS Spatial Air Quality Cells & Sensor.Community Hardware Stations (below routes)
    if (style.getSource(MapLibreLayerIds.AQ_GRID_SOURCE) == null) {
        style.addSource(GeoJsonSource(MapLibreLayerIds.AQ_GRID_SOURCE))
    }
    if (style.getLayer(MapLibreLayerIds.AQ_GRID_LAYER) == null) {
        style.addLayer(
            CircleLayer(MapLibreLayerIds.AQ_GRID_LAYER, MapLibreLayerIds.AQ_GRID_SOURCE).withProperties(
                circleRadius(36f),
                circleColor(Expression.get("color")),
                circleOpacity(0.18f),
                circleStrokeColor(Expression.get("color")),
                circleStrokeWidth(1.5f),
                circleStrokeOpacity(0.45f)
            )
        )
    }

    if (style.getSource(MapLibreLayerIds.AQ_STATION_SOURCE) == null) {
        style.addSource(GeoJsonSource(MapLibreLayerIds.AQ_STATION_SOURCE))
    }
    if (style.getLayer(MapLibreLayerIds.AQ_STATION_LAYER) == null) {
        style.addLayer(
            CircleLayer(MapLibreLayerIds.AQ_STATION_LAYER, MapLibreLayerIds.AQ_STATION_SOURCE).withProperties(
                circleRadius(7.5f),
                circleColor(Expression.get("color")),
                circleStrokeColor(AndroidColor.WHITE),
                circleStrokeWidth(2.2f)
            )
        )
    }

    if (style.getSource(MapLibreLayerIds.ALT_ROUTES_SOURCE) == null) {
        style.addSource(GeoJsonSource(MapLibreLayerIds.ALT_ROUTES_SOURCE))
    }
    if (style.getLayer(MapLibreLayerIds.ALT_ROUTES_LAYER) == null) {
        style.addLayer(
            LineLayer(MapLibreLayerIds.ALT_ROUTES_LAYER, MapLibreLayerIds.ALT_ROUTES_SOURCE).withProperties(
                lineColor(AndroidColor.parseColor("#6E8778")),
                lineWidth(4.5f),
                lineOpacity(0.55f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getSource(MapLibreLayerIds.ACTIVE_ROUTE_SOURCE) == null) {
        style.addSource(GeoJsonSource(MapLibreLayerIds.ACTIVE_ROUTE_SOURCE))
    }
    if (style.getLayer(MapLibreLayerIds.ACTIVE_ROUTE_CASING_LAYER) == null) {
        style.addLayer(
            LineLayer(MapLibreLayerIds.ACTIVE_ROUTE_CASING_LAYER, MapLibreLayerIds.ACTIVE_ROUTE_SOURCE).withProperties(
                lineColor(AndroidColor.WHITE),
                lineWidth(9.5f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(MapLibreLayerIds.ACTIVE_ROUTE_LAYER) == null) {
        style.addLayer(
            LineLayer(MapLibreLayerIds.ACTIVE_ROUTE_LAYER, MapLibreLayerIds.ACTIVE_ROUTE_SOURCE).withProperties(
                // Strict Road Guide Green (#2E7D32)
                lineColor(AndroidColor.parseColor("#2E7D32")),
                lineWidth(5.8f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getSource(MapLibreLayerIds.ORIGIN_SOURCE) == null) {
        style.addSource(GeoJsonSource(MapLibreLayerIds.ORIGIN_SOURCE))
    }
    if (style.getLayer(MapLibreLayerIds.ORIGIN_LAYER) == null) {
        style.addLayer(
            CircleLayer(MapLibreLayerIds.ORIGIN_LAYER, MapLibreLayerIds.ORIGIN_SOURCE).withProperties(
                circleRadius(8.5f),
                circleColor(AndroidColor.parseColor("#2E7D32")),
                circleStrokeColor(AndroidColor.WHITE),
                circleStrokeWidth(3f)
            )
        )
    }

    if (style.getSource(MapLibreLayerIds.DEST_SOURCE) == null) {
        style.addSource(GeoJsonSource(MapLibreLayerIds.DEST_SOURCE))
    }
    if (style.getLayer(MapLibreLayerIds.DEST_LAYER) == null) {
        style.addLayer(
            CircleLayer(MapLibreLayerIds.DEST_LAYER, MapLibreLayerIds.DEST_SOURCE).withProperties(
                circleRadius(9.5f),
                circleColor(AndroidColor.parseColor("#E53935")),
                circleStrokeColor(AndroidColor.WHITE),
                circleStrokeWidth(3f)
            )
        )
    }

    if (style.getSource(MapLibreLayerIds.USER_SOURCE) == null) {
        style.addSource(GeoJsonSource(MapLibreLayerIds.USER_SOURCE))
    }
    if (style.getLayer(MapLibreLayerIds.USER_HALO_LAYER) == null) {
        style.addLayer(
            CircleLayer(MapLibreLayerIds.USER_HALO_LAYER, MapLibreLayerIds.USER_SOURCE).withProperties(
                circleRadius(12f),
                circleColor(AndroidColor.parseColor("#5592FF5F"))
            )
        )
    }
    if (style.getLayer(MapLibreLayerIds.USER_CORE_LAYER) == null) {
        style.addLayer(
            CircleLayer(MapLibreLayerIds.USER_CORE_LAYER, MapLibreLayerIds.USER_SOURCE).withProperties(
                circleRadius(6.5f),
                circleColor(AndroidColor.parseColor("#1B5E20")),
                circleStrokeColor(AndroidColor.WHITE),
                circleStrokeWidth(2.5f)
            )
        )
    }
}

private fun aqiSampleColorHex(sample: AirGridSample): String {
    if (sample.isStale) return "#78909C"
    val aqi = sample.europeanAqi
    val pm25 = sample.pm25
    return when {
        aqi != null -> when {
            aqi <= 20 -> "#2E7D32"
            aqi <= 40 -> "#66BB6A"
            aqi <= 60 -> "#F9A825"
            aqi <= 80 -> "#EF6C00"
            else -> "#C62828"
        }
        pm25 != null -> when {
            pm25 <= 10f -> "#2E7D32"
            pm25 <= 20f -> "#66BB6A"
            pm25 <= 35f -> "#F9A825"
            pm25 <= 50f -> "#EF6C00"
            else -> "#C62828"
        }
        else -> "#78909C"
    }
}

private fun greenZoneColors(zone: GreenZone, isSelected: Boolean): Triple<String, Float, String> {
    val (fillHex, strokeHex) = when {
        zone.ecoScore >= 78 || zone.type == GreenZoneType.URBAN_FOREST -> "#2E7D32" to "#1B5E20"
        zone.type == GreenZoneType.WATERFRONT_EMBANKMENT -> "#43A047" to "#2E7D32"
        zone.ecoScore >= 60 -> "#4CAF50" to "#2E7D32"
        else -> "#66BB6A" to "#388E3C"
    }
    val opacity = if (isSelected) 0.42f else 0.25f
    return Triple(fillHex, opacity, strokeHex)
}

private fun updateGreenZonesSources(
    style: Style,
    greenZones: List<GreenZone>,
    showGreenZones: Boolean,
    selectedGreenZoneId: String?
) {
    if (!style.isFullyLoaded) return
    val greenFeatures = mutableListOf<Feature>()
    val selectedGreenFeatures = mutableListOf<Feature>()
    if (showGreenZones && greenZones.isNotEmpty()) {
        for (zone in greenZones) {
            val isSelected = zone.id == selectedGreenZoneId
            val (fillHex, fillAlpha, strokeHex) = greenZoneColors(zone, isSelected)
            for (poly in zone.polygons) {
                val outerValid = poly.outerRing.filter { it.latitude.isFinite() && it.longitude.isFinite() }
                if (outerValid.size < 4) continue
                try {
                    val closedOuter = if (outerValid.first() == outerValid.last()) outerValid else outerValid + outerValid.first()
                    val rings = buildList {
                        add(closedOuter.map { Point.fromLngLat(it.longitude, it.latitude) })
                        poly.innerRings.forEach { hole ->
                            val validHole = hole.filter { it.latitude.isFinite() && it.longitude.isFinite() }
                            if (validHole.size >= 3) {
                                val closedHole = if (validHole.first() == validHole.last()) validHole else validHole + validHole.first()
                                if (closedHole.size >= 4) {
                                    add(closedHole.map { Point.fromLngLat(it.longitude, it.latitude) })
                                }
                            }
                        }
                    }
                    val geometry = Polygon.fromLngLats(rings)
                    val feature = Feature.fromGeometry(geometry).apply {
                        addStringProperty("zoneId", zone.id)
                        addStringProperty("fillColor", fillHex)
                        addNumberProperty("fillOpacity", fillAlpha)
                        addStringProperty("strokeColor", strokeHex)
                    }
                    greenFeatures.add(feature)
                    if (isSelected) {
                        selectedGreenFeatures.add(Feature.fromGeometry(geometry))
                    }
                } catch (e: Exception) {
                    com.example.data.api.NetworkDiagnosticLogger.logWarning(
                        tag = "EcoMapViewGeoJson",
                        stage = "mapbox_geojson_render",
                        url = "zone:${zone.id}",
                        message = "Skipping invalid polygon for ${zone.name}: ${e.message}",
                        throwable = e
                    )
                }
            }
        }
    }
    style.getSourceAs<GeoJsonSource>(MapLibreLayerIds.GREEN_ZONES_SOURCE)
        ?.setGeoJson(FeatureCollection.fromFeatures(greenFeatures))
    style.getSourceAs<GeoJsonSource>(MapLibreLayerIds.GREEN_ZONES_SELECTED_SOURCE)
        ?.setGeoJson(FeatureCollection.fromFeatures(selectedGreenFeatures))
}

private fun updateAirQualitySources(
    style: Style,
    airGridSamples: List<AirGridSample>
) {
    if (!style.isFullyLoaded) return
    val gridFeatures = airGridSamples
        .filter { it.origin == AirDataOrigin.MODELLED_CAMS && (it.europeanAqi != null || it.pm25 != null) }
        .map { sample ->
            Feature.fromGeometry(Point.fromLngLat(sample.longitude, sample.latitude)).apply {
                addStringProperty("color", aqiSampleColorHex(sample))
            }
        }
    style.getSourceAs<GeoJsonSource>(MapLibreLayerIds.AQ_GRID_SOURCE)
        ?.setGeoJson(FeatureCollection.fromFeatures(gridFeatures))

    val stationFeatures = airGridSamples
        .filter { it.origin == AirDataOrigin.MEASURED_STATION && (it.pm25 != null || it.pm10 != null) }
        .map { sample ->
            Feature.fromGeometry(Point.fromLngLat(sample.longitude, sample.latitude)).apply {
                addStringProperty("color", aqiSampleColorHex(sample))
            }
        }
    style.getSourceAs<GeoJsonSource>(MapLibreLayerIds.AQ_STATION_SOURCE)
        ?.setGeoJson(FeatureCollection.fromFeatures(stationFeatures))
}

private fun updateAltRoutesSource(
    style: Style,
    alternativeRoutes: List<EcoAlternativeRoute>,
    selectedRouteId: String?
) {
    if (!style.isFullyLoaded) return
    val altFeatures = alternativeRoutes
        .filter { it.id != selectedRouteId && it.points.size >= 2 }
        .map { route ->
            val pts = route.points.map { Point.fromLngLat(it.longitude, it.latitude) }
            Feature.fromGeometry(LineString.fromLngLats(pts))
        }
    style.getSourceAs<GeoJsonSource>(MapLibreLayerIds.ALT_ROUTES_SOURCE)
        ?.setGeoJson(FeatureCollection.fromFeatures(altFeatures))
}

private fun updateActiveRouteAndMarkersSources(
    style: Style,
    points: List<RoutePoint>,
    originLat: Double?,
    originLon: Double?,
    destLat: Double?,
    destLon: Double?
) {
    if (!style.isFullyLoaded) return
    val activeFeatures = if (points.size >= 2) {
        val pts = points.map { Point.fromLngLat(it.longitude, it.latitude) }
        listOf(Feature.fromGeometry(LineString.fromLngLats(pts)))
    } else {
        emptyList()
    }
    style.getSourceAs<GeoJsonSource>(MapLibreLayerIds.ACTIVE_ROUTE_SOURCE)
        ?.setGeoJson(FeatureCollection.fromFeatures(activeFeatures))

    val oLat = originLat ?: points.firstOrNull()?.latitude
    val oLon = originLon ?: points.firstOrNull()?.longitude
    val originFeatures = if (oLat != null && oLon != null) {
        listOf(Feature.fromGeometry(Point.fromLngLat(oLon, oLat)))
    } else {
        emptyList()
    }
    style.getSourceAs<GeoJsonSource>(MapLibreLayerIds.ORIGIN_SOURCE)
        ?.setGeoJson(FeatureCollection.fromFeatures(originFeatures))

    val dLat = destLat ?: points.lastOrNull()?.latitude
    val dLon = destLon ?: points.lastOrNull()?.longitude
    val destFeatures = if (dLat != null && dLon != null) {
        listOf(Feature.fromGeometry(Point.fromLngLat(dLon, dLat)))
    } else {
        emptyList()
    }
    style.getSourceAs<GeoJsonSource>(MapLibreLayerIds.DEST_SOURCE)
        ?.setGeoJson(FeatureCollection.fromFeatures(destFeatures))
}

private fun updateUserLocationSource(
    style: Style,
    currentLat: Double,
    currentLon: Double
) {
    if (!style.isFullyLoaded) return
    style.getSourceAs<GeoJsonSource>(MapLibreLayerIds.USER_SOURCE)
        ?.setGeoJson(Feature.fromGeometry(Point.fromLngLat(currentLon, currentLat)))
}

@Composable
private fun RobolectricPreviewMapFallback(
    modifier: Modifier,
    points: List<RoutePoint>,
    currentLat: Double,
    currentLon: Double,
    originLat: Double?,
    originLon: Double?,
    destinationLat: Double?,
    destinationLon: Double?,
    airGridSamples: List<AirGridSample>,
    zoomLevel: Int,
    resetNorthTrigger: Int = 0,
    onBearingChanged: ((Float) -> Unit)? = null,
    onMapClick: ((Double, Double) -> Unit)?,
    greenZones: List<GreenZone> = emptyList(),
    showGreenZones: Boolean = false,
    selectedGreenZoneId: String? = null,
    onGreenZoneClick: ((GreenZone?) -> Unit)? = null,
    autoFitPoints: Boolean = false
) {
    val latestOnBearingChanged by rememberUpdatedState(onBearingChanged)
    val latestGreenZones by rememberUpdatedState(greenZones)
    val latestShowGreenZones by rememberUpdatedState(showGreenZones)
    val latestSelectedGreenZoneId by rememberUpdatedState(selectedGreenZoneId)
    val latestOnGreenZoneClick by rememberUpdatedState(onGreenZoneClick)
    var handledResetNorthTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(resetNorthTrigger) {
        if (resetNorthTrigger > handledResetNorthTrigger) {
            handledResetNorthTrigger = resetNorthTrigger
            latestOnBearingChanged?.invoke(0f)
        }
    }

    val density = LocalDensity.current
    val tileSizePx = with(density) { 256.dp.toPx() }
    val (centerLat, centerLon) = remember(points, currentLat, currentLon, autoFitPoints) {
        if (autoFitPoints && points.size >= 2) {
            val minLat = points.minOf { it.latitude }
            val maxLat = points.maxOf { it.latitude }
            val minLon = points.minOf { it.longitude }
            val maxLon = points.maxOf { it.longitude }
            ((minLat + maxLat) / 2.0) to ((minLon + maxLon) / 2.0)
        } else if (points.isNotEmpty()) {
            points.first().latitude to points.first().longitude
        } else {
            currentLat to currentLon
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .background(Color(0xFFE7EFEA))
            .semantics {
                val greenCount = if (showGreenZones) greenZones.size else 0
                contentDescription = "map_points_${points.size}"
                stateDescription = "green_$greenCount"
            }
            .testTag("eco_map_canvas")
    ) {
        val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(100f)
        val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(100f)

        val effectiveZoom = remember(points, zoomLevel, autoFitPoints, canvasW, canvasH, tileSizePx) {
            if (!autoFitPoints || points.size < 2) {
                zoomLevel
            } else {
                val latSpan = (points.maxOf { it.latitude } - points.minOf { it.latitude }).coerceAtLeast(0.0015)
                val lonSpan = (points.maxOf { it.longitude } - points.minOf { it.longitude }).coerceAtLeast(0.0015)
                var bestZoom = 16
                while (bestZoom > 10) {
                    val worldPx = (1 shl bestZoom) * tileSizePx
                    val spanPxX = (lonSpan / 360.0) * worldPx
                    val spanPxY = (latSpan / 180.0) * worldPx
                    if (spanPxX <= canvasW * 0.72f && spanPxY <= canvasH * 0.72f) break
                    bestZoom--
                }
                bestZoom
            }
        }

        fun lonToTileX(lon: Double, z: Int): Double = (lon + 180.0) / 360.0 * (1 shl z)
        fun latToTileY(lat: Double, z: Int): Double {
            val clamped = lat.coerceIn(-85.05112878, 85.05112878)
            val rad = Math.toRadians(clamped)
            return (1.0 - asinh(tan(rad)) / PI) / 2.0 * (1 shl z)
        }

        val cTileX = lonToTileX(centerLon, effectiveZoom)
        val cTileY = latToTileY(centerLat, effectiveZoom)

        fun project(lat: Double, lon: Double): Offset {
            val px = lonToTileX(lon, effectiveZoom)
            val py = latToTileY(lat, effectiveZoom)
            return Offset(
                x = canvasW / 2f + ((px - cTileX) * tileSizePx).toFloat(),
                y = canvasH / 2f + ((py - cTileY) * tileSizePx).toFloat()
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onMapClick, centerLat, centerLon, effectiveZoom) {
                    detectTapGestures { offset ->
                        val dLon = ((offset.x - canvasW / 2f) / tileSizePx) * (360.0 / (1 shl effectiveZoom))
                        val dLat = -((offset.y - canvasH / 2f) / tileSizePx) * (200.0 / (1 shl effectiveZoom))
                        val tapLat = centerLat + dLat
                        val tapLon = centerLon + dLon
                        if (onMapClick != null) {
                            onMapClick(tapLat, tapLon)
                        } else if (latestShowGreenZones && latestGreenZones.isNotEmpty()) {
                            val hit = GreenZoneEvaluator.findGreenZoneAt(tapLat, tapLon, latestGreenZones)
                            if (hit != null) {
                                latestOnGreenZoneClick?.invoke(hit)
                            } else if (latestSelectedGreenZoneId != null) {
                                latestOnGreenZoneClick?.invoke(null)
                            }
                        }
                    }
                }
        ) {
            // Subtle street grid lines for preview visibility
            val gridStep = 72.dp.toPx()
            var gx = 0f
            while (gx < size.width) {
                drawLine(Color.White.copy(alpha = 0.65f), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 3f)
                gx += gridStep
            }
            var gy = 0f
            while (gy < size.height) {
                drawLine(Color.White.copy(alpha = 0.65f), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 3f)
                gy += gridStep
            }

            // Render Green Zones real Polygon/MultiPolygon rings with inner hole support
            if (showGreenZones && greenZones.isNotEmpty()) {
                for (zone in greenZones) {
                    val isSelected = zone.id == selectedGreenZoneId
                    for (poly in zone.polygons) {
                        if (poly.outerRing.size < 3) continue
                        val polyPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            val outerFirst = project(poly.outerRing.first().latitude, poly.outerRing.first().longitude)
                            moveTo(outerFirst.x, outerFirst.y)
                            for (i in 1 until poly.outerRing.size) {
                                val p = project(poly.outerRing[i].latitude, poly.outerRing[i].longitude)
                                lineTo(p.x, p.y)
                            }
                            close()
                            poly.innerRings.forEach { hole ->
                                if (hole.size >= 3) {
                                    val hFirst = project(hole.first().latitude, hole.first().longitude)
                                    moveTo(hFirst.x, hFirst.y)
                                    for (i in 1 until hole.size) {
                                        val hp = project(hole[i].latitude, hole[i].longitude)
                                        lineTo(hp.x, hp.y)
                                    }
                                    close()
                                }
                            }
                        }
                        drawPath(
                            path = polyPath,
                            color = Color(0xFF2E7D32).copy(alpha = if (isSelected) 0.42f else 0.26f)
                        )
                        drawPath(
                            path = polyPath,
                            color = if (isSelected) Color(0xFF1B5E20) else Color(0xFF2E7D32).copy(alpha = 0.85f),
                            style = Stroke(width = if (isSelected) 5.5f else 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }

            if (points.size >= 2) {
                val path = Path().apply {
                    val first = project(points.first().latitude, points.first().longitude)
                    moveTo(first.x, first.y)
                    for (i in 1 until points.size) {
                        val pt = project(points[i].latitude, points[i].longitude)
                        lineTo(pt.x, pt.y)
                    }
                }
                drawPath(path, Color.White, style = Stroke(12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, Color(0xFF2E7D32), style = Stroke(7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            val oLat = originLat ?: points.firstOrNull()?.latitude
            val oLon = originLon ?: points.firstOrNull()?.longitude
            if (oLat != null && oLon != null) {
                val op = project(oLat, oLon)
                drawCircle(Color.White, 10.dp.toPx(), op)
                drawCircle(Color(0xFF2E7D32), 7.dp.toPx(), op)
            }

            val dLat = destinationLat ?: points.lastOrNull()?.latitude
            val dLon = destinationLon ?: points.lastOrNull()?.longitude
            if (dLat != null && dLon != null) {
                val dp = project(dLat, dLon)
                drawCircle(Color.White, 11.dp.toPx(), dp)
                drawCircle(BrandOrange, 8.dp.toPx(), dp)
            }

            val cur = project(currentLat, currentLon)
            drawCircle(Color.White, 11.dp.toPx(), cur)
            drawCircle(BrandSignalLime, 8.dp.toPx(), cur)
            drawCircle(BrandMoveGreenDark, 4.dp.toPx(), cur)
        }
    }
}
