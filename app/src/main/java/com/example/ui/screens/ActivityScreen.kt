package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.RouteEntity
import com.example.data.local.RouteSummaryTuple
import com.example.data.model.ActivityType
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.domain.CalendarDateHelper
import com.example.ui.TrackingUiState
import com.example.ui.theme.ActivityCycleAmber
import com.example.ui.theme.ActivityOtherGrey
import com.example.ui.theme.ActivityRunBlue
import com.example.ui.theme.ActivityWalkGreen
import com.example.ui.theme.FigmaDividerColor
import com.example.ui.theme.FigmaMintContainer
import com.example.ui.theme.FigmaPrimaryGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val ACTIVITY_BAR_FRACTIONS = floatArrayOf(0.22f, 0.34f, 0.50f, 0.66f, 0.84f, 1.0f)

private data class ActivityStatsAggregate(
    val dayGroups: List<Pair<Long, List<RouteSummaryTuple>>> = emptyList(),
    val totalMeters: Long = 0L,
    val totalSeconds: Long = 0L,
    val walkSeconds: Long = 0L,
    val runSeconds: Long = 0L,
    val bikeSeconds: Long = 0L,
    val transitSeconds: Long = 0L,
    val carSeconds: Long = 0L,
    val estimatedCalories: Int = 0,
    val vsAveragePercent: Int = 0
)

private fun computeActivityStats(
    routes: List<RouteSummaryTuple>,
    selectedPeriod: Int,
    startOfToday: Long,
    includeLive: Boolean,
    showLiveInHistory: Boolean,
    trackingState: TrackingUiState
): ActivityStatsAggregate {
    val filteredRoutes = when (selectedPeriod) {
        0 -> routes.filter { it.startTime >= startOfToday }
        1 -> routes.filter { it.startTime >= CalendarDateHelper.startOfDaysAgoMillis(7) }
        2 -> routes.filter { it.startTime >= CalendarDateHelper.startOfDaysAgoMillis(30) }
        else -> routes
    }

    val liveMeters = if (includeLive) trackingState.distanceMeters.toLong() else 0L
    val liveSeconds = if (includeLive) trackingState.elapsedSeconds else 0L

    var sumMeters = liveMeters
    var sumSeconds = liveSeconds
    var walkSec = if (includeLive && trackingState.activityType == ActivityType.WALK) liveSeconds else 0L
    var runSec = if (includeLive && trackingState.activityType == ActivityType.RUN) liveSeconds else 0L
    var bikeSec = if (includeLive && trackingState.activityType == ActivityType.BIKE) liveSeconds else 0L
    var transitSec = if (includeLive && trackingState.activityType == ActivityType.TRANSIT) liveSeconds else 0L
    var carSec = if (includeLive && trackingState.activityType == ActivityType.CAR) liveSeconds else 0L
    var kcal = 0

    for (r in filteredRoutes) {
        if (r.activityType == ActivityType.STATIONARY) continue
        sumMeters += r.distanceMeters.toLong()
        sumSeconds += r.durationSeconds
        val km = r.distanceMeters / 1000.0
        when (r.activityType) {
            ActivityType.WALK -> {
                walkSec += r.durationSeconds
                kcal += (km * 56.0).roundToInt()
            }
            ActivityType.RUN -> {
                runSec += r.durationSeconds
                kcal += (km * 72.0).roundToInt()
            }
            ActivityType.BIKE -> {
                bikeSec += r.durationSeconds
                kcal += (km * 34.0).roundToInt()
            }
            ActivityType.TRANSIT -> {
                transitSec += r.durationSeconds
                kcal += (km * 18.0).roundToInt()
            }
            ActivityType.CAR -> {
                carSec += r.durationSeconds
                kcal += (km * 10.0).roundToInt()
            }
            ActivityType.STATIONARY -> Unit
        }
    }

    val liveKm = liveMeters / 1000.0
    kcal += when (trackingState.activityType) {
        ActivityType.WALK -> (liveKm * 56.0).roundToInt()
        ActivityType.RUN -> (liveKm * 72.0).roundToInt()
        ActivityType.BIKE -> (liveKm * 34.0).roundToInt()
        ActivityType.TRANSIT -> (liveKm * 18.0).roundToInt()
        ActivityType.CAR -> (liveKm * 10.0).roundToInt()
        ActivityType.STATIONARY -> 0
    }

    val vsAvg = if (routes.isEmpty() || sumMeters <= 0L) {
        0
    } else {
        val avgMetersPerRoute = routes.map { it.distanceMeters }.average().coerceAtLeast(1.0)
        val deltaPct = (((sumMeters - avgMetersPerRoute) / avgMetersPerRoute) * 100.0).roundToInt()
        deltaPct.coerceIn(0, 99)
    }

    val grouped = filteredRoutes
        .groupBy { CalendarDateHelper.startOfCalendarDayMillis(it.startTime) }
        .mapValues { (_, list) -> list.sortedBy { it.startTime } }
        .toMutableMap()
    if (showLiveInHistory && !grouped.containsKey(startOfToday)) {
        grouped[startOfToday] = emptyList()
    }
    val dayGroups = grouped.entries
        .sortedByDescending { it.key }
        .map { it.key to it.value }

    return ActivityStatsAggregate(
        dayGroups = dayGroups,
        totalMeters = sumMeters,
        totalSeconds = sumSeconds,
        walkSeconds = walkSec,
        runSeconds = runSec,
        bikeSeconds = bikeSec,
        transitSeconds = transitSec,
        carSeconds = carSec,
        estimatedCalories = kcal,
        vsAveragePercent = vsAvg
    )
}

