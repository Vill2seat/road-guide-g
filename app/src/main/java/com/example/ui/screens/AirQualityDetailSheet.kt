package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AirQualityData
import com.example.data.model.AirQualityUiState
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.domain.PollutantGuide
import com.example.domain.PollutantKnowledgeBase
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.ExposureHigh
import com.example.ui.theme.ExposureLow
import com.example.ui.theme.ExposureModerate
import com.example.ui.theme.FigmaMintContainer
import com.example.ui.theme.FigmaPrimaryGreen
import java.util.Locale

internal fun aqiLevelColor(aqi: Int?): Color = when {
    aqi == null -> Color(0xFF78909C)
    aqi <= 25 -> Color(0xFF2E7D32)
    aqi <= 50 -> Color(0xFF66BB6A)
    aqi <= 75 -> Color(0xFFF9A825)
    else -> Color(0xFFD32F2F)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AirQualityDetailSheet(
    airQualityState: AirQualityUiState,
    language: AppLanguage,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    cityAverageComparisonNote: String? = null
) {
    var selectedGuide by remember { mutableStateOf<Pair<PollutantGuide, String>?>(null) }

    BackHandler {
        if (selectedGuide != null) {
            selectedGuide = null
        } else {
            onDismiss()
        }
    }

    var contentVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { contentVisible = true }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("air_quality_detail_sheet")
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 36.dp)
            ) {
                // Top Bar (matching Weather/Wind/Rain/Sun sheets)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(FigmaMintContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Eco,
                                contentDescription = null,
                                tint = FigmaPrimaryGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = AppStrings.airQualityTitle(language),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Open-Meteo CAMS • Sensor.Community",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row {
                        IconButton(onClick = onRefresh, modifier = Modifier.testTag("refresh_air_detail_button")) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = FigmaPrimaryGreen)
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_air_detail_button")) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                }

                if (!cityAverageComparisonNote.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = FigmaMintContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("air_detail_city_comparison_banner")
                    ) {
                        Text(
                            text = cityAverageComparisonNote,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = FigmaPrimaryGreen,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                AnimatedVisibility(
                    visible = contentVisible,
                    enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 12 }
                ) {
                    Column {
                        when (airQualityState) {
                            is AirQualityUiState.Loading -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = FigmaPrimaryGreen)
                                }
                            }

                            is AirQualityUiState.Error -> {
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFDE8E8)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("air_quality_error_card")
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = AppStrings.dataOffline(language),
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFBF3636)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = airQualityState.message,
                                            fontSize = 12.5.sp,
                                            color = Color(0xFFBF3636)
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = onRefresh,
                                            colors = ButtonDefaults.buttonColors(containerColor = FigmaPrimaryGreen)
                                        ) {
                                            Text(AppStrings.retryConnection(language))
                                        }
                                    }
                                }
                            }

                            is AirQualityUiState.Success -> {
                                val air = airQualityState.data
                                val eaqiColor = aqiLevelColor(air.europeanAqi)

                                // 1. Provenance, Location, Distance & Freshness Card
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("air_provenance_card")
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFFF1F5F3)
                                            ) {
                                                Text(
                                                    text = AppStrings.dataOriginModelled(language),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (air.isStale) Color(0xFFFFF3E0) else Color(0xFFE8F5E9)
                                            ) {
                                                Text(
                                                    text = if (air.isStale) AppStrings.dataStaleLabel(language)
                                                    else AppStrings.dataFreshLabel(language),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (air.isStale) Color(0xFFE65100) else Color(0xFF2E7D32),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        val coordsStr = String.format(
                                            Locale.US,
                                            "%.4f, %.4f",
                                            air.queriedLat,
                                            air.queriedLon
                                        )
                                        val distStr = air.distanceToSourceKm?.let {
                                            " • ${AppStrings.distanceFromPointKm(language, it)}"
                                        } ?: ""
                                        Text(
                                            text = "$coordsStr$distStr",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )

                                        val timeDetails = buildString {
                                            if (air.timestampFormatted.isNotBlank()) append(air.timestampFormatted)
                                            if (air.timezoneLabel.isNotBlank()) append(" • ${air.timezoneLabel}")
                                        }
                                        if (timeDetails.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.Schedule,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = timeDetails,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // 2. Dual AQI Summary (uniform white surface cards + colored level indicator)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = AppStrings.europeanAqi(language),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(eaqiColor)
                                                )
                                                Spacer(modifier = Modifier.width(7.dp))
                                                Text(
                                                    text = air.europeanAqi?.toString() ?: AppStrings.noData(language),
                                                    fontSize = 24.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            Text(
                                                text = AppStrings.aqiShortStatus(language, air.europeanAqi),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = eaqiColor
                                            )
                                        }
                                    }

                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = AppStrings.usAqi(language),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = air.usAqi?.toString() ?: AppStrings.noData(language),
                                                fontSize = 24.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = AppStrings.usAqiShortStatus(language, air.usAqi),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // 3. Plain-language explanation card
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = FigmaPrimaryGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = AppStrings.aqiPlainExplanation(language, air.europeanAqi),
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = AppStrings.tapPollutantHint(language),
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // 4. Nearby Physical Ground Station (Sensor.Community) - Strictly separated from CAMS model
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("air_station_card")
                                ) {
                                    val st = air.nearbyStation
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.Sensors,
                                                    contentDescription = null,
                                                    tint = FigmaPrimaryGreen,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = AppStrings.nearestStationTitle(language),
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            if (st != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = Color(0xFFE8F5E9)
                                                ) {
                                                    Text(
                                                        text = AppStrings.dataOriginMeasured(language),
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF2E7D32),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(6.dp))

                                        if (st == null) {
                                            Text(
                                                text = AppStrings.noNearbyStationLabel(language),
                                                fontSize = 12.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            Text(
                                                text = "${st.sensorName} #${st.stationId} • ${AppStrings.distanceFromPointKm(language, st.distanceKm)} • ${st.timestampFormatted}",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Text(
                                                    text = "PM2.5: ${st.pm25?.let { "$it µg/m³" } ?: AppStrings.noData(language)}",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "PM10: ${st.pm10?.let { "$it µg/m³" } ?: AppStrings.noData(language)}",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // 5. Pollutant Cards (tap for plain-language health details)
                                Text(
                                    text = AppStrings.livePollutants(language),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                PollutantInteractiveCard(
                                    guide = PollutantKnowledgeBase.getGuide("PM2.5", language),
                                    measuredText = air.pm25?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                                    progress = air.pm25?.let { (it / 45f).coerceIn(0f, 1f) } ?: 0f,
                                    accentColor = if (air.pm25 == null) Color(0xFF78909C) else if (air.pm25 <= 15f) ExposureLow else ExposureModerate,
                                    onClick = { guide, valTxt -> selectedGuide = guide to valTxt }
                                )

                                PollutantInteractiveCard(
                                    guide = PollutantKnowledgeBase.getGuide("PM10", language),
                                    measuredText = air.pm10?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                                    progress = air.pm10?.let { (it / 90f).coerceIn(0f, 1f) } ?: 0f,
                                    accentColor = if (air.pm10 == null) Color(0xFF78909C) else if (air.pm10 <= 45f) ExposureLow else ExposureModerate,
                                    onClick = { guide, valTxt -> selectedGuide = guide to valTxt }
                                )

                                PollutantInteractiveCard(
                                    guide = PollutantKnowledgeBase.getGuide("NO2", language),
                                    measuredText = air.no2?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                                    progress = air.no2?.let { (it / 80f).coerceIn(0f, 1f) } ?: 0f,
                                    accentColor = if (air.no2 == null) Color(0xFF78909C) else if (air.no2 <= 40f) ExposureLow else ExposureHigh,
                                    onClick = { guide, valTxt -> selectedGuide = guide to valTxt }
                                )

                                PollutantInteractiveCard(
                                    guide = PollutantKnowledgeBase.getGuide("O3", language),
                                    measuredText = air.o3?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                                    progress = air.o3?.let { (it / 120f).coerceIn(0f, 1f) } ?: 0f,
                                    accentColor = if (air.o3 == null) Color(0xFF78909C) else if (air.o3 <= 70f) ExposureLow else ExposureModerate,
                                    onClick = { guide, valTxt -> selectedGuide = guide to valTxt }
                                )

                                PollutantInteractiveCard(
                                    guide = PollutantKnowledgeBase.getGuide("SO2", language),
                                    measuredText = air.so2?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                                    progress = air.so2?.let { (it / 50f).coerceIn(0f, 1f) } ?: 0f,
                                    accentColor = if (air.so2 == null) Color(0xFF78909C) else if (air.so2 <= 20f) ExposureLow else ExposureModerate,
                                    onClick = { guide, valTxt -> selectedGuide = guide to valTxt }
                                )

                                PollutantInteractiveCard(
                                    guide = PollutantKnowledgeBase.getGuide("CO", language),
                                    measuredText = air.co?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                                    progress = air.co?.let { (it / 2000f).coerceIn(0f, 1f) } ?: 0f,
                                    accentColor = if (air.co == null) Color(0xFF78909C) else if (air.co <= 1000f) ExposureLow else ExposureModerate,
                                    onClick = { guide, valTxt -> selectedGuide = guide to valTxt }
                                )

                                // 6. Explicit Hourly CAMS Forecast Section (separated from current readings)
                                if (air.hourlyForecast.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = AppStrings.camsHourlyForecastTitle(language),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFF1F5F3)
                                        ) {
                                            Text(
                                                text = AppStrings.dataOriginForecast(language),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.testTag("air_hourly_forecast_row")
                                    ) {
                                        items(air.hourlyForecast) { pt ->
                                            val dotCol = aqiLevelColor(pt.europeanAqi)
                                            Card(
                                                shape = RoundedCornerShape(14.dp),
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Text(
                                                        text = pt.timeLabel,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = pt.europeanAqi?.let { "AQI $it" } ?: "—",
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = dotCol
                                                    )
                                                    Text(
                                                        text = pt.pm25?.let { "PM2.5 $it" } ?: "",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
            }
        }
    }

    // POPUP WINDOW: Description + Health Harm + Protection Advice
    selectedGuide?.let { (guide, currentVal) ->
        PollutantHealthHarmDialog(
            guide = guide,
            measuredValue = currentVal,
            language = language,
            onDismiss = { selectedGuide = null }
        )
    }
}

@Composable
fun PollutantInteractiveCard(
    guide: PollutantGuide,
    measuredText: String,
    progress: Float,
    accentColor: Color,
    onClick: (PollutantGuide, String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick(guide, measuredText) }
            .testTag("pollutant_card_${guide.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = guide.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = guide.shortDescription,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = measuredText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor
                        )
                        Text(
                            text = "WHO ${guide.whoLimit}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = accentColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@Composable
fun PollutantHealthHarmDialog(
    guide: PollutantGuide,
    measuredValue: String,
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = FigmaMintContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = guide.symbol,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = FigmaPrimaryGreen
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = guide.name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$measuredValue • WHO ${guide.whoLimit}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FigmaPrimaryGreen
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Description & Sources
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = FigmaPrimaryGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = AppStrings.whatIsItLabel(language),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = FigmaPrimaryGreen
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = guide.whatItIs,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // 2. Health Harm
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFEFEA),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = BrandOrange,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = AppStrings.healthHarmLabel(language),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB53D0D)
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = guide.healthHarm,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = Color(0xFF5A210A)
                        )
                    }
                }

                // 3. Protection Tip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FigmaMintContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.HealthAndSafety,
                                contentDescription = null,
                                tint = FigmaPrimaryGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = AppStrings.protectionTipLabel(language),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = FigmaPrimaryGreen
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = guide.protectionTip,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = Color(0xFF0F3B27)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = FigmaPrimaryGreen),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = if (language == AppLanguage.RUSSIAN) "Понятно" else "Got it",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        modifier = Modifier.testTag("pollutant_health_harm_dialog")
    )
}
