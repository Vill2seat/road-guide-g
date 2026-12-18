package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.EcoAlternativeRoute
import com.example.domain.AlternativeRouteGenerator
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.ui.components.EcoMapView
import com.example.ui.theme.BrandMoveGreenDark
import com.example.ui.theme.BrandSignalLime

@Composable
fun AlternativeRoutesScreen(
    alternativeRoutes: List<EcoAlternativeRoute>,
    language: AppLanguage,
    onSelectPreset: (Int) -> Unit,
    onApplyRouteToTracker: (EcoAlternativeRoute) -> Unit
) {
    var selectedPresetIndex by remember { mutableIntStateOf(0) }
    var selectedRouteId by remember { mutableStateOf("eco_1") }

    val activeRoute = alternativeRoutes.find { it.id == selectedRouteId }
        ?: alternativeRoutes.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 90.dp)
            .testTag("alternative_routes_screen")
    ) {
        // Header
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                text = AppStrings.ecoPlannerTitle(language),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = AppStrings.ecoPlannerSubtitle(language),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Preset destinations row
        Text(
            text = AppStrings.selectDestination(language),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AlternativeRouteGenerator.PRESET_ROUTES.forEachIndexed { index, preset ->
                val isSelected = selectedPresetIndex == index
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        selectedPresetIndex = index
                        onSelectPreset(index)
                    },
                    label = { Text(preset.name, fontSize = 12.sp) },
                    modifier = Modifier.testTag("preset_chip_$index"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BrandSignalLime,
                        selectedLabelColor = BrandMoveGreenDark
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Selected Preset Origin -> Destination Card
        val curPreset = AlternativeRouteGenerator.PRESET_ROUTES.getOrNull(selectedPresetIndex)
        if (curPreset != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).background(Color(0xFF3EA876), CircleShape))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "A: ${curPreset.originName}", fontSize = 13.sp)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).background(Color(0xFFDB5858), CircleShape))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "B: ${curPreset.destName}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Real Map Preview for selected route
        if (activeRoute != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                val centerPt = activeRoute.points.getOrNull(activeRoute.points.size / 2)
                EcoMapView(
                    modifier = Modifier.fillMaxSize(),
                    points = activeRoute.points,
                    currentLat = centerPt?.latitude ?: 55.7972,
                    currentLon = centerPt?.longitude ?: 49.1245,
                    isRecording = false,
                    showEnvironmentalZones = true,
                    roundedCorners = true
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Alternative Route Cards
        Text(
            text = if (language == AppLanguage.RUSSIAN) "Варианты маршрутов:" else "Route Comparison Options:",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        alternativeRoutes.forEach { route ->
            val isSelected = (route.id == selectedRouteId)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { selectedRouteId = route.id }
                    .testTag("alt_route_card_${route.id}"),
                shape = RoundedCornerShape(18.dp),
                border = if (isSelected) BorderStroke(2.dp, route.exposureCategory.badgeColor) else null,
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) route.exposureCategory.badgeColor.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 3.dp else 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = route.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = route.routeType,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (route.isEcoWinner) BrandMoveGreenDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (route.isEcoWinner) FontWeight.Bold else FontWeight.Normal
                            )
                        }

                        // Exposure Score Gauge
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(route.exposureCategory.badgeColor.copy(alpha = 0.18f))
                                .border(2.dp, route.exposureCategory.badgeColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${route.exposureScore}",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = route.exposureCategory.badgeColor
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Metrics row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Distance", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${(route.distanceMeters / 1000f)} km", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text("Est. Time", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${route.durationMinutes} min", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text("Green Buffer", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${route.greenZonePercent}%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3EA876))
                        }
                        Column {
                            Text("Traffic NO₂", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${route.roadProximityPercent}%", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = route.summaryRationale,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Action: Apply Route to Tracker
        if (activeRoute != null) {
            Button(
                onClick = { onApplyRouteToTracker(activeRoute) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 16.dp)
                    .testTag("apply_route_to_tracker_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandMoveGreenDark)
            ) {
                Icon(Icons.Default.Navigation, contentDescription = null, tint = BrandSignalLime)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${AppStrings.applyRoute(language)} (${activeRoute.name})",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = BrandSignalLime
                )
            }
        }
    }
}