@Composable
fun ActivityScreen(
    routes: List<RouteEntity>,
    trackingState: TrackingUiState,
    language: AppLanguage,
    useMetricUnits: Boolean,
    onSelectRoute: (RouteEntity) -> Unit,
    onNavigateToTracker: () -> Unit
) {
    val routeSummaries = remember(routes) { routes.map { it.toSummaryTuple() } }
    val routesById = remember(routes) { routes.associateBy { it.id } }
    ActivitySummaryScreen(
        routeSummaries = routeSummaries,
        trackingState = trackingState,
        language = language,
        useMetricUnits = useMetricUnits,
        onSelectRouteId = { id -> routesById[id]?.let(onSelectRoute) },
        onNavigateToTracker = onNavigateToTracker
    )
}

@Composable
fun ActivitySummaryScreen(
    routeSummaries: List<RouteSummaryTuple>,
    trackingState: TrackingUiState,
    language: AppLanguage,
    useMetricUnits: Boolean,
    onSelectRouteId: (Long) -> Unit,
    onNavigateToTracker: () -> Unit
) {
    // 0 = Today, 1 = 7 days, 2 = 30 days, 3 = All
    var selectedPeriod by remember { mutableIntStateOf(0) }

    val startOfToday = remember {
        CalendarDateHelper.startOfDaysAgoMillis(0)
    }

    val currentLocale = Locale.getDefault()
    val timeFormatter = remember(currentLocale) {
        SimpleDateFormat("HH:mm", currentLocale)
    }

    val includeLive = selectedPeriod == 0 || selectedPeriod == 3
    val showLiveInHistory = includeLive &&
        trackingState.isTimelineActive &&
        (trackingState.distanceMeters > 0 || trackingState.elapsedSeconds >= 5L)

    val stats by produceState(
        initialValue = if (routeSummaries.size <= 30) {
            computeActivityStats(
                routes = routeSummaries,
                selectedPeriod = selectedPeriod,
                startOfToday = startOfToday,
                includeLive = includeLive,
                showLiveInHistory = showLiveInHistory,
                trackingState = trackingState
            )
        } else {
            ActivityStatsAggregate()
        },
        routeSummaries,
        selectedPeriod,
        startOfToday,
        includeLive,
        showLiveInHistory,
        trackingState.distanceMeters,
        trackingState.elapsedSeconds,
        trackingState.activityType
    ) {
        value = if (routeSummaries.size <= 30) {
            computeActivityStats(
                routes = routeSummaries,
                selectedPeriod = selectedPeriod,
                startOfToday = startOfToday,
                includeLive = includeLive,
                showLiveInHistory = showLiveInHistory,
                trackingState = trackingState
            )
        } else {
            withContext(Dispatchers.Default) {
                computeActivityStats(
                    routes = routeSummaries,
                    selectedPeriod = selectedPeriod,
                    startOfToday = startOfToday,
                    includeLive = includeLive,
                    showLiveInHistory = showLiveInHistory,
                    trackingState = trackingState
                )
            }
        }
    }

    val dayGroups = stats.dayGroups
    val totalMeters = stats.totalMeters
    val totalSeconds = stats.totalSeconds
    val estimatedCalories = stats.estimatedCalories
    val walkSeconds = stats.walkSeconds
    val runSeconds = stats.runSeconds
    val bikeSeconds = stats.bikeSeconds
    val transitSeconds = stats.transitSeconds
    val carSeconds = stats.carSeconds
    val vsAveragePercent = stats.vsAveragePercent

    val breakdownTotalSec = (walkSeconds + runSeconds + bikeSeconds + transitSeconds + carSeconds).coerceAtLeast(1L)
    val hasAnyBreakdown = (walkSeconds + runSeconds + bikeSeconds + transitSeconds + carSeconds) > 0L

    val totalHrs = totalSeconds / 3600
    val totalMins = (totalSeconds % 3600) / 60
    val totalTimeLabel = if (totalHrs > 0) "${totalHrs}h ${totalMins}m" else "${totalMins}m"

    val totalDistStr = if (useMetricUnits) {
        String.format(Locale.US, "%.1f km", totalMeters / 1000f)
    } else {
        String.format(Locale.US, "%.1f mi", totalMeters / 1609.34f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .testTag("activity_screen")
    ) {
        // 1. TOP HEADER BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onNavigateToTracker, modifier = Modifier.testTag("activity_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Map",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = AppStrings.navActivity(language),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = { selectedPeriod = (selectedPeriod + 1) % 4 },
                modifier = Modifier.testTag("activity_calendar_button")
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarToday,
                    contentDescription = "Change Period",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // 2. PERIOD PILL BAR
        PeriodFilterBar(
            selectedIndex = selectedPeriod,
            language = language,
            onSelect = { selectedPeriod = it },
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 3. PASTEL GREEN 3-COLUMN SUMMARY CARD
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(vertical = 16.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActivitySummaryCol(
                    icon = Icons.Default.DirectionsWalk,
                    value = totalDistStr,
                    label = AppStrings.labelTotalDistance(language),
                    iconCircleBg = Color(0xFFD5EBD7),
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight(0.7f).background(FigmaDividerColor))
                ActivitySummaryCol(
                    icon = Icons.Outlined.AccessTime,
                    value = totalTimeLabel,
                    label = AppStrings.labelTotalTime(language),
                    iconCircleBg = Color.Transparent,
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight(0.7f).background(FigmaDividerColor))
                ActivitySummaryCol(
                    icon = Icons.Default.LocalFireDepartment,
                    value = "$estimatedCalories kcal",
                    label = AppStrings.labelCalories(language),
                    iconCircleBg = Color.Transparent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 4. ACTIVITY BREAKDOWN CARD (Donut + Legend)
        Text(
            text = AppStrings.activityBreakdownTitle(language),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Donut Chart
                Box(
                    modifier = Modifier.size(134.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val walkFrac = walkSeconds.toFloat() / breakdownTotalSec
                    val runFrac = runSeconds.toFloat() / breakdownTotalSec
                    val bikeFrac = bikeSeconds.toFloat() / breakdownTotalSec
                    val otherFrac = (transitSeconds + carSeconds).toFloat() / breakdownTotalSec

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 22.dp.toPx()
                        val pad = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        val arcTopLeft = Offset(pad, pad)

                        if (!hasAnyBreakdown) {
                            drawArc(
                                color = ActivityOtherGrey.copy(alpha = 0.35f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx)
                            )
                        } else {
                            val slices = listOf(
                                ActivityWalkGreen to walkFrac,
                                ActivityRunBlue to runFrac,
                                ActivityCycleAmber to bikeFrac,
                                ActivityOtherGrey to otherFrac
                            ).filter { it.second > 0.005f }

                            var startAngle = -90f
                            val gapDeg = if (slices.size > 1) 4f else 0f
                            slices.forEach { (color, frac) ->
                                val sweep = (frac * 360f - gapDeg).coerceAtLeast(2f)
                                drawArc(
                                    color = color,
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                                )
                                startAngle += frac * 360f
                            }
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = totalTimeLabel,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = AppStrings.labelTotalTime(language),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 4-Row Legend
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val items = listOf(
                        Triple(ActivityWalkGreen, AppStrings.labelWalking(language), walkSeconds),
                        Triple(ActivityRunBlue, AppStrings.labelRunning(language), runSeconds),
                        Triple(ActivityCycleAmber, AppStrings.labelBike(language), bikeSeconds),
                        Triple(ActivityOtherGrey, AppStrings.labelCar(language), transitSeconds + carSeconds)
                    )
                    items.forEach { (dotColor, name, sec) ->
                        val mins = (sec / 60).toInt()
                        val pct = if (hasAnyBreakdown) ((sec.toFloat() / breakdownTotalSec) * 100f).roundToInt() else 0
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = name,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "$mins min",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$pct%",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(34.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 5. ACTIVITY HISTORY (Grouped by local calendar date, full history, chronological inside day)
        Text(
            text = AppStrings.activityHistoryTitle(language),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .testTag("activity_history_title")
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (dayGroups.isEmpty()) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("activity_history_empty")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(FigmaMintContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.DirectionsRun, contentDescription = null, tint = FigmaPrimaryGreen)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(AppStrings.noSavedRoutes(language), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            AppStrings.noSavedRoutesDesc(language),
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("activity_history_list"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                dayGroups.forEach { (dayStartMs, dayRoutes) ->
                    val dayTitle = CalendarDateHelper.formatDayGroupTitle(dayStartMs, language)
                    val isTodayGroup = dayStartMs == startOfToday

                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activity_history_day_card_$dayStartMs")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Day Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(FigmaMintContainer.copy(alpha = 0.65f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        tint = FigmaPrimaryGreen,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = dayTitle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            // Table-like Column Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = AppStrings.historyColActivity(language),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = AppStrings.historyColTime(language),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(86.dp)
                                )
                                Text(
                                    text = AppStrings.historyColDuration(language),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            )

                            dayRoutes.forEachIndexed { idx, route ->
                                val startStr = timeFormatter.format(Date(route.startTime))
                                val endStr = timeFormatter.format(Date(route.endTime))
                                val mins = (route.durationSeconds / 60).toInt().coerceAtLeast(1)
                                val secondaryDesc = if (route.activityType == ActivityType.STATIONARY || route.distanceMeters <= 0) {
                                    AppStrings.labelWaitingStopDesc(language)
                                } else {
                                    AppStrings.distanceShort(language, route.distanceMeters, useMetricUnits)
                                }

                                ActivityHistoryEntryRow(
                                    activityType = route.activityType,
                                    title = localizedActivityName(route.activityType, language),
                                    secondaryText = secondaryDesc,
                                    timeRange = "$startStr–$endStr",
                                    durationLabel = AppStrings.minutesShort(language, mins),
                                    rowModifier = Modifier.testTag("activity_history_item_${route.id}"),
                                    onClick = { onSelectRouteId(route.id) }
                                )

                                if (idx < dayRoutes.lastIndex || (isTodayGroup && showLiveInHistory)) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                    )
                                }
                            }

                            if (isTodayGroup && showLiveInHistory) {
                                val liveMins = (trackingState.elapsedSeconds / 60).toInt().coerceAtLeast(1)
                                val liveStartStr = timeFormatter.format(
                                    Date(System.currentTimeMillis() - trackingState.elapsedSeconds * 1000L)
                                )
                                val liveNowStr = timeFormatter.format(Date())
                                val liveDistStr = AppStrings.distanceShort(language, trackingState.distanceMeters, useMetricUnits)

                                ActivityHistoryEntryRow(
                                    activityType = trackingState.activityType,
                                    title = localizedActivityName(trackingState.activityType, language),
                                    secondaryText = liveDistStr,
                                    timeRange = "$liveStartStr–$liveNowStr",
                                    durationLabel = AppStrings.minutesShort(language, liveMins),
                                    rowModifier = Modifier.testTag("activity_history_live_item"),
                                    onClick = onNavigateToTracker
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 6. BOTTOM INSIGHT CARD WITH ASCENDING GREEN BARS
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable { onNavigateToTracker() }
                .testTag("activity_insight_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFD5EBD7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Eco,
                            contentDescription = null,
                            tint = FigmaPrimaryGreen,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    val pctText = if (language == AppLanguage.RUSSIAN) {
                        buildAnnotatedString {
                            append("Ваша активность сегодня на\n")
                            withStyle(SpanStyle(color = FigmaPrimaryGreen, fontWeight = FontWeight.Bold, fontSize = 16.sp)) {
                                append("$vsAveragePercent% выше\n")
                            }
                            append("среднего уровня!")
                        }
                    } else {
                        buildAnnotatedString {
                            append("Your activity today is\n")
                            withStyle(SpanStyle(color = FigmaPrimaryGreen, fontWeight = FontWeight.Bold, fontSize = 16.sp)) {
                                append("$vsAveragePercent% higher\n")
                            }
                            append("than your average!")
                        }
                    }
                    Text(
                        text = pctText,
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Ascending bar chart motif matching Figma
                Canvas(
                    modifier = Modifier
                        .width(96.dp)
                        .height(48.dp)
                ) {
                    val gap = 4.dp.toPx()
                    val barCount = ACTIVITY_BAR_FRACTIONS.size
                    val barW = (size.width - gap * (barCount - 1)) / barCount
                    for (idx in ACTIVITY_BAR_FRACTIONS.indices) {
                        val frac = ACTIVITY_BAR_FRACTIONS[idx]
                        val barH = size.height * frac
                        val alpha = 0.25f + (idx / (barCount - 1f)) * 0.45f
                        drawRoundRect(
                            color = ActivityWalkGreen.copy(alpha = alpha),
                            topLeft = Offset(idx * (barW + gap), size.height - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivitySummaryCol(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    iconCircleBg: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(iconCircleBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = FigmaPrimaryGreen,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ActivityHistoryEntryRow(
    activityType: ActivityType,
    title: String,
    secondaryText: String,
    timeRange: String,
    durationLabel: String,
    rowModifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val badgeBg = when (activityType) {
        ActivityType.WALK -> ActivityWalkGreen.copy(alpha = 0.14f)
        ActivityType.RUN -> ActivityRunBlue.copy(alpha = 0.14f)
        ActivityType.BIKE -> ActivityCycleAmber.copy(alpha = 0.16f)
        ActivityType.TRANSIT -> Color(0xFF00838F).copy(alpha = 0.14f)
        ActivityType.CAR -> ActivityOtherGrey.copy(alpha = 0.16f)
        ActivityType.STATIONARY -> Color(0xFF8D6E63).copy(alpha = 0.14f)
    }
    val badgeTint = when (activityType) {
        ActivityType.WALK -> ActivityWalkGreen
        ActivityType.RUN -> ActivityRunBlue
        ActivityType.BIKE -> Color(0xFFD97706)
        ActivityType.TRANSIT -> Color(0xFF00838F)
        ActivityType.CAR -> Color(0xFF546E7A)
        ActivityType.STATIONARY -> Color(0xFF6D4C41)
    }

    Row(
        modifier = rowModifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Activity Icon + Name + Distance/Detail
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = activityIcon(activityType),
                    contentDescription = title,
                    tint = badgeTint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.padding(end = 6.dp)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = secondaryText,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        // Time Interval
        Text(
            text = timeRange,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(86.dp),
            maxLines = 1
        )

        // Duration Pill + Chevron
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (activityType == ActivityType.STATIONARY) Color(0xFFEFEBE9) else FigmaMintContainer
            ) {
                Text(
                    text = durationLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (activityType == ActivityType.STATIONARY) Color(0xFF5D4037) else FigmaPrimaryGreen,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
