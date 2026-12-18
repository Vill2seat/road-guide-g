package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.WeatherData
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.domain.SolarCalculator
import com.example.ui.theme.ExposureHigh
import com.example.ui.theme.ExposureLow
import com.example.ui.theme.ExposureModerate
import com.example.ui.theme.FigmaDividerColor
import com.example.ui.theme.FigmaMintContainer
import com.example.ui.theme.FigmaPrimaryGreen
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

// ==================== SHARED MODAL CONTAINER ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BaseMetricDetailSheet(
    title: String,
    subtitle: String,
    sheetTag: String,
    closeTag: String,
    iconContent: @Composable () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    BackHandler { onDismiss() }

    var contentVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { contentVisible = true }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag(sheetTag)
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
                            iconContent()
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = title,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = subtitle,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = FigmaPrimaryGreen)
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag(closeTag)) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                AnimatedVisibility(
                    visible = contentVisible,
                    enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 12 }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
private fun UnavailableMetricCard(
    language: AppLanguage,
    weatherError: String? = null,
    onRefresh: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("weather_unavailable_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4ED)),
        border = BorderStroke(1.dp, Color(0xFFFFD8C2))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = AppStrings.noData(language),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFB64918)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (!weatherError.isNullOrBlank()) {
                    weatherError
                } else if (language == AppLanguage.RUSSIAN) {
                    "Не удалось загрузить реальные данные с сервера Open-Meteo. Нажмите «Повторить» при наличии сети."
                } else {
                    "Live telemetry from Open-Meteo is currently unavailable. Check your connection and retry."
                },
                fontSize = 13.sp,
                color = Color(0xFF7B3B1E),
                lineHeight = 18.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onRefresh,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FigmaPrimaryGreen)
            ) {
                Text(AppStrings.retryConnection(language), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MetricInfoCard(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    sublabel: String? = null
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = FigmaPrimaryGreen, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (sublabel != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = sublabel,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ==================== 1. WEATHER DETAIL SHEET ====================

@Composable
fun WeatherDetailSheet(
    weather: WeatherData?,
    language: AppLanguage,
    useMetricUnits: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    weatherError: String? = null
) {
    BaseMetricDetailSheet(
        title = AppStrings.weatherDetailsTitle(language),
        subtitle = weather?.timestampFormatted?.let { "Open-Meteo Live • $it" } ?: "Open-Meteo Forecast",
        sheetTag = "weather_detail_sheet",
        closeTag = "close_weather_sheet_button",
        iconContent = { WeatherSunCloudGlyph(sizeDp = 30.dp) },
        onRefresh = onRefresh,
        onDismiss = onDismiss
    ) {
        if (weather == null) {
            UnavailableMetricCard(language = language, weatherError = weatherError, onRefresh = onRefresh)
            return@BaseMetricDetailSheet
        }

        val tempMain = if (useMetricUnits) {
            String.format(Locale.US, "%.1f°C", weather.temperatureC)
        } else {
            String.format(Locale.US, "%.0f°F", weather.temperatureC * 9f / 5f + 32f)
        }
        val feelsLikeStr = weather.apparentTemperatureC?.let { appC ->
            if (useMetricUnits) String.format(Locale.US, "%.1f°C", appC)
            else String.format(Locale.US, "%.0f°F", appC * 9f / 5f + 32f)
        } ?: AppStrings.noData(language)
        val condStr = AppStrings.weatherConditionLocalized(language, weather.weatherDescription)

        // Hero Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tempMain,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = condStr,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${AppStrings.feelsLikeLabel(language)}: $feelsLikeStr",
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                WeatherSunCloudGlyph(sizeDp = 64.dp)
            }
        }

        // Cloud Cover + Humidity + Pressure Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricInfoCard(
                icon = Icons.Default.Cloud,
                label = AppStrings.cloudCoverLabel(language),
                value = weather.cloudCoverPercent?.let { "$it%" } ?: AppStrings.noData(language),
                modifier = Modifier.weight(1f)
            )
            MetricInfoCard(
                icon = Icons.Default.WaterDrop,
                label = AppStrings.humidity(language),
                value = "${weather.humidityPercent}%",
                modifier = Modifier.weight(1f)
            )
        }

        if (weather.cloudCoverPercent != null) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(AppStrings.cloudCoverLabel(language), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("${weather.cloudCoverPercent}%", fontWeight = FontWeight.Bold, color = FigmaPrimaryGreen)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (weather.cloudCoverPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF4596E6),
                        trackColor = Color(0xFFE4EEF8)
                    )
                }
            }
        }

        MetricInfoCard(
            icon = Icons.Default.Compress,
            label = AppStrings.pressureLabel(language),
            value = weather.surfacePressureHpa?.let { hpa ->
                if (language == AppLanguage.RUSSIAN) {
                    val mmHg = (hpa * 0.750062f).toInt()
                    "$mmHg мм рт. ст. (${hpa.toInt()} гПа)"
                } else {
                    "${hpa.toInt()} hPa"
                }
            } ?: AppStrings.noData(language),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ==================== 2. WIND DETAIL SHEET ====================

@Composable
fun WindDetailSheet(
    weather: WeatherData?,
    language: AppLanguage,
    useMetricUnits: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    weatherError: String? = null
) {
    BaseMetricDetailSheet(
        title = AppStrings.windDetailsTitle(language),
        subtitle = weather?.timestampFormatted?.let { "Open-Meteo Live • $it" } ?: "Open-Meteo Forecast",
        sheetTag = "wind_detail_sheet",
        closeTag = "close_wind_sheet_button",
        iconContent = { Icon(Icons.Default.Air, contentDescription = null, tint = FigmaPrimaryGreen, modifier = Modifier.size(24.dp)) },
        onRefresh = onRefresh,
        onDismiss = onDismiss
    ) {
        if (weather == null) {
            UnavailableMetricCard(language = language, weatherError = weatherError, onRefresh = onRefresh)
            return@BaseMetricDetailSheet
        }

        val speedMs = weather.windSpeedKmh / 3.6f
        val speedFormatted = if (useMetricUnits) {
            String.format(Locale.US, "%.1f %s", speedMs, AppStrings.msUnit(language))
        } else {
            String.format(Locale.US, "%.1f %s", weather.windSpeedKmh * 0.621371f, AppStrings.mphUnit(language))
        }
        val gustsFormatted = weather.windGustsKmh?.let { gKmh ->
            if (useMetricUnits) String.format(Locale.US, "%.1f %s", gKmh / 3.6f, AppStrings.msUnit(language))
            else String.format(Locale.US, "%.1f %s", gKmh * 0.621371f, AppStrings.mphUnit(language))
        } ?: AppStrings.noData(language)
        val secondarySpeedLabel = if (useMetricUnits) {
            "${weather.windSpeedKmh.toInt()} ${AppStrings.kmhUnit(language)}"
        } else {
            String.format(Locale.US, "%.1f %s", speedMs, AppStrings.msUnit(language))
        }

        val dirCardinal = SolarCalculator.cardinalDirection(weather.windDirectionDeg, language)

        // Hero Wind Card with Compass Dial
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = speedFormatted,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${AppStrings.windDirectionLabel(language)}: $dirCardinal (${weather.windDirectionDeg}°)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = secondarySpeedLabel,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Custom Compass Rose Dial
                WindCompassDial(directionDeg = weather.windDirectionDeg, cardinal = dirCardinal)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricInfoCard(
                icon = Icons.Default.Air,
                label = AppStrings.windSpeedLabel(language),
                value = speedFormatted,
                modifier = Modifier.weight(1f)
            )
            MetricInfoCard(
                icon = Icons.Default.Air,
                label = AppStrings.windGustsLabel(language),
                value = gustsFormatted,
                modifier = Modifier.weight(1f)
            )
        }

        // Dispersion Explanation Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(FigmaMintContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Eco, contentDescription = null, tint = FigmaPrimaryGreen, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                val dispersionMsg = when {
                    speedMs < 2.0f -> if (language == AppLanguage.RUSSIAN) {
                        "Слабый ветер (< 2 м/с): выхлопные газы и частицы PM2.5 рассеиваются медленнее вдоль оживлённых дорог."
                    } else {
                        "Calm wind (< 2 m/s): traffic exhaust & PM2.5 disperse slowly near busy avenues."
                    }
                    speedMs < 5.5f -> if (language == AppLanguage.RUSSIAN) {
                        "Умеренный ветер: благоприятное рассеивание выбросов, воздух активно обновляется."
                    } else {
                        "Moderate breeze: good urban ventilation aiding pollutant dispersion."
                    }
                    else -> if (language == AppLanguage.RUSSIAN) {
                        "Сильный ветер: быстрое очищение воздуха от смога, возможен подъём дорожной пыли."
                    } else {
                        "Strong wind: rapid smog dispersion, though coarse road dust (PM10) may lift."
                    }
                }
                Text(
                    text = dispersionMsg,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun WindCompassDial(directionDeg: Int, cardinal: String) {
    Box(
        modifier = Modifier.size(84.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(84.dp)) {
            val r = size.minDimension / 2f
            drawCircle(
                color = Color.White,
                radius = r - 2.dp.toPx()
            )
            drawCircle(
                color = FigmaPrimaryGreen.copy(alpha = 0.25f),
                radius = r - 2.dp.toPx(),
                style = Stroke(width = 2.dp.toPx())
            )
            rotate(degrees = directionDeg.toFloat(), pivot = center) {
                val tipY = center.y - r * 0.72f
                val tailY = center.y + r * 0.56f
                val path = Path().apply {
                    moveTo(center.x, tipY)
                    lineTo(center.x - 6.dp.toPx(), center.y + 4.dp.toPx())
                    lineTo(center.x, tailY)
                    lineTo(center.x + 6.dp.toPx(), center.y + 4.dp.toPx())
                    close()
                }
                drawPath(path, color = FigmaPrimaryGreen)
            }
        }
        Surface(
            shape = CircleShape,
            color = FigmaMintContainer,
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(cardinal, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FigmaPrimaryGreen)
            }
        }
    }
}

// ==================== 3. RAIN DETAIL SHEET ====================

@Composable
fun RainDetailSheet(
    weather: WeatherData?,
    language: AppLanguage,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    weatherError: String? = null
) {
    BaseMetricDetailSheet(
        title = AppStrings.rainDetailsTitle(language),
        subtitle = weather?.timestampFormatted?.let { "Open-Meteo Live • $it" } ?: "Open-Meteo Forecast",
        sheetTag = "rain_detail_sheet",
        closeTag = "close_rain_sheet_button",
        iconContent = { WeatherRainCloudGlyph(sizeDp = 30.dp) },
        onRefresh = onRefresh,
        onDismiss = onDismiss
    ) {
        if (weather == null) {
            UnavailableMetricCard(language = language, weatherError = weatherError, onRefresh = onRefresh)
            return@BaseMetricDetailSheet
        }

        val intensityDesc = if (weather.precipitationMm <= 0.05f) {
            AppStrings.noPrecipitation(language)
        } else {
            AppStrings.rainActiveDesc(language)
        }
        val mmStr = String.format(Locale.US, "%.1f %s", weather.precipitationMm, AppStrings.mmUnit(language))
        val probStr = weather.precipitationProbabilityPercent?.let { "$it%" } ?: AppStrings.noData(language)

        // Hero Rain Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mmStr,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = intensityDesc,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                WeatherRainCloudGlyph(sizeDp = 58.dp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricInfoCard(
                icon = Icons.Default.WaterDrop,
                label = AppStrings.rainProbabilityLabel(language),
                value = probStr,
                modifier = Modifier.weight(1f)
            )
            MetricInfoCard(
                icon = Icons.Default.Cloud,
                label = AppStrings.rainIntensityLabel(language),
                value = mmStr,
                modifier = Modifier.weight(1f)
            )
        }

        // Hourly Short-Term Forecast
        Text(
            text = AppStrings.hourlyForecastLabel(language),
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        if (weather.rainForecastItems.isEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = AppStrings.noData(language),
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(weather.rainForecastItems) { item ->
                    val prob = item.probabilityPercent
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .width(72.dp)
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = item.timeLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(12.dp)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFFE7F0FA)),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                val frac = ((prob ?: 0) / 100f).coerceIn(0.08f, 1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((34f * frac).dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF3E95E8))
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = prob?.let { "$it%" } ?: "—",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2B76C5)
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f %s", item.precipitationMm, AppStrings.mmUnit(language)),
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==================== 4. SUN DETAIL SHEET ====================

@Composable
fun SunDetailSheet(
    latitude: Double,
    longitude: Double,
    weather: WeatherData?,
    language: AppLanguage,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    weatherError: String? = null
) {
    val computedPair = remember(latitude, longitude) {
        SolarCalculator.getSunriseSunsetFormatted(latitude, longitude)
    }
    val sunrise = weather?.sunriseFormatted ?: computedPair.first
    val sunset = weather?.sunsetFormatted ?: computedPair.second
    val daylightMins = remember(sunrise, sunset) {
        SolarCalculator.daylightDurationMinutes(sunrise, sunset)
    }
    val daylightProgress = remember(sunrise, sunset) {
        SolarCalculator.currentDaylightProgress(sunrise, sunset)
    }

    val daylightStr = if (language == AppLanguage.RUSSIAN) {
        "${daylightMins / 60} ч ${daylightMins % 60} мин"
    } else {
        "${daylightMins / 60}h ${daylightMins % 60}m"
    }

    val uvVal = weather?.uvIndex
    val uvMax = weather?.uvIndexMax
    val uvLabelStr = if (weather == null || uvVal == null) {
        AppStrings.noData(language)
    } else {
        String.format(Locale.US, "%.1f • %s", uvVal, AppStrings.uvRiskCategory(language, uvVal))
    }
    val uvColor = when {
        uvVal == null -> MaterialTheme.colorScheme.onSurfaceVariant
        uvVal < 3f -> ExposureLow
        uvVal < 6f -> ExposureModerate
        else -> ExposureHigh
    }

    BaseMetricDetailSheet(
        title = AppStrings.sunDetailsTitle(language),
        subtitle = weather?.timestampFormatted?.let { "Open-Meteo & Solar • $it" } ?: "Astronomical Calculator",
        sheetTag = "sun_detail_sheet",
        closeTag = "close_sun_sheet_button",
        iconContent = {
            Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color(0xFFF5A623), modifier = Modifier.size(26.dp))
        },
        onRefresh = onRefresh,
        onDismiss = onDismiss
    ) {
        // Solar Arc Hero Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height
                        val horizonY = h * 0.78f
                        drawLine(
                            color = FigmaDividerColor,
                            start = Offset(12.dp.toPx(), horizonY),
                            end = Offset(w - 12.dp.toPx(), horizonY),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                        )
                        val arcRectWidth = w - 48.dp.toPx()
                        val arcRectHeight = (h * 0.68f) * 2f
                        val arcTopLeft = Offset(24.dp.toPx(), horizonY - arcRectHeight / 2f)
                        drawArc(
                            color = Color(0xFFF5A623).copy(alpha = 0.35f),
                            startAngle = 180f,
                            sweepAngle = 180f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = Size(arcRectWidth, arcRectHeight),
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                        )
                        if (daylightProgress > 0f && daylightProgress < 1f) {
                            drawArc(
                                color = Color(0xFFF5A623),
                                startAngle = 180f,
                                sweepAngle = 180f * daylightProgress,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = Size(arcRectWidth, arcRectHeight),
                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                            )
                            val angleRad = Math.toRadians((180.0 - 180.0 * daylightProgress))
                            val rx = arcRectWidth / 2f
                            val ry = arcRectHeight / 2f
                            val cx = arcTopLeft.x + rx
                            val cy = horizonY
                            val sunX = cx + (rx * cos(angleRad)).toFloat()
                            val sunY = cy - (ry * sin(angleRad)).toFloat()
                            drawCircle(color = Color(0x33F5A623), radius = 14.dp.toPx(), center = Offset(sunX, sunY))
                            drawCircle(color = Color(0xFFF5A623), radius = 8.dp.toPx(), center = Offset(sunX, sunY))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(AppStrings.sunriseLabel(language), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(sunrise, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(AppStrings.sunsetLabel(language), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(sunset, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricInfoCard(
                icon = Icons.Default.WbTwilight,
                label = AppStrings.daylightDurationLabel(language),
                value = daylightStr,
                modifier = Modifier.weight(1f)
            )
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color(0xFFF5A623), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = AppStrings.uvIndexLabel(language),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = uvLabelStr,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = uvColor
                    )
                    if (uvMax != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Max: ${String.format(Locale.US, "%.1f", uvMax)}",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (weather == null) {
            UnavailableMetricCard(language = language, weatherError = weatherError, onRefresh = onRefresh)
        }
    }
}
