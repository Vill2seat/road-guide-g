package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.example.data.local.RouteEntity
import com.example.data.model.ActivityType
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.ui.components.EcoMapView
import com.example.ui.components.MapTileProvider
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.FigmaPrimaryGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RouteDetailDialog(
    route: RouteEntity,
    language: AppLanguage,
    onDismiss: () -> Unit,
    useMetricUnits: Boolean = true,
    mapTileProvider: MapTileProvider = MapTileProvider.HYBRID_VECTOR,
    onUpdateActivity: ((ActivityType) -> Unit)? = null,
    onDeleteRoute: (() -> Unit)? = null
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.testTag("route_detail_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 40.dp)
        ) {
            val currentLocale = Locale.getDefault()
            val timeFormatter = remember(currentLocale) { SimpleDateFormat("HH:mm", currentLocale) }
            val dateFormatter = remember(currentLocale) { SimpleDateFormat("dd.MM.yyyy", currentLocale) }
            val startStr = timeFormatter.format(Date(route.startTime))
            val endStr = timeFormatter.format(Date(route.endTime))
            val dateStr = dateFormatter.format(Date(route.startTime))

            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = route.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    val mins = (route.durationSeconds / 60).toInt().coerceAtLeast(1)
                    val distFormatted = AppStrings.distanceShort(language, route.distanceMeters, useMetricUnits)
                    Text(
                        text = "${localizedActivityName(route.activityType, language)} • ${AppStrings.minutesShort(language, mins)} • $distFormatted",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$dateStr • $startStr – $endStr",
                        style = MaterialTheme.typography.labelMedium,
                        color = FigmaPrimaryGreen,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("route_detail_time_range")
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_route_detail_button")) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            // Real Map Card with saved route polyline & start/finish pins
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                val centerPt = route.points.getOrNull(route.points.size / 2)
                val firstPt = route.points.firstOrNull()
                val lastPt = route.points.lastOrNull()
                EcoMapView(
                    modifier = Modifier.fillMaxSize(),
                    points = route.points,
                    currentLat = centerPt?.latitude ?: 55.7972,
                    currentLon = centerPt?.longitude ?: 49.1245,
                    originLat = firstPt?.latitude,
                    originLon = firstPt?.longitude,
                    destinationLat = lastPt?.latitude,
                    destinationLon = lastPt?.longitude,
                    isRecording = false,
                    externalMapProvider = mapTileProvider,
                    showBuiltInControls = false,
                    roundedCorners = true,
                    useLightweightCanvas = true
                )
            }

            // Start & Finish endpoint summary row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("route_detail_endpoints_row"),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2E7D32))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${AppStrings.routeStartLabel(language)}: $startStr",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE53935))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${AppStrings.routeEndLabel(language)}: $endStr",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (onUpdateActivity != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = AppStrings.activityTypeLabel(language),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ActivityType.values()
                            .filter { it != ActivityType.STATIONARY || route.activityType == ActivityType.STATIONARY }
                            .forEach { type ->
                            val selected = route.activityType == type
                            FilterChip(
                                selected = selected,
                                onClick = { if (!selected) onUpdateActivity(type) },
                                label = { Text(localizedActivityName(type, language), fontSize = 12.5.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = FigmaPrimaryGreen
                                ),
                                modifier = Modifier.testTag("route_activity_chip_${type.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Exposure Score Summary Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppStrings.exposureTitle(language),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = AppStrings.exposureCategoryLocalized(language, route.exposureCategory),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = route.exposureCategory.badgeColor
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (language == AppLanguage.RUSSIAN) "Полнота и надёжность данных: ${route.dataCompletenessPercent}%" else "Data Completeness & Reliability: ${route.dataCompletenessPercent}%",
                                fontSize = 12.sp,
                                color = Color(0xFF3EA876),
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Gauge
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(route.exposureCategory.badgeColor.copy(alpha = 0.15f))
                                .border(2.5.dp, route.exposureCategory.badgeColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${route.exposureScore}",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = route.exposureCategory.badgeColor
                                )
                                Text(
                                    text = "/ 100",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = route.exposureCategory.badgeColor
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = route.factorExplanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Factors Breakdown
            Text(
                text = if (language == AppLanguage.RUSSIAN) "Факторы воздействия вдоль пути:" else "Environmental Influences Along Path:",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FactorRow(
                    emoji = "🌳",
                    title = AppStrings.parksZone(language),
                    desc = "${route.greenZonePercent}% ${if (language == AppLanguage.RUSSIAN) "маршрута прошло через зелёные зоны" else "of path traversed park areas"}",
                    mitigation = true
                )
                FactorRow(
                    emoji = "🚗",
                    title = AppStrings.trafficZone(language),
                    desc = "${route.roadProximityPercent}% ${if (language == AppLanguage.RUSSIAN) "в зоне интенсивного автотрафика" else "in high-emission traffic corridor"}",
                    mitigation = false
                )
                FactorRow(
                    emoji = "🌫️",
                    title = "PM2.5 & NO₂",
                    desc = "PM2.5: ${route.pm25Avg} µg/m³ • NO₂: ${route.no2Avg} µg/m³",
                    mitigation = route.pm25Avg <= 15f
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Actionable Recommendations
            if (route.recommendations.isNotEmpty()) {
                Text(
                    text = if (language == AppLanguage.RUSSIAN) "Рекомендации для будущих маршрутов:" else "Actionable Recommendations:",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        route.recommendations.forEach { rec ->
                            Row(
                                modifier = Modifier.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lightbulb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = rec,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    lineHeight = 20.sp
                                )
                            }
                        }
                    }
                }
            }

            if (onDeleteRoute != null) {
                Spacer(modifier = Modifier.height(18.dp))
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandOrange),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("delete_route_button")
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = BrandOrange)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(AppStrings.deleteRouteLabel(language), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showDeleteConfirm && onDeleteRoute != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(AppStrings.deleteRouteLabel(language), fontWeight = FontWeight.Bold) },
            text = { Text(AppStrings.deleteRouteConfirmLabel(language)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteRoute()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("confirm_delete_route_button")
                ) {
                    Text(AppStrings.deleteRouteLabel(language), color = BrandOrange, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(AppStrings.cancelLabel(language))
                }
            }
        )
    }
}

@Composable
private fun FactorRow(
    emoji: String,
    title: String,
    desc: String,
    mitigation: Boolean
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = emoji, fontSize = 20.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(text = desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (mitigation) Color(0xFF3EA876) else Color(0xFFDB5858))
            )
        }
    }
}
