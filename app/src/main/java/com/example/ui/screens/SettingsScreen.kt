package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.alarm.AlarmScheduler
import com.example.data.AlarmPreferences
import com.example.data.DismissalMission
import com.example.data.StartOfWeek
import com.example.data.ThemeMode
import com.example.data.VolumeButtonAction
import com.example.ui.components.GlassModalOverlay
import com.example.ui.components.GlowingToggleSwitch
import com.example.ui.components.PremiumElevatedCard
import com.example.ui.components.backdropBlurIf
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.voice.VoiceApiKeyStore
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: AlarmPreferences,
    onUpdatePreferences: ((AlarmPreferences) -> AlarmPreferences) -> Unit,
    onDeleteAllAlarms: () -> Unit,
    onAddSampleAlarms: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showClearConfirm by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val exactAlarmGranted = remember(refreshKey) { AlarmScheduler.canScheduleExactAlarms(context) }
    val notificationGranted = remember(refreshKey) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val batteryUnrestricted = remember(refreshKey) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "title") {
                Text(
                    text = "सेटिंग्स",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
            }

            item(key = "voice_gemini_key") {
                GeminiApiKeyCard(context = context)
            }

            item(key = "permissions") {
                SettingsGroupCard(title = "अनुमतियाँ", icon = Icons.Rounded.Security) {
                    PermissionStatusRow(
                        title = "सटीक अलार्म",
                        granted = exactAlarmGranted,
                        actionLabel = "चालू करें",
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    )
                                }
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    PermissionStatusRow(
                        title = "सूचनाएँ",
                        granted = notificationGranted,
                        actionLabel = "चालू करें",
                        onAction = onRequestNotificationPermission
                    )
                    Spacer(Modifier.height(6.dp))
                    PermissionStatusRow(
                        title = "बैटरी छूट",
                        granted = batteryUnrestricted,
                        actionLabel = "सेटिंग्स",
                        onAction = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                    )
                }
            }

            item(key = "display") {
                SettingsGroupCard(title = "डिस्प्ले", icon = Icons.Rounded.Palette) {
                    Text("थीम", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onUpdatePreferences { it.copy(themeMode = mode) } },
                                label = { Text(mode.labelHi) },
                                shape = CircleShape,
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SettingsSwitchRow(
                        title = "24-घंटे प्रारूप",
                        checked = preferences.use24HourFormat,
                        onCheckedChange = { checked -> onUpdatePreferences { it.copy(use24HourFormat = checked) } }
                    )
                    SettingsSwitchRow(
                        title = "सक्रिय पहले",
                        checked = preferences.sortByEnabledFirst,
                        onCheckedChange = { checked -> onUpdatePreferences { it.copy(sortByEnabledFirst = checked) } }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("सप्ताह का पहला दिन", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StartOfWeek.entries.forEach { day ->
                            FilterChip(
                                selected = preferences.startOfWeek == day,
                                onClick = { onUpdatePreferences { it.copy(startOfWeek = day) } },
                                label = { Text(day.labelHi) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            item(key = "buttons") {
                SettingsGroupCard(title = "बटन व जेस्चर", icon = Icons.Rounded.VolumeUp) {
                    Text("वॉल्यूम बटन", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VolumeButtonAction.entries.forEach { act ->
                            FilterChip(
                                selected = preferences.volumeButtonAction == act,
                                onClick = { onUpdatePreferences { it.copy(volumeButtonAction = act) } },
                                label = { Text(act.labelHi) },
                                shape = CircleShape
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    SettingsSwitchRow(
                        title = "फ़ोन पलटने पर स्नूज़",
                        checked = preferences.flipToSnooze,
                        onCheckedChange = { checked -> onUpdatePreferences { it.copy(flipToSnooze = checked) } }
                    )
                }
            }

            item(key = "upcoming") {
                SettingsGroupCard(title = "आगामी सूचना", icon = Icons.Rounded.Notifications) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "बंद", 30 to "30म", 60 to "1 घं", 120 to "2 घं").forEach { (min, label) ->
                            FilterChip(
                                selected = preferences.upcomingNotificationMinutes == min,
                                onClick = { onUpdatePreferences { it.copy(upcomingNotificationMinutes = min) } },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            item(key = "defaults") {
                SettingsGroupCard(title = "डिफ़ॉल्ट", icon = Icons.Rounded.Snooze) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("वॉल्यूम", style = MaterialTheme.typography.labelLarge)
                        Text("${preferences.defaultVolumePercent}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = preferences.defaultVolumePercent.toFloat(),
                        onValueChange = { v -> onUpdatePreferences { it.copy(defaultVolumePercent = v.roundToInt()) } },
                        valueRange = 10f..100f
                    )
                    Text("स्नूज़", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(3, 5, 10, 15, 20).forEach { min ->
                            FilterChip(
                                selected = preferences.defaultSnoozeMinutes == min,
                                onClick = { onUpdatePreferences { it.copy(defaultSnoozeMinutes = min) } },
                                label = { Text("${min}म") },
                                shape = CircleShape
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("चैलेंज", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DismissalMission.entries.forEach { mission ->
                            FilterChip(
                                selected = preferences.defaultMission == mission,
                                onClick = { onUpdatePreferences { it.copy(defaultMission = mission) } },
                                label = { Text(mission.labelHi) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            item(key = "data") {
                SettingsGroupCard(title = "डेटा", icon = Icons.Rounded.Schedule) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onAddSampleAlarms,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).testTag("settings_add_samples_btn")
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("सैंपल")
                        }
                        OutlinedButton(
                            onClick = { showClearConfirm = true },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).testTag("settings_clear_all_btn")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(4.dp))
                            Text("सब हटाएँ", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Frosted Glass Clear Confirmation Modal
        if (showClearConfirm) {
            GlassModalOverlay(onDismissRequest = { showClearConfirm = false }) {
                Text("सभी अलार्म हटाएँ?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showClearConfirm = false }) { Text("रद्द") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onDeleteAllAlarms()
                            showClearConfirm = false
                        },
                        shape = CircleShape
                    ) { Text("हटाएँ") }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    PremiumElevatedCard(
        shape = RoundedCornerShape(24.dp),
        elevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        GlowingToggleSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (granted) StatusSuccess else StatusWarning,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge)
        }
        if (!granted) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        } else {
            Text("सक्रिय", style = MaterialTheme.typography.labelMedium, color = StatusSuccess)
        }
    }
}

@Composable
private fun GeminiApiKeyCard(context: Context) {
    var apiKeyInput by remember { mutableStateOf(VoiceApiKeyStore.getApiKey(context)) }
    var hasSavedKey by remember { mutableStateOf(VoiceApiKeyStore.hasApiKey(context)) }
    var showKey by remember { mutableStateOf(false) }

    SettingsGroupCard(title = "Voice Alarm (Gemini API)", icon = Icons.Rounded.Key) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Gemini API Key",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = CircleShape,
                color = if (hasSavedKey) StatusSuccess.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = if (hasSavedKey) "Active" else "Offline Mode",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasSavedKey) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = apiKeyInput,
            onValueChange = { apiKeyInput = it },
            placeholder = { Text("AIza...") },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(
                    onClick = { showKey = !showKey },
                    modifier = Modifier.testTag("toggle_api_key_visibility")
                ) {
                    Icon(
                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showKey) "Hide key" else "Show key"
                    )
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gemini_api_key_input")
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val trimmed = apiKeyInput.trim()
                    if (trimmed.isNotEmpty()) {
                        VoiceApiKeyStore.saveApiKey(context, trimmed)
                        hasSavedKey = true
                    } else {
                        VoiceApiKeyStore.clearApiKey(context)
                        hasSavedKey = false
                    }
                },
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("save_gemini_key_btn")
            ) {
                Text("Save Key")
            }
            if (hasSavedKey || apiKeyInput.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        apiKeyInput = ""
                        VoiceApiKeyStore.clearApiKey(context)
                        hasSavedKey = false
                    },
                    shape = CircleShape,
                    modifier = Modifier.testTag("clear_gemini_key_btn")
                ) {
                    Text("Clear")
                }
            }
        }
    }
}
