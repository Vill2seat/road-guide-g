package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserEntity
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.domain.AppThemeMode
import com.example.ui.theme.BrandIce
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMoveGreenDark
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandSignalLime
import java.util.Locale

enum class ProfileSubWindow {
    ACCOUNT,
    SETTINGS
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileDialog(
    currentUser: UserEntity?,
    totalSavedRoutesCount: Int,
    totalDistanceMeters: Long,
    currentLanguage: AppLanguage,
    currentThemeMode: AppThemeMode,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onSignIn: (email: String, pass: String, onError: (String) -> Unit) -> Unit,
    onSignUp: (name: String, email: String, pass: String, onError: (String) -> Unit) -> Unit,
    onSignOut: () -> Unit,
    onUpdateSettings: (metric: Boolean, alerts: Boolean) -> Unit,
    onDismiss: () -> Unit,
    useMetricUnits: Boolean = currentUser?.useMetricUnits ?: true
) {
    var subWindow by remember { mutableStateOf(ProfileSubWindow.ACCOUNT) }

    var selectedAuthTab by remember { mutableIntStateOf(0) }
    var nameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    LaunchedEffect(currentUser) {
        isLoading = false
        errorMessage = null
    }

    var metricUnits by remember(currentUser, useMetricUnits) { mutableStateOf(useMetricUnits) }
    var ecoAlerts by remember(currentUser) { mutableStateOf(currentUser?.ecoAlertsEnabled ?: true) }

    // Gesture back navigation inside dialog
    BackHandler {
        if (subWindow == ProfileSubWindow.SETTINGS) {
            subWindow = ProfileSubWindow.ACCOUNT
        } else {
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.testTag("profile_bottom_sheet")
    ) {
        AnimatedContent(
            targetState = subWindow,
            transitionSpec = {
                if (targetState == ProfileSubWindow.SETTINGS) {
                    slideInHorizontally { width -> width } togetherWith slideOutHorizontally { width -> -width }
                } else {
                    slideInHorizontally { width -> -width } togetherWith slideOutHorizontally { width -> width }
                }
            },
            label = "ProfileWindowTransition"
        ) { targetWindow ->
            when (targetWindow) {
                ProfileSubWindow.ACCOUNT -> {
                    // MAIN WINDOW: Authorization / User Profile at top, "Settings & Preferences" button below
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 36.dp)
                    ) {
                        // Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (currentUser != null) {
                                    if (currentLanguage == AppLanguage.RUSSIAN) "Профиль пользователя" else "User Profile"
                                } else {
                                    if (currentLanguage == AppLanguage.RUSSIAN) "Вход и регистрация" else "Sign In & Account"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_profile_button")) {
                                Icon(Icons.Default.Close, contentDescription = "Close")
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 1. TOP: AUTHORIZATION / PROFILE
                        if (currentUser != null) {
                            // Logged In Card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(BrandSignalLime)
                                            .border(2.dp, BrandMoveGreenDark, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = currentUser.name.take(2).uppercase(Locale.ROOT),
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = BrandMoveGreenDark
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(currentUser.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(currentUser.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(BrandMint.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceAround
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(AppStrings.historyTitle(currentLanguage), fontSize = 11.sp, color = BrandMoveGreenDark)
                                            Text("$totalSavedRoutesCount", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = BrandMoveGreenDark)
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(AppStrings.totalDistance(currentLanguage), fontSize = 11.sp, color = BrandMoveGreenDark)
                                            Text(
                                                text = AppStrings.distanceShort(currentLanguage, totalDistanceMeters.toInt(), useMetricUnits),
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BrandMoveGreenDark
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    OutlinedButton(
                                        onClick = onSignOut,
                                        modifier = Modifier.fillMaxWidth().testTag("sign_out_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandOrange)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = BrandOrange)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (currentLanguage == AppLanguage.RUSSIAN) "Выйти из аккаунта" else "Sign Out", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            // Guest Mode & Auth Forms Card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = BrandIce.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(BrandSignalLime),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = BrandMoveGreenDark, modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = if (currentLanguage == AppLanguage.RUSSIAN) "Гостевой режим" else "Guest Mode Active",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = BrandMoveGreenDark
                                        )
                                        Text(
                                            text = if (currentLanguage == AppLanguage.RUSSIAN) "Таймлайн записывается локально. Войдите для синхронизации." else "Timeline records locally on device. Sign in to sync.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BrandMoveGreenDark
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            TabRow(
                                selectedTabIndex = selectedAuthTab,
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = BrandMoveGreenDark,
                                modifier = Modifier.clip(RoundedCornerShape(14.dp))
                            ) {
                                Tab(
                                    selected = selectedAuthTab == 0,
                                    onClick = { selectedAuthTab = 0; errorMessage = null },
                                    text = {
                                        Text(
                                            text = if (currentLanguage == AppLanguage.RUSSIAN) "Вход" else "Sign In",
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_sign_in")
                                )
                                Tab(
                                    selected = selectedAuthTab == 1,
                                    onClick = { selectedAuthTab = 1; errorMessage = null },
                                    text = {
                                        Text(
                                            text = if (currentLanguage == AppLanguage.RUSSIAN) "Регистрация" else "Create Account",
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_sign_up")
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            AnimatedVisibility(visible = errorMessage != null) {
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFE5DC))
                                ) {
                                    Text(
                                        text = errorMessage ?: "",
                                        color = BrandOrange,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(10.dp),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (selectedAuthTab == 0) {
                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = { emailInput = it },
                                    label = { Text("Email") },
                                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text(if (currentLanguage == AppLanguage.RUSSIAN) "Пароль" else "Password") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Button(
                                    onClick = {
                                        errorMessage = null
                                        isLoading = true
                                        onSignIn(emailInput, passwordInput) { err ->
                                            isLoading = false
                                            errorMessage = err
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("auth_submit_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    enabled = !isLoading,
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandMoveGreenDark)
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                                    } else {
                                        Text(
                                            text = if (currentLanguage == AppLanguage.RUSSIAN) "Войти" else "Sign In",
                                            fontWeight = FontWeight.Bold,
                                            color = BrandSignalLime
                                        )
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = nameInput,
                                    onValueChange = { nameInput = it },
                                    label = { Text(if (currentLanguage == AppLanguage.RUSSIAN) "Имя" else "Full name") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("auth_name_input"),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = { emailInput = it },
                                    label = { Text("Email") },
                                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text(if (currentLanguage == AppLanguage.RUSSIAN) "Пароль (мин. 6 симв.)" else "Password (min 6 chars)") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = confirmPasswordInput,
                                    onValueChange = { confirmPasswordInput = it },
                                    label = { Text(if (currentLanguage == AppLanguage.RUSSIAN) "Повторите пароль" else "Confirm password") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier.fillMaxWidth().testTag("auth_confirm_password_input"),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Button(
                                    onClick = {
                                        if (passwordInput != confirmPasswordInput) {
                                            errorMessage = if (currentLanguage == AppLanguage.RUSSIAN) "Пароли не совпадают" else "Passwords do not match"
                                            return@Button
                                        }
                                        errorMessage = null
                                        isLoading = true
                                        onSignUp(nameInput, emailInput, passwordInput) { err ->
                                            isLoading = false
                                            errorMessage = err
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("auth_submit_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    enabled = !isLoading,
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandMoveGreenDark)
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                                    } else {
                                        Text(
                                            text = if (currentLanguage == AppLanguage.RUSSIAN) "Создать аккаунт" else "Create Account",
                                            fontWeight = FontWeight.Bold,
                                            color = BrandSignalLime
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // 2. BELOW AUTHORIZATION: CLICKABLE "SETTINGS & PREFERENCES" CARD OPENING DEDICATED WINDOW
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { subWindow = ProfileSubWindow.SETTINGS }
                                .testTag("open_settings_subwindow_button"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(BrandSignalLime),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = null,
                                            tint = BrandMoveGreenDark,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = AppStrings.settingsTitle(currentLanguage),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${currentLanguage.flag} ${currentLanguage.title} • ${if (currentThemeMode == AppThemeMode.DARK) "Move Green" else "Light"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Open Settings",
                                    tint = BrandMoveGreenDark,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }

                ProfileSubWindow.SETTINGS -> {
                    // SEPARATE DEDICATED SETTINGS WINDOW
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 36.dp)
                            .testTag("settings_dedicated_window")
                    ) {
                        // Header with Back Arrow and Close
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { subWindow = ProfileSubWindow.ACCOUNT },
                                    modifier = Modifier.testTag("settings_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = AppStrings.settingsTitle(currentLanguage),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Close")
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                // 1. LANGUAGE SELECTOR (5 Languages)
                                Text(
                                    text = AppStrings.languageTitle(currentLanguage),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    AppLanguage.values().forEach { lang ->
                                        val isSelected = currentLanguage == lang
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { onLanguageChange(lang) },
                                            label = { Text("${lang.flag} ${lang.title}", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BrandSignalLime,
                                                selectedLabelColor = BrandMoveGreenDark
                                            ),
                                            modifier = Modifier.testTag("lang_${lang.code}_chip")
                                        )
                                    }
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                                // 2. THEME SELECTOR
                                Text(
                                    text = AppStrings.themeTitle(currentLanguage),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = currentThemeMode == AppThemeMode.LIGHT,
                                        onClick = { onThemeModeChange(AppThemeMode.LIGHT) },
                                        leadingIcon = { Icon(Icons.Default.LightMode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Light", fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandMint,
                                            selectedLabelColor = BrandMoveGreenDark
                                        ),
                                        modifier = Modifier.weight(1f).testTag("theme_light_chip")
                                    )
                                    FilterChip(
                                        selected = currentThemeMode == AppThemeMode.DARK,
                                        onClick = { onThemeModeChange(AppThemeMode.DARK) },
                                        leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Move Green", fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandMoveGreenDark,
                                            selectedLabelColor = BrandSignalLime
                                        ),
                                        modifier = Modifier.weight(1f).testTag("theme_dark_chip")
                                    )
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                                // 3. METRIC UNITS TOGGLE
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(AppStrings.metricUnitsTitle(currentLanguage), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        Text("Kilometers & Celsius", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(
                                        checked = metricUnits,
                                        onCheckedChange = {
                                            metricUnits = it
                                            onUpdateSettings(it, ecoAlerts)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = BrandMoveGreenDark,
                                            checkedTrackColor = BrandSignalLime
                                        )
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // 4. ECO ALERTS TOGGLE
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(AppStrings.alertsTitle(currentLanguage), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        Text("Notify on elevated PM2.5 / Smog", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(
                                        checked = ecoAlerts,
                                        onCheckedChange = {
                                            ecoAlerts = it
                                            onUpdateSettings(metricUnits, it)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = BrandMoveGreenDark,
                                            checkedTrackColor = BrandSignalLime
                                        )
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // App Version & Credits
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Road Guide v1.0 • Eco Navigator",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Open-Source • OpenStreetMap & CAMS Telemetry",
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
