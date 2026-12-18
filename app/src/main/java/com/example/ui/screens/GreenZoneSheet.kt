package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Nature
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.Water
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CityAirBaseline
import com.example.data.model.DataReliability
import com.example.data.model.GreenZone
import com.example.data.model.GreenZoneType
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.ui.theme.FigmaDividerColor
import com.example.ui.theme.FigmaMintContainer
import com.example.ui.theme.FigmaPrimaryGreen
import com.example.ui.theme.FigmaSubtleCard
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GreenZoneInfoSheet(
    zone: GreenZone,
    cityBaseline: CityAirBaseline?,
    language: AppLanguage,
    useMetricUnits: Boolean,
    onBuildRoute: (GreenZone) -> Unit,
    onOpenAirDetails: (GreenZone) -> Unit,
    onDismiss: () -> Unit
) {
    val isRu = language == AppLanguage.RUSSIAN
    val air = zone.airMetrics
    val urban = zone.urbanFactors

    BackHandler { onDismiss() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("green_zone_info_sheet")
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
                    .padding(bottom = 32.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(FigmaMintContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Nature,
                                contentDescription = null,
                                tint = FigmaPrimaryGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = zone.name,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("green_zone_sheet_title")
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = greenZoneTypeLabel(zone.type, isRu),
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = FigmaMintContainer
                    ) {
                        Text(
                            text = "Eco ${zone.ecoScore}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = FigmaPrimaryGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_green_zone_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isRu) "Закрыть" else "Close"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Comparison vs City Average Card
                val absAdvantage = abs(air.deltaVsCityCompositePercent)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, FigmaPrimaryGreen.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("green_zone_city_comparison_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.TrendingDown,
                                contentDescription = null,
                                tint = FigmaPrimaryGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (isRu) {
                                    String.format(Locale.US, "Загрязнение ниже среднего по городу на %.1f%%", absAdvantage)
                                } else {
                                    String.format(Locale.US, "Pollution %.1f%% below city average", absAdvantage)
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = FigmaPrimaryGreen
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = FigmaSubtleCard,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = if (isRu) "В этой зоне" else "In this zone",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = air.pm25?.let {
                                            String.format(Locale.US, "%.1f µg/m³", it)
                                        } ?: AppStrings.noData(language),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = FigmaPrimaryGreen
                                    )
                                    Text(
                                        text = air.europeanAqi?.let { "EAQI $it" } ?: "PM2.5",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF6F7F6),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = if (isRu) "Среднее по городу" else "City average",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = cityBaseline?.cityMeanPm25?.let {
                                            String.format(Locale.US, "%.1f µg/m³", it)
                                        } ?: AppStrings.noData(language),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = cityBaseline?.cityMeanAqi?.let { "EAQI $it" } ?: "PM2.5",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Key Pollutant Strip (never fakes 0 for nulls)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Eco,
                                contentDescription = null,
                                tint = FigmaPrimaryGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isRu) "Показатели качества воздуха" else "Air quality readings",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GreenZoneMetricCell(
                                label = "PM2.5",
                                value = air.pm25?.let { String.format(Locale.US, "%.1f", it) } ?: AppStrings.noData(language),
                                unit = if (air.pm25 != null) "µg/m³" else "",
                                modifier = Modifier.weight(1f)
                            )
                            GreenZoneMetricCell(
                                label = "PM10",
                                value = air.pm10?.let { String.format(Locale.US, "%.1f", it) } ?: AppStrings.noData(language),
                                unit = if (air.pm10 != null) "µg/m³" else "",
                                modifier = Modifier.weight(1f)
                            )
                            GreenZoneMetricCell(
                                label = "NO₂",
                                value = air.no2?.let { String.format(Locale.US, "%.1f", it) } ?: AppStrings.noData(language),
                                unit = if (air.no2 != null) "µg/m³" else "",
                                modifier = Modifier.weight(1f)
                            )
                            GreenZoneMetricCell(
                                label = "EAQI",
                                value = air.europeanAqi?.toString() ?: AppStrings.noData(language),
                                unit = if (air.europeanAqi != null) AppStrings.aqiShortStatus(language, air.europeanAqi) else "",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Urban Factors & Data Reliability Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = reliabilityColor(air.reliability),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = reliabilityLabel(air.reliability, isRu),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = reliabilityColor(air.reliability)
                                )
                            }
                            if (urban.isWaterfront) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Water,
                                        contentDescription = null,
                                        tint = Color(0xFF1976D2),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isRu) "У воды" else "Waterfront",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF1976D2)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = FigmaDividerColor.copy(alpha = 0.7f))
                        Spacer(modifier = Modifier.height(8.dp))

                        val distRoadFormatted = AppStrings.distanceShort(language, urban.minDistanceToMajorRoadMeters.toInt(), useMetricUnits)
                        val areaText = String.format(Locale.US, "%.1f га", urban.areaHectares)
                        Text(
                            text = if (isRu) {
                                "Площадь: $areaText • От магистрали: $distRoadFormatted"
                            } else {
                                "Area: $areaText • From major road: $distRoadFormatted"
                            },
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (urban.explanationSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = urban.explanationSummary,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            val freshnessText = buildString {
                                append(air.sourceDescription)
                                if (air.measurementTimestamp.isNotBlank()) {
                                    append(" • ")
                                    append(air.measurementTimestamp)
                                }
                            }
                            Text(
                                text = freshnessText,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Primary Actions
                Button(
                    onClick = { onBuildRoute(zone) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FigmaPrimaryGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("build_route_to_green_zone_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DirectionsWalk,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = AppStrings.buildEcoRouteToZoneAction(language),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = { onOpenAirDetails(zone) },
                    border = BorderStroke(1.dp, FigmaPrimaryGreen.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("green_zone_air_details_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = FigmaPrimaryGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = AppStrings.morePollutionInfoAction(language),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FigmaPrimaryGreen
                    )
                }
            }
        }
    }
}

@Composable
private fun GreenZoneMetricCell(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = FigmaSubtleCard,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (unit.isNotBlank()) {
                Text(
                    text = unit,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun greenZoneTypeLabel(type: GreenZoneType, isRu: Boolean): String = when (type) {
    GreenZoneType.PARK -> if (isRu) "Городской парк" else "Urban park"
    GreenZoneType.SQUARE_GARDEN -> if (isRu) "Сквер или общественный сад" else "Square or public garden"
    GreenZoneType.URBAN_FOREST -> if (isRu) "Лесопарковая зона" else "Urban forest"
    GreenZoneType.WATERFRONT_EMBANKMENT -> if (isRu) "Зелёная зона у водоёма" else "Waterfront green zone"
    GreenZoneType.MIXED_GREEN_AREA -> if (isRu) "Благоприятная зелёная территория" else "Urban green territory"
}

private fun reliabilityLabel(reliability: DataReliability, isRu: Boolean): String = when (reliability) {
    DataReliability.CONFIRMED_MEASURED -> if (isRu) "Подтверждено датчиками и CAMS" else "Verified by sensors & CAMS"
    DataReliability.MODELLED_ONLY -> if (isRu) "Расчёт по данным Open-Meteo CAMS" else "Modelled from Open-Meteo CAMS"
    DataReliability.STALE_OR_OFFLINE -> if (isRu) "Офлайн-кэш / устаревшие данные" else "Offline cache / stale data"
    DataReliability.INSUFFICIENT_DATA -> if (isRu) "Недостаточно данных" else "Insufficient data"
}

private fun reliabilityColor(reliability: DataReliability): Color = when (reliability) {
    DataReliability.CONFIRMED_MEASURED -> Color(0xFF2E7D32)
    DataReliability.MODELLED_ONLY -> Color(0xFF388E3C)
    DataReliability.STALE_OR_OFFLINE -> Color(0xFFE65100)
    DataReliability.INSUFFICIENT_DATA -> Color(0xFFC62828)
}
