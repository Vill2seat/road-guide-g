package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.DailyReportEntity
import com.example.data.local.RouteEntity
import com.example.data.local.RouteSummaryTuple
import com.example.data.local.StayEntity
import com.example.data.model.ActivityType
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.domain.CalendarDateHelper
import com.example.domain.DailyReportGenerator
import com.example.domain.GroupedSummaryJourney
import com.example.domain.PlaceAndJourneyResolver
import com.example.ui.TrackingUiState
import com.example.ui.theme.FigmaDividerColor
import com.example.ui.theme.FigmaMintContainer
import com.example.ui.theme.FigmaMintSegmentBg
import com.example.ui.theme.FigmaMintSelected
import com.example.ui.theme.FigmaPrimaryGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class HistoryComputedData(
    val filteredRoutes: List<RouteSummaryTuple>,
    val filteredStays: List<StayEntity>,
    val journeyByRouteId: Map<Long, GroupedSummaryJourney>,
    val totalMeters: Long,
    val totalSeconds: Long,
    val walkingMeters: Long,
    val avgGreenInt: Int
)

private fun computeHistoryData(
    routes: List<RouteSummaryTuple>,
    stays: List<StayEntity>,
    selectedPeriod: Int,
    startOfToday: Long,
    language: AppLanguage,
    includeLive: Boolean,
    trackingState: TrackingUiState
): HistoryComputedData {
    val filteredRoutes = when (selectedPeriod) {
        0 -> routes.filter { it.startTime >= startOfToday }
        1 -> routes.filter { it.startTime >= CalendarDateHelper.startOfDaysAgoMillis(7) }
        2 -> routes.filter { it.startTime >= CalendarDateHelper.startOfDaysAgoMillis(30) }
        else -> routes
    }
    val filteredStays = when (selectedPeriod) {
        0 -> stays.filter { it.endTime >= startOfToday }
        1 -> stays.filter { it.endTime >= CalendarDateHelper.startOfDaysAgoMillis(7) }
        2 -> stays.filter { it.endTime >= CalendarDateHelper.startOfDaysAgoMillis(30) }
        else -> stays
    }
    val groupedJourneys = PlaceAndJourneyResolver
        .groupSummariesIntoJourneys(filteredRoutes, filteredStays, language)
    val journeyByRouteId = buildMap {
        groupedJourneys.forEach { journey ->
            journey.segments.forEach { seg -> put(seg.id, journey) }
        }
    }

    val liveMeters = if (includeLive) trackingState.distanceMeters.toLong() else 0L
    val liveSeconds = if (includeLive) trackingState.elapsedSeconds else 0L
    val liveWalkMeters = if (includeLive && trackingState.activityType == ActivityType.WALK) liveMeters else 0L

    var sumMeters = liveMeters
    var sumSeconds = liveSeconds
    var sumWalkMeters = liveWalkMeters
    var greenSum = 0

    for (route in filteredRoutes) {
        sumMeters += route.distanceMeters.toLong()
        sumSeconds += route.durationSeconds
        if (route.activityType == ActivityType.WALK) {
            sumWalkMeters += route.distanceMeters.toLong()
        }
        greenSum += route.greenZonePercent
    }

    val greenPct = if (filteredRoutes.isNotEmpty()) {
        (greenSum.toFloat() / filteredRoutes.size).roundToInt().coerceIn(5, 95)
    } else if (trackingState.points.isNotEmpty()) {
        val parkCount = trackingState.points.count { it.isNearPark }
        ((parkCount * 100f) / trackingState.points.size).roundToInt()
    } else {
        0
    }

    return HistoryComputedData(
        filteredRoutes = filteredRoutes,
        filteredStays = filteredStays,
        journeyByRouteId = journeyByRouteId,
        totalMeters = sumMeters,
        totalSeconds = sumSeconds,
        walkingMeters = sumWalkMeters,
        avgGreenInt = greenPct
    )
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun HistoryScreen(
    routes: List<RouteEntity>,
    trackingState: TrackingUiState,
    language: AppLanguage,
    useMetricUnits: Boolean,
    onSelectRoute: (RouteEntity) -> Unit,
    onDeleteRoute: (RouteEntity) -> Unit,
    onUpdateRouteActivity: (RouteEntity, ActivityType) -> Unit,
    onNavigateToTracker: () -> Unit,
    stays: List<StayEntity> = emptyList(),
    dailyReports: List<DailyReportEntity> = emptyList(),
    initialReportDateKey: String? = null,
    onGenerateReportNow: () -> Unit = {}
) {
    val routeSummaries = remember(routes) { routes.map { it.toSummaryTuple() } }
    val routesById = remember(routes) { routes.associateBy { it.id } }
    HistorySummaryScreen(
        routeSummaries = routeSummaries,
        trackingState = trackingState,
        language = language,
        useMetricUnits = useMetricUnits,
        onSelectRouteId = { id -> routesById[id]?.let(onSelectRoute) },
        onNavigateToTracker = onNavigateToTracker,
        stays = stays,
        dailyReports = dailyReports,
        initialReportDateKey = initialReportDateKey,
        onGenerateReportNow = onGenerateReportNow
    )
}

@Composable
fun HistorySummaryScreen(
    routeSummaries: List<RouteSummaryTuple>,
    trackingState: TrackingUiState,
    language: AppLanguage,
    useMetricUnits: Boolean,
    onSelectRouteId: (Long) -> Unit,
    onNavigateToTracker: () -> Unit,
    stays: List<StayEntity> = emptyList(),
    dailyReports: List<DailyReportEntity> = emptyList(),
    initialReportDateKey: String? = null,
    onGenerateReportNow: () -> Unit = {}
) {
    // 0 = Today, 1 = 7 days, 2 = 30 days, 3 = All
    var selectedPeriod by remember { mutableIntStateOf(0) }
    var activeReportDialog by remember(initialReportDateKey, dailyReports) {
        mutableStateOf(
            initialReportDateKey?.let { key -> dailyReports.firstOrNull { it.dateKey == key } }
        )
    }

    val startOfToday = remember {
        CalendarDateHelper.startOfDaysAgoMillis(0)
    }

    val includeLive = selectedPeriod == 0 || selectedPeriod == 3
    val showLiveEntry = includeLive &&
        trackingState.isTimelineActive &&
        (trackingState.distanceMeters > 0 || trackingState.elapsedSeconds >= 5L)

    val computed by produceState(
        initialValue = if (routeSummaries.size <= 30) {
            computeHistoryData(
                routes = routeSummaries,
                stays = stays,
                selectedPeriod = selectedPeriod,
                startOfToday = startOfToday,
                language = language,
                includeLive = includeLive,
                trackingState = trackingState
            )
        } else {
            HistoryComputedData(emptyList(), emptyList(), emptyMap(), 0L, 0L, 0L, 0)
        },
        routeSummaries,
        stays,
        selectedPeriod,
        startOfToday,
        language,
        includeLive,
        trackingState.distanceMeters,
        trackingState.elapsedSeconds,
        trackingState.activityType,
        trackingState.points
    ) {
        value = if (routeSummaries.size <= 30) {
            computeHistoryData(
                routes = routeSummaries,
                stays = stays,
                selectedPeriod = selectedPeriod,
                startOfToday = startOfToday,
                language = language,
                includeLive = includeLive,
                trackingState = trackingState
            )
        } else {
            withContext(Dispatchers.Default) {
                computeHistoryData(
                    routes = routeSummaries,
                    stays = stays,
                    selectedPeriod = selectedPeriod,
                    startOfToday = startOfToday,
                    language = language,
                    includeLive = includeLive,
                    trackingState = trackingState
                )
            }
        }
    }

    val filteredRoutes = computed.filteredRoutes
    val filteredStays = computed.filteredStays
    val journeyByRouteId = computed.journeyByRouteId
    val totalMeters = computed.totalMeters
    val totalSeconds = computed.totalSeconds
    val walkingMeters = computed.walkingMeters
    val avgGreenInt = computed.avgGreenInt

    val latestReport = remember(dailyReports) { dailyReports.firstOrNull() }

    val currentLocale = Locale.getDefault()
    val timeFormatter = remember(currentLocale) {
        SimpleDateFormat("HH:mm", currentLocale)
    }
    val dateFormatter = remember(currentLocale) {
        SimpleDateFormat("dd.MM.yyyy", currentLocale)
    }

    val distValueText = if (useMetricUnits) {
        String.format(Locale.US, "%.1f km", totalMeters / 1000f)
    } else {
        String.format(Locale.US, "%.1f mi", totalMeters / 1609.34f)
    }
    val walkValueText = if (useMetricUnits) {
        String.format(Locale.US, "%.1f km", walkingMeters / 1000f)
    } else {
        String.format(Locale.US, "%.1f mi", walkingMeters / 1609.34f)
    }
    val durationHours = totalSeconds / 3600
    val durationMinutes = (totalSeconds % 3600) / 60
    val durationText = if (durationHours > 0) "${durationHours}h ${durationMinutes}m" else "${durationMinutes}m"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("history_screen")
    ) {
        // 1. TOP HEADER BAR (Back Arrow | Movements | Calendar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onNavigateToTracker, modifier = Modifier.testTag("movements_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Map",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = AppStrings.navMovements(language),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = { selectedPeriod = (selectedPeriod + 1) % 4 },
                modifier = Modifier.testTag("movements_calendar_button")
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarToday,
                    contentDescription = "Change Period",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // 2. SEGMENTED PERIOD PILL BAR
        PeriodFilterBar(
            selectedIndex = selectedPeriod,
            language = language,
            onSelect = { selectedPeriod = it },
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 3. 3-COLUMN SUMMARY CARD (Distance | Duration | Walking)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(vertical = 14.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SummaryStatColumn(
                    icon = Icons.Outlined.Place,
                    value = distValueText,
                    label = AppStrings.labelDistance(language),
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight(0.7f).background(FigmaDividerColor))
                SummaryStatColumn(
                    icon = Icons.Outlined.AccessTime,
                    value = durationText,
                    label = AppStrings.labelDuration(language),
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight(0.7f).background(FigmaDividerColor))
                SummaryStatColumn(
                    icon = Icons.Default.DirectionsWalk,
                    value = walkValueText,
                    label = AppStrings.labelWalking(language),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 4. VERTICAL TIMELINE LIST
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            if (latestReport != null) {
                item(key = "daily_report_banner_${latestReport.dateKey}") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { activeReportDialog = latestReport }
                            .testTag("daily_report_summary_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = FigmaMintContainer.copy(alpha = 0.72f)),
                        border = BorderStroke(1.dp, FigmaMintSelected)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Assessment, contentDescription = null, tint = FigmaPrimaryGreen, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (language == AppLanguage.RUSSIAN) "Итог дня • ${latestReport.dateKey}" else "Daily Summary • ${latestReport.dateKey}",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = FigmaPrimaryGreen
                                    )
                                    Text(
                                        text = latestReport.summaryText,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2
                                    )
                                }
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open report", tint = FigmaPrimaryGreen)
                        }
                    }
                }
            }

            // Live active timeline item (only while actually moving/elapsed >= 5s)
            if (showLiveEntry) {
                item(key = "live_session_entry") {
                    val startTimeFmt = timeFormatter.format(
                        Date(System.currentTimeMillis() - trackingState.elapsedSeconds * 1000L)
                    )
                    val liveMin = (trackingState.elapsedSeconds / 60).toInt().coerceAtLeast(1)
                    val liveDistStr = AppStrings.distanceShort(language, trackingState.distanceMeters, useMetricUnits)

                    TimelineNodeRow(
                        timeLabel = startTimeFmt,
                        icon = activityIcon(trackingState.activityType),
                        title = localizedActivityName(trackingState.activityType, language),
                        subtitle = "${AppStrings.timelineActive(language)} • ${AppStrings.minutesShort(language, liveMin)} • $liveDistStr",
                        thumbnailResId = if (trackingState.points.any { it.isNearPark }) R.drawable.img_place_park else null,
                        showLineAbove = false,
                        showLineBelow = filteredRoutes.isNotEmpty() || filteredStays.isNotEmpty(),
                        cardModifier = Modifier.testTag("live_movement_card"),
                        onClick = onNavigateToTracker
                    )
                }
            }

            if (filteredRoutes.isEmpty() && filteredStays.isEmpty() && !showLiveEntry) {
                item(key = "empty_movements") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.Place, contentDescription = null, tint = FigmaPrimaryGreen, modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = AppStrings.noSavedRoutes(language),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = AppStrings.noSavedRoutesDesc(language),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(filteredRoutes, key = { _, r -> "route_${r.id}" }) { idx, route ->
                    val parentJourney = journeyByRouteId[route.id]
                    val prevRoute = filteredRoutes.getOrNull(idx - 1)
                    val prevJourney = prevRoute?.let { journeyByRouteId[it.id] }
                    val journeyHeader = if (
                        parentJourney != null &&
                        parentJourney.segments.size >= 2 &&
                        prevJourney?.journeyId != parentJourney.journeyId
                    ) {
                        parentJourney
                    } else {
                        null
                    }

                    if (journeyHeader != null) {
                        val jMins = (journeyHeader.totalDurationSeconds / 60.0).roundToInt().coerceAtLeast(1)
                        val jDist = AppStrings.distanceShort(language, journeyHeader.totalDistanceMeters, useMetricUnits)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = FigmaMintContainer.copy(alpha = 0.85f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 2.dp, start = 50.dp)
                                .testTag("journey_header_${journeyHeader.journeyId}")
                        ) {
                            Text(
                                text = "${journeyHeader.title} • ${AppStrings.minutesShort(language, jMins)} • $jDist",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = FigmaPrimaryGreen,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    val startLabel = timeFormatter.format(Date(route.startTime))
                    val endLabel = timeFormatter.format(Date(route.endTime))
                    val dateLabel = dateFormatter.format(Date(route.startTime))
                    val mins = (route.durationSeconds / 60).toInt().coerceAtLeast(1)
                    val distStr = AppStrings.distanceShort(language, route.distanceMeters, useMetricUnits)
                    val activityLabel = localizedActivityName(route.activityType, language)

                    val subtitle = if (route.title.contains(activityLabel, ignoreCase = true)) {
                        "$startLabel – $endLabel • $dateLabel • $distStr"
                    } else {
                        "$activityLabel • ${AppStrings.minutesShort(language, mins)} • $startLabel – $endLabel • $distStr"
                    }

                    val thumbRes = when {
                        route.greenZonePercent >= 35 || route.title.contains("парк", true) || route.title.contains("park", true) -> R.drawable.img_place_park
                        route.title.contains("офис", true) || route.title.contains("office", true) -> R.drawable.img_place_office
                        route.title.contains("дом", true) || route.title.contains("home", true) -> R.drawable.img_place_home
                        else -> null
                    }

                    val nodeIcon = when {
                        route.title.contains("дом", true) || route.title.contains("home", true) -> Icons.Default.Home
                        route.greenZonePercent >= 45 -> Icons.Default.Place
                        else -> activityIcon(route.activityType)
                    }

                    TimelineNodeRow(
                        timeLabel = startLabel,
                        icon = nodeIcon,
                        title = route.title,
                        subtitle = subtitle,
                        thumbnailResId = thumbRes,
                        showLineAbove = idx > 0 || showLiveEntry,
                        showLineBelow = idx < filteredRoutes.lastIndex || filteredStays.isNotEmpty(),
                        cardModifier = Modifier.testTag("movement_route_card_${route.id}"),
                        onClick = { onSelectRouteId(route.id) }
                    )
                }

                itemsIndexed(filteredStays, key = { _, s -> "stay_${s.id}_${s.stayUuid}" }) { sIdx, stay ->
                    val startLabel = timeFormatter.format(Date(stay.startTime))
                    val endLabel = timeFormatter.format(Date(stay.endTime))
                    val totalMin = (stay.durationSeconds / 60).toInt().coerceAtLeast(1)
                    val hrs = totalMin / 60
                    val remMin = totalMin % 60
                    val durLabel = if (hrs > 0) "${hrs}ч ${remMin}мин" else "${remMin} мин"
                    val stayIcon = when (stay.category) {
                        PlaceAndJourneyResolver.CATEGORY_HOME -> Icons.Default.Home
                        PlaceAndJourneyResolver.CATEGORY_WORK -> Icons.Default.LocationCity
                        else -> Icons.Default.Place
                    }
                    TimelineNodeRow(
                        timeLabel = startLabel,
                        icon = stayIcon,
                        title = "${stay.label} • $durLabel",
                        subtitle = if (stay.isActive) "Сейчас на месте • $startLabel – $endLabel" else "Пребывание • $startLabel – $endLabel",
                        thumbnailResId = when (stay.category) {
                            PlaceAndJourneyResolver.CATEGORY_HOME -> R.drawable.img_place_home
                            PlaceAndJourneyResolver.CATEGORY_WORK -> R.drawable.img_place_office
                            else -> null
                        },
                        showLineAbove = filteredRoutes.isNotEmpty() || sIdx > 0 || showLiveEntry,
                        showLineBelow = sIdx < filteredStays.lastIndex,
                        cardModifier = Modifier.testTag("stay_card_${stay.id}"),
                        onClick = { activeReportDialog = latestReport }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }

        // 5. BOTTOM ECO INSIGHT BANNER
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable { onNavigateToTracker() }
                .testTag("movements_green_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFD5EBD7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Eco, contentDescription = null, tint = FigmaPrimaryGreen, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    val insightText = if (language == AppLanguage.RUSSIAN) {
                        buildAnnotatedString {
                            append("Ваши маршруты сегодня на ")
                            withStyle(SpanStyle(color = FigmaPrimaryGreen, fontWeight = FontWeight.Bold)) {
                                append("$avgGreenInt% зеленее")
                            }
                            append(" среднего уровня!")
                        }
                    } else {
                        buildAnnotatedString {
                            append("Your route today was\n")
                            withStyle(SpanStyle(color = FigmaPrimaryGreen, fontWeight = FontWeight.Bold)) {
                                append("$avgGreenInt% greener")
                            }
                            append(" than average!")
                        }
                    }
                    Text(
                        text = insightText,
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    activeReportDialog?.let { report ->
        val journeys = remember(report.journeysJson) { DailyReportGenerator.parseJourneys(report.journeysJson) }
        val stayItems = remember(report.staysJson) { DailyReportGenerator.parseStays(report.staysJson) }
        AlertDialog(
            onDismissRequest = { activeReportDialog = null },
            title = {
                Text(
                    text = if (language == AppLanguage.RUSSIAN) "Итог дня • ${report.dateKey}" else "Daily Summary • ${report.dateKey}",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(report.summaryText, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = FigmaPrimaryGreen)
                    HorizontalDivider()
                    Text(
                        text = buildString {
                            append("Пешком: ${report.walkingMinutes} мин\n")
                            if (report.runningMinutes > 0) append("Бег: ${report.runningMinutes} мин\n")
                            if (report.cyclingMinutes > 0) append("Велосипед: ${report.cyclingMinutes} мин\n")
                            append("Транспорт: ${report.transitMinutes} мин\n")
                            append("Авто: ${report.drivingMinutes} мин\n")
                            append("Пребывания: ${report.stayMinutes} мин\n")
                            append("Поездок: ${report.tripCount} · ${String.format(Locale.US, "%.1f км", report.totalDistanceMeters / 1000f)}")
                        },
                        fontSize = 13.sp
                    )
                    if (journeys.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Поездки:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        journeys.forEach { j ->
                            Text("• ${j.title} (${j.durationMinutes} мин)", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            j.segments.forEach { seg ->
                                Text("   – ${seg.title} — ${seg.durationMinutes} мин", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (stayItems.isNotEmpty()) {
                        Text("Места:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        stayItems.forEach { s ->
                            Text("• ${s.label} (${s.durationMinutes} мин)", fontSize = 12.5.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onGenerateReportNow()
                    activeReportDialog = null
                }) {
                    Text(if (language == AppLanguage.RUSSIAN) "Обновить" else "Refresh")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeReportDialog = null }) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
fun PeriodFilterBar(
    selectedIndex: Int,
    language: AppLanguage,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = listOf(
        AppStrings.periodToday(language),
        AppStrings.period7Days(language),
        AppStrings.period30Days(language),
        AppStrings.periodCustom(language)
    )
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (MaterialTheme.colorScheme.surface == Color.White) FigmaMintSegmentBg else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { index, label ->
                val selected = selectedIndex == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (selected) {
                                if (MaterialTheme.colorScheme.surface == Color.White) FigmaMintSelected
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            } else Color.Transparent
                        )
                        .clickable { onSelect(index) }
                        .padding(vertical = 8.dp)
                        .testTag("period_tab_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryStatColumn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TimelineNodeRow(
    timeLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    thumbnailResId: Int?,
    showLineAbove: Boolean,
    showLineBelow: Boolean,
    cardModifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Time Column
        Text(
            text = timeLabel,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(44.dp)
        )

        // Vertical Line + Node Circle
        Box(
            modifier = Modifier
                .width(42.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            if (showLineAbove) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .fillMaxHeight(0.5f)
                        .align(Alignment.TopCenter)
                        .background(FigmaMintSelected)
                )
            }
            if (showLineBelow) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .fillMaxHeight(0.5f)
                        .align(Alignment.BottomCenter)
                        .background(FigmaMintSelected)
                )
            }
            Surface(
                shape = CircleShape,
                color = FigmaMintContainer,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = FigmaPrimaryGreen,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Timeline Card
        Card(
            modifier = cardModifier
                .weight(1f)
                .padding(vertical = 5.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onClick),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                if (thumbnailResId != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Image(
                        painter = painterResource(id = thumbnailResId),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(74.dp)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

fun activityIcon(type: ActivityType): androidx.compose.ui.graphics.vector.ImageVector = when (type) {
    ActivityType.WALK -> Icons.Default.DirectionsWalk
    ActivityType.RUN -> Icons.Default.DirectionsRun
    ActivityType.BIKE -> Icons.Default.DirectionsBike
    ActivityType.TRANSIT -> Icons.Default.DirectionsBus
    ActivityType.CAR -> Icons.Default.DirectionsCar
    ActivityType.STATIONARY -> Icons.Default.Schedule
}

fun localizedActivityName(type: ActivityType, lang: AppLanguage): String = when (type) {
    ActivityType.WALK -> AppStrings.labelWalking(lang)
    ActivityType.RUN -> AppStrings.labelRunning(lang)
    ActivityType.BIKE -> AppStrings.labelBike(lang)
    ActivityType.TRANSIT -> AppStrings.labelTransit(lang)
    ActivityType.CAR -> AppStrings.labelCar(lang)
    ActivityType.STATIONARY -> AppStrings.labelWaiting(lang)
}
