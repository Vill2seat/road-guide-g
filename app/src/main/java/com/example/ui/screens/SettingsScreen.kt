package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.UserEntity
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.domain.AppThemeMode
import com.example.ui.TrackingUiState
import com.example.ui.components.MapTileProvider
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.FigmaDividerColor
import com.example.ui.theme.FigmaMintContainer
import com.example.ui.theme.FigmaPrimaryGreen
import java.util.Locale

private enum class SettingsDialogType {
    NONE,
    PRIVACY_ZONES,
    DATA_MANAGEMENT,
    DATA_RETENTION,
    MAP_SETTINGS,
    TRACKING_SETTINGS,
    NOTIFICATIONS,
    UNITS,
    LANGUAGE_AND_THEME,
    ABOUT
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    currentUser: UserEntity?,
    savedRoutesCount: Int,
    trackingState: TrackingUiState,
    language: AppLanguage,
    themeMode: AppThemeMode,
    useMetricUnits: Boolean,
    ecoAlertsEnabled: Boolean,
    mapTileProvider: MapTileProvider,
    showGreenZones: Boolean = false,
    privacyZoneEnabled: Boolean,
    dataRetentionDays: Int,
    onOpenAccountDialog: () -> Unit,
    onSignOut: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onUpdateUnitsAndAlerts: (metric: Boolean, alerts: Boolean) -> Unit,
    onMapTileProviderChange: (MapTileProvider) -> Unit,
    onShowGreenZonesChange: (Boolean) -> Unit = {},
    onPrivacyZoneChange: (Boolean) -> Unit,
    onDataRetentionChange: (Int) -> Unit,
    onToggleTrackingActive: () -> Unit,
    onToggleSimulationMode: (Boolean) -> Unit,
    onClearAllRoutes: () -> Unit,
    onNavigateToTracker: () -> Unit,
    hasBackgroundPermission: Boolean = true,
    isBatteryUnrestricted: Boolean = true,
    isBackgroundServiceRunning: Boolean = false,
    onRequestBackgroundLocation: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {}
) {
    var activeDialog by remember { mutableStateOf(SettingsDialogType.NONE) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .testTag("settings_screen")
    ) {
        // 1. SCENIC SKYLINE TOP BANNER + LOGO & MOTTO
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_settings_skyline),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Soft bottom fade into background canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.25f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onNavigateToTracker, modifier = Modifier.testTag("settings_screen_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Map",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = AppStrings.navSettings(language),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoadGuidePinLogo(sizeDp = 42.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = AppStrings.appTitle(language),
                            fontSize = 23.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = AppStrings.mottoTagline(language),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. YOUR PROFILE CARD (Pastel Green Pill)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenAccountDialog)
                .testTag("settings_profile_card")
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
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFD5EBD7)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (currentUser != null) {
                            Text(
                                text = currentUser.name.take(2).uppercase(Locale.ROOT),
                                fontWeight = FontWeight.Bold,
                                color = FigmaPrimaryGreen,
                                fontSize = 15.sp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = FigmaPrimaryGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = currentUser?.name ?: AppStrings.yourProfile(language),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = currentUser?.email ?: AppStrings.localProfileDesc(language),
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open Profile",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 3. PRIVACY & DATA SECTION
        SettingsSectionTitle(AppStrings.sectionPrivacyData(language))
        SettingsGroupContainer {
            SettingsRowItem(
                icon = Icons.Outlined.VerifiedUser,
                title = if (language == AppLanguage.RUSSIAN) "Приватные зоны" else "Privacy Zones",
                subtitle = if (privacyZoneEnabled) {
                    if (language == AppLanguage.RUSSIAN) "Активна защитная зона вокруг дома" else "Home privacy zone active"
                } else {
                    if (language == AppLanguage.RUSSIAN) "Скрывать области от записи трека" else "Set areas to exclude from tracking"
                },
                onClick = { activeDialog = SettingsDialogType.PRIVACY_ZONES },
                tag = "settings_privacy_zones"
            )
            SettingsDivider()
            SettingsRowItem(
                icon = Icons.Default.Storage,
                title = if (language == AppLanguage.RUSSIAN) "Управление данными" else "Data Management",
                subtitle = if (language == AppLanguage.RUSSIAN) "Сохранено маршрутов: $savedRoutesCount" else "Control your data and storage ($savedRoutesCount routes)",
                onClick = { activeDialog = SettingsDialogType.DATA_MANAGEMENT },
                tag = "settings_data_management"
            )
            SettingsDivider()
            SettingsRowItem(
                icon = Icons.Outlined.Delete,
                title = if (language == AppLanguage.RUSSIAN) "Хранение истории" else "Data Retention",
                subtitle = if (language == AppLanguage.RUSSIAN) "Хранить маршруты: $dataRetentionDays дн." else "Keep timeline data for $dataRetentionDays days",
                onClick = { activeDialog = SettingsDialogType.DATA_RETENTION },
                tag = "settings_data_retention"
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 4. MAP & TRACKING SECTION
        SettingsSectionTitle(AppStrings.sectionMapTracking(language))
        SettingsGroupContainer {
            SettingsRowItem(
                icon = Icons.Outlined.Map,
                title = if (language == AppLanguage.RUSSIAN) "Настройки карты" else "Map Settings",
                subtitle = "${mapTileProvider.title} • " +
                    (if (showGreenZones) {
                        if (language == AppLanguage.RUSSIAN) "Зелёные зоны вкл." else "Green Zones ON"
                    } else {
                        if (language == AppLanguage.RUSSIAN) "Зелёные зоны выкл." else "Green Zones OFF"
                    }),
                onClick = { activeDialog = SettingsDialogType.MAP_SETTINGS },
                tag = "settings_map"
            )
            SettingsDivider()
            SettingsRowItem(
                icon = Icons.Default.MyLocation,
                title = if (language == AppLanguage.RUSSIAN) "Настройки трекинга" else "Tracking Settings",
                subtitle = if (trackingState.isTimelineActive) AppStrings.trackingActiveShort(language) else AppStrings.trackingOffShort(language),
                onClick = { activeDialog = SettingsDialogType.TRACKING_SETTINGS },
                tag = "settings_tracking"
            )
            SettingsDivider()
            SettingsRowItem(
                icon = Icons.Outlined.Notifications,
                title = AppStrings.alertsTitle(language),
                subtitle = if (ecoAlertsEnabled) {
                    if (language == AppLanguage.RUSSIAN) "Уведомления о смоге и PM2.5 включены" else "Eco alerts & smog warnings active"
                } else {
                    if (language == AppLanguage.RUSSIAN) "Отключено" else "Muted"
                },
                onClick = { activeDialog = SettingsDialogType.NOTIFICATIONS },
                tag = "settings_notifications"
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 5. UNITS & LANGUAGE SECTION
        SettingsSectionTitle(AppStrings.sectionUnitsLanguage(language))
        SettingsGroupContainer {
            SettingsRowItem(
                icon = Icons.Default.Straighten,
                title = if (language == AppLanguage.RUSSIAN) "Единицы измерения" else "Units",
                subtitle = if (useMetricUnits) {
                    if (language == AppLanguage.RUSSIAN) "Километры, метрическая система (°C)" else "Kilometres, metric system (°C)"
                } else {
                    if (language == AppLanguage.RUSSIAN) "Мили, имперская система (°F)" else "Miles, imperial system (°F)"
                },
                onClick = { activeDialog = SettingsDialogType.UNITS },
                tag = "settings_units"
            )
            SettingsDivider()
            SettingsRowItem(
                icon = Icons.Default.Language,
                title = AppStrings.languageTitle(language),
                subtitle = "${language.flag} ${language.title} • ${if (themeMode == AppThemeMode.DARK) "Move Green" else "Light"}",
                onClick = { activeDialog = SettingsDialogType.LANGUAGE_AND_THEME },
                tag = "settings_language"
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 6. ABOUT SECTION
        SettingsSectionTitle(AppStrings.sectionAbout(language))
        SettingsGroupContainer {
            SettingsRowItem(
                icon = Icons.Outlined.Info,
                title = if (language == AppLanguage.RUSSIAN) "О приложении Road Guide" else "About Road Guide",
                subtitle = "Version 1.0.0 • Build 100",
                onClick = { activeDialog = SettingsDialogType.ABOUT },
                tag = "settings_about"
            )
        }

        if (currentUser != null) {
            Spacer(modifier = Modifier.height(18.dp))

            // 7. SIGN OUT PILL BUTTON (only shown when signed in)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onSignOut)
                    .testTag("settings_auth_pill_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 13.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = FigmaPrimaryGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (language == AppLanguage.RUSSIAN) "Выйти из аккаунта" else "Sign Out",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FigmaPrimaryGreen
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // ==================== FUNCTIONAL DIALOGS ====================
    when (activeDialog) {
        SettingsDialogType.PRIVACY_ZONES -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogType.NONE },
                title = { Text(if (language == AppLanguage.RUSSIAN) "Приватные зоны" else "Privacy Zones", fontWeight = FontWeight.Bold) },
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (language == AppLanguage.RUSSIAN) "Маскировать координаты в радиусе 150 м от старта" else "Exclude 150m radius around home/origin points",
                            modifier = Modifier.weight(1f),
                            fontSize = 14.sp
                        )
                        Switch(
                            checked = privacyZoneEnabled,
                            onCheckedChange = onPrivacyZoneChange,
                            colors = SwitchDefaults.colors(checkedTrackColor = FigmaMintContainer, checkedThumbColor = FigmaPrimaryGreen)
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = SettingsDialogType.NONE }) { Text("OK") } }
            )
        }
        SettingsDialogType.DATA_MANAGEMENT -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogType.NONE },
                title = { Text(if (language == AppLanguage.RUSSIAN) "Управление данными" else "Data Management", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (language == AppLanguage.RUSSIAN) {
                                "Вся история перемещений ($savedRoutesCount маршрутов) хранится локально на устройстве в защищённой базе Room."
                            } else {
                                "All movement history ($savedRoutesCount routes) is stored locally on your device in Room database."
                            },
                            fontSize = 14.sp
                        )
                        if (savedRoutesCount > 0) {
                            OutlinedButton(
                                onClick = {
                                    onClearAllRoutes()
                                    activeDialog = SettingsDialogType.NONE
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandOrange),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (language == AppLanguage.RUSSIAN) "Очистить всю историю" else "Clear All Saved History")
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = SettingsDialogType.NONE }) { Text("OK") } }
            )
        }
        SettingsDialogType.DATA_RETENTION -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogType.NONE },
                title = { Text(if (language == AppLanguage.RUSSIAN) "Срок хранения данных" else "Data Retention", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7, 30, 90, 365).forEach { days ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (dataRetentionDays == days) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                    onDataRetentionChange(days)
                                    activeDialog = SettingsDialogType.NONE
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("$days ${if (language == AppLanguage.RUSSIAN) "дней" else "days"}", fontWeight = FontWeight.Medium)
                                    if (dataRetentionDays == days) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = SettingsDialogType.NONE }) { Text("Close") } }
            )
        }
        SettingsDialogType.MAP_SETTINGS -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogType.NONE },
                title = { Text(if (language == AppLanguage.RUSSIAN) "Настройки карты" else "Map Settings", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MapTileProvider.values().forEach { provider ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (mapTileProvider == provider) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                    onMapTileProviderChange(provider)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(provider.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    if (mapTileProvider == provider) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onShowGreenZonesChange(!showGreenZones) }
                                .padding(vertical = 4.dp)
                                .testTag("settings_green_zones_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = AppStrings.greenZonesSettingTitle(language),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = AppStrings.greenZonesSettingDesc(language),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = showGreenZones,
                                onCheckedChange = onShowGreenZonesChange,
                                modifier = Modifier.testTag("settings_green_zones_switch"),
                                colors = SwitchDefaults.colors(checkedTrackColor = FigmaMintContainer, checkedThumbColor = FigmaPrimaryGreen)
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = SettingsDialogType.NONE }) { Text("Done") } }
            )
        }
        SettingsDialogType.TRACKING_SETTINGS -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogType.NONE },
                title = { Text(if (language == AppLanguage.RUSSIAN) "Настройки трекинга" else "Tracking Settings", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (language == AppLanguage.RUSSIAN) "Автозапись перемещений" else "Timeline Auto-Tracking", fontSize = 14.sp)
                            Switch(
                                checked = trackingState.isTimelineActive,
                                onCheckedChange = { onToggleTrackingActive() },
                                colors = SwitchDefaults.colors(checkedTrackColor = FigmaMintContainer, checkedThumbColor = FigmaPrimaryGreen)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(AppStrings.gpsSimulation(language), fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Switch(
                                checked = trackingState.isSimulationActive,
                                onCheckedChange = onToggleSimulationMode,
                                colors = SwitchDefaults.colors(checkedTrackColor = FigmaMintContainer, checkedThumbColor = FigmaPrimaryGreen)
                            )
                        }
                        HorizontalDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (language == AppLanguage.RUSSIAN) {
                                    "Фоновый сервис: " + if (isBackgroundServiceRunning) "Активен" else "Ожидание GPS"
                                } else {
                                    "Background Service: " + if (isBackgroundServiceRunning) "Running" else "Waiting for GPS"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (language == AppLanguage.RUSSIAN) {
                                    "Доступ к геолокации в фоне: " + if (hasBackgroundPermission) "Разрешён всегда" else "Требуется «Разрешать всегда»"
                                } else {
                                    "Background Location: " + if (hasBackgroundPermission) "Allowed all the time" else "Allow all the time recommended"
                                },
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!hasBackgroundPermission) {
                                OutlinedButton(
                                    onClick = onRequestBackgroundLocation,
                                    modifier = Modifier.fillMaxWidth().testTag("settings_grant_bg_location")
                                ) {
                                    Text(
                                        if (language == AppLanguage.RUSSIAN) "Разрешить геолокацию всегда" else "Allow Background Location",
                                        fontSize = 13.sp
                                    )
                                }
                            }
                            if (!isBatteryUnrestricted) {
                                OutlinedButton(
                                    onClick = onOpenBatterySettings,
                                    modifier = Modifier.fillMaxWidth().testTag("settings_battery_optimization")
                                ) {
                                    Text(
                                        if (language == AppLanguage.RUSSIAN) "Отключить экономию батареи для Road Guide" else "Unrestricted Battery Usage",
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = SettingsDialogType.NONE }) { Text("OK") } }
            )
        }
        SettingsDialogType.NOTIFICATIONS -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogType.NONE },
                title = { Text(AppStrings.alertsTitle(language), fontWeight = FontWeight.Bold) },
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (language == AppLanguage.RUSSIAN) "Предупреждать о высоком PM2.5 и NO₂" else "Notify on elevated PM2.5 & NO₂ levels",
                            modifier = Modifier.weight(1f),
                            fontSize = 14.sp
                        )
                        Switch(
                            checked = ecoAlertsEnabled,
                            onCheckedChange = { onUpdateUnitsAndAlerts(useMetricUnits, it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = FigmaMintContainer, checkedThumbColor = FigmaPrimaryGreen)
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = SettingsDialogType.NONE }) { Text("OK") } }
            )
        }
        SettingsDialogType.UNITS -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogType.NONE },
                title = { Text(if (language == AppLanguage.RUSSIAN) "Единицы измерения" else "Units", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            true to (if (language == AppLanguage.RUSSIAN) "Метрическая (км, м/с, °C)" else "Metric (km, m/s, °C)"),
                            false to (if (language == AppLanguage.RUSSIAN) "Имперская (мили, °F)" else "Imperial (mi, °F)")
                        ).forEach { (metric, label) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (useMetricUnits == metric) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                    onUpdateUnitsAndAlerts(metric, ecoAlertsEnabled)
                                    activeDialog = SettingsDialogType.NONE
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    if (useMetricUnits == metric) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = SettingsDialogType.NONE }) { Text("OK") } }
            )
        }
        SettingsDialogType.LANGUAGE_AND_THEME -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogType.NONE },
                title = { Text("${AppStrings.languageTitle(language)} & ${AppStrings.themeTitle(language)}", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AppLanguage.values().forEach { lang ->
                                FilterChip(
                                    selected = language == lang,
                                    onClick = { onLanguageChange(lang) },
                                    label = { Text("${lang.flag} ${lang.title}", fontSize = 13.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                        HorizontalDivider()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FilterChip(
                                selected = themeMode == AppThemeMode.LIGHT,
                                onClick = { onThemeModeChange(AppThemeMode.LIGHT) },
                                leadingIcon = { Icon(Icons.Default.LightMode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Light") },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = themeMode == AppThemeMode.DARK,
                                onClick = { onThemeModeChange(AppThemeMode.DARK) },
                                leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Dark") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = SettingsDialogType.NONE }) { Text("Done") } }
            )
        }
        SettingsDialogType.ABOUT -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogType.NONE },
                title = { Text("Road Guide v1.0.0", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = if (language == AppLanguage.RUSSIAN) {
                            "Персональный эко-навигатор и монитор качества воздуха.\n\nИсточники данных:\n• Карты: OpenStreetMap & CartoDB\n• Воздух: CAMS Copernicus Atmospheric Model\n• Погода: Open-Meteo API\n• Трекинг: локальный GPS + Room DB"
                        } else {
                            "Personal eco navigator & real-time environmental monitor.\n\nOpen-source telemetry:\n• Maps: OpenStreetMap & CartoDB\n• Air Quality: CAMS Copernicus Atmospheric Model\n• Weather: Open-Meteo API\n• Storage: 100% local GPS & Room DB"
                        },
                        fontSize = 13.5.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { activeDialog = SettingsDialogType.NONE },
                        colors = ButtonDefaults.buttonColors(containerColor = FigmaPrimaryGreen)
                    ) { Text("OK", color = Color.White) }
                }
            )
        }
        SettingsDialogType.NONE -> {}
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        fontSize = 15.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
    )
}

@Composable
private fun SettingsGroupContainer(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun SettingsRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(23.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = FigmaDividerColor,
        modifier = Modifier.padding(start = 52.dp, end = 16.dp)
    )
}
