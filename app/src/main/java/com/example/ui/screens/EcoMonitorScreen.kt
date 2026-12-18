package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AirQualityUiState
import com.example.data.model.WeatherData
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.ui.theme.BrandMoveGreenDark
import com.example.ui.theme.BrandSignalLime

@Composable
fun EcoMonitorScreen(
    airQualityState: AirQualityUiState,
    weather: WeatherData?,
    language: AppLanguage,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 90.dp)
            .testTag("eco_monitor_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppStrings.monitorTitle(language),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = AppStrings.monitorSubtitle(language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRefresh, modifier = Modifier.testTag("refresh_air_quality_button")) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Data")
            }
        }

        when (airQualityState) {
            is AirQualityUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = BrandSignalLime)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (language == AppLanguage.RUSSIAN) "Получение реальных данных с Open-Meteo & CAMS..." else "Fetching live telemetry from CAMS & Open-Meteo...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            is AirQualityUiState.Error -> {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFDE8E8))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(AppStrings.dataOffline(language), fontWeight = FontWeight.Bold, color = Color(0xFFBF3636))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = airQualityState.message,
                            fontSize = 12.sp,
                            color = Color(0xFFBF3636).copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onRefresh, shape = RoundedCornerShape(12.dp)) {
                            Text(AppStrings.retryConnection(language))
                        }
                    }
                }
            }
            is AirQualityUiState.Success -> {
                val air = airQualityState.data

                // AQI Dual Scale Summary Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = AppStrings.dualAqiTitle(language),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // European AQI Card
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFE5F2FA),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(AppStrings.europeanAqi(language), fontSize = 11.sp, color = Color(0xFF16374D), fontWeight = FontWeight.SemiBold)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = air.europeanAqi?.toString() ?: AppStrings.noData(language),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF16374D)
                                    )
                                    Text(
                                        text = air.europeanAqiStatus,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF16374D)
                                    )
                                }
                            }

                            // US AQI Card
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFE8F7F0),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(AppStrings.usAqi(language), fontSize = 11.sp, color = Color(0xFF143B29), fontWeight = FontWeight.SemiBold)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = air.usAqi?.toString() ?: AppStrings.noData(language),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF143B29)
                                    )
                                    Text(
                                        text = air.usAqiStatus,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF143B29)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Source & Timestamp footer
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Source: ${air.sourceAttribution}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Updated: ${air.timestampFormatted}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Pollutant Breakdown: PM2.5, PM10, NO2, O3, SO2, CO
                Text(
                    text = AppStrings.livePollutants(language),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                PollutantItem(
                    name = "PM2.5 (Fine Inhalable Particles)",
                    value = air.pm25?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                    norm = "WHO Standard: ≤ 15 µg/m³",
                    status = air.pm25Status,
                    progress = air.pm25?.let { (it / 50f).coerceIn(0f, 1f) } ?: 0f,
                    color = if ((air.pm25 ?: 0f) <= 15f) Color(0xFF3EA876) else Color(0xFFDA9238)
                )

                PollutantItem(
                    name = "PM10 (Coarse Airborne Dust)",
                    value = air.pm10?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                    norm = "WHO Standard: ≤ 45 µg/m³",
                    status = if ((air.pm10 ?: 0f) <= 45f) "Normal" else "Elevated",
                    progress = air.pm10?.let { (it / 90f).coerceIn(0f, 1f) } ?: 0f,
                    color = if ((air.pm10 ?: 0f) <= 45f) Color(0xFF3EA876) else Color(0xFFDA9238)
                )

                PollutantItem(
                    name = "NO₂ (Nitrogen Dioxide / Exhaust)",
                    value = air.no2?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                    norm = "WHO Standard: ≤ 40 µg/m³",
                    status = air.no2Status,
                    progress = air.no2?.let { (it / 80f).coerceIn(0f, 1f) } ?: 0f,
                    color = if ((air.no2 ?: 0f) <= 40f) Color(0xFF3EA876) else Color(0xFFDB5858)
                )

                PollutantItem(
                    name = "O₃ (Ground-Level Ozone)",
                    value = air.o3?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                    norm = "WHO Limit: ≤ 100 µg/m³",
                    status = if ((air.o3 ?: 0f) <= 70f) "Low" else "Moderate",
                    progress = air.o3?.let { (it / 120f).coerceIn(0f, 1f) } ?: 0f,
                    color = if ((air.o3 ?: 0f) <= 70f) Color(0xFF3EA876) else Color(0xFFDA9238)
                )

                PollutantItem(
                    name = "SO₂ (Sulphur Dioxide)",
                    value = air.so2?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                    norm = "WHO Guideline: ≤ 40 µg/m³",
                    status = if ((air.so2 ?: 0f) <= 20f) "Clean" else "Moderate",
                    progress = air.so2?.let { (it / 50f).coerceIn(0f, 1f) } ?: 0f,
                    color = if ((air.so2 ?: 0f) <= 20f) Color(0xFF3EA876) else Color(0xFFDA9238)
                )

                PollutantItem(
                    name = "CO (Carbon Monoxide)",
                    value = air.co?.let { "$it µg/m³" } ?: AppStrings.noData(language),
                    norm = "Standard: ≤ 4000 µg/m³",
                    status = if ((air.co ?: 0f) <= 1000f) "Good" else "Elevated",
                    progress = air.co?.let { (it / 2000f).coerceIn(0f, 1f) } ?: 0f,
                    color = if ((air.co ?: 0f) <= 1000f) Color(0xFF3EA876) else Color(0xFFDA9238)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Weather & Dispersion Conditions
        Text(
            text = AppStrings.weatherTitle(language),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                if (weather != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        WeatherDetailItem(title = "Temperature", value = "${weather.temperatureC}°C", subtitle = weather.weatherDescription)
                        WeatherDetailItem(title = AppStrings.humidity(language), value = "${weather.humidityPercent}%", subtitle = "Measured")
                        WeatherDetailItem(title = AppStrings.wind(language), value = "${weather.windSpeedKmh} km/h", subtitle = "Active dispersion")
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = BrandMoveGreenDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (language == AppLanguage.RUSSIAN)
                                "Ветер ${weather.windSpeedKmh} км/ч способствует проветриванию улиц и рассеиванию автомобильных выхлопов."
                            else
                                "Wind speed of ${weather.windSpeedKmh} km/h ventilates streets and disperses vehicle exhaust.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = AppStrings.noData(language),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PollutantItem(
    name: String,
    value: String,
    norm: String,
    status: String,
    progress: Float,
    color: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(text = norm, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
                    Text(text = status, fontSize = 11.sp, color = color, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@Composable
private fun WeatherDetailItem(title: String, value: String, subtitle: String) {
    Column {
        Text(title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, fontSize = 10.sp, color = BrandMoveGreenDark)
    }
}
