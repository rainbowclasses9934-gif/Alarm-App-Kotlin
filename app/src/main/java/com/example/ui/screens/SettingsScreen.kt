package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.content.Context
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "सेटिंग्स",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // System Permissions Health Card
            item {
                SettingsGroupCard(title = "सिस्टम अनुमतियाँ और विश्वसनीयता", icon = Icons.Rounded.Security) {
                    PermissionStatusRow(
                        title = "सटीक अलार्म (Exact Alarm)",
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
                    Spacer(Modifier.height(8.dp))
                    PermissionStatusRow(
                        title = "अलार्म सूचनाएँ (Notifications)",
                        granted = notificationGranted,
                        actionLabel = "अनुमति दें",
                        onAction = onRequestNotificationPermission
                    )
                    Spacer(Modifier.height(8.dp))
                    PermissionStatusRow(
                        title = "बैटरी बचत से छूट",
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

            // Theme & Display
            item {
                SettingsGroupCard(title = "डिस्प्ले और समय प्रारूप", icon = Icons.Rounded.Palette) {
                    Text("ऐप थीम", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onUpdatePreferences { it.copy(themeMode = mode) } },
                                label = { Text(mode.labelHi) },
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    SettingsSwitchRow(
                        title = "24-घंटे का समय प्रारूप",
                        subtitle = if (preferences.use24HourFormat) "उदाहरण: 18:30" else "उदाहरण: 06:30 PM",
                        checked = preferences.use24HourFormat,
                        onCheckedChange = { checked -> onUpdatePreferences { it.copy(use24HourFormat = checked) } }
                    )
                    SettingsSwitchRow(
                        title = "सक्रिय अलार्म पहले दिखाएँ",
                        subtitle = "चालू अलार्म सूची में सबसे ऊपर रहेंगे",
                        checked = preferences.sortByEnabledFirst,
                        onCheckedChange = { checked -> onUpdatePreferences { it.copy(sortByEnabledFirst = checked) } }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("सप्ताह का पहला दिन", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StartOfWeek.entries.forEach { day ->
                            FilterChip(
                                selected = preferences.startOfWeek == day,
                                onClick = { onUpdatePreferences { it.copy(startOfWeek = day) } },
                                label = { Text(day.labelHi) }
                            )
                        }
                    }
                }
            }

            // Hardware Buttons & Gestures
            item {
                SettingsGroupCard(title = "बटन और जेस्चर नियंत्रण", icon = Icons.Rounded.VolumeUp) {
                    Text("वॉल्यूम बटन दबाने पर क्या हो?", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VolumeButtonAction.entries.forEach { act ->
                            FilterChip(
                                selected = preferences.volumeButtonAction == act,
                                onClick = { onUpdatePreferences { it.copy(volumeButtonAction = act) } },
                                label = { Text(act.labelHi) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SettingsSwitchRow(
                        title = "फ़ोन पलटने पर स्नूज़ (Flip to Snooze)",
                        subtitle = "अलार्म बजते समय फ़ोन उल्टा रखने पर स्नूज़ होगा",
                        checked = preferences.flipToSnooze,
                        onCheckedChange = { checked -> onUpdatePreferences { it.copy(flipToSnooze = checked) } }
                    )
                }
            }

            // Upcoming Notification
            item {
                SettingsGroupCard(title = "आगामी अलार्म सूचना", icon = Icons.Rounded.Notifications) {
                    Text("अलार्म बजने से कितनी देर पहले शांत सूचना दिखे?", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "बंद", 30 to "30 मिनट", 60 to "1 घंटा", 120 to "2 घंटे").forEach { (min, label) ->
                            FilterChip(
                                selected = preferences.upcomingNotificationMinutes == min,
                                onClick = { onUpdatePreferences { it.copy(upcomingNotificationMinutes = min) } },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // Default Values for New Alarms
            item {
                SettingsGroupCard(title = "नए अलार्म की डिफ़ॉल्ट सेटिंग्स", icon = Icons.Rounded.Snooze) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("डिफ़ॉल्ट वॉल्यूम", style = MaterialTheme.typography.titleSmall)
                        Text("${preferences.defaultVolumePercent}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = preferences.defaultVolumePercent.toFloat(),
                        onValueChange = { v -> onUpdatePreferences { it.copy(defaultVolumePercent = v.roundToInt()) } },
                        valueRange = 10f..100f
                    )

                    Text("डिफ़ॉल्ट स्नूज़ अवधि", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(3, 5, 10, 15, 20).forEach { min ->
                            FilterChip(
                                selected = preferences.defaultSnoozeMinutes == min,
                                onClick = { onUpdatePreferences { it.copy(defaultSnoozeMinutes = min) } },
                                label = { Text("$min मि") }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("डिफ़ॉल्ट बंद करने का चैलेंज", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DismissalMission.entries.forEach { mission ->
                            FilterChip(
                                selected = preferences.defaultMission == mission,
                                onClick = { onUpdatePreferences { it.copy(defaultMission = mission) } },
                                label = { Text(mission.labelHi) }
                            )
                        }
                    }
                }
            }

            // Data Management
            item {
                SettingsGroupCard(title = "डेटा प्रबंधन", icon = Icons.Rounded.Schedule) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onAddSampleAlarms,
                            modifier = Modifier.weight(1f).testTag("settings_add_samples_btn")
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("सैंपल जोड़ें")
                        }
                        OutlinedButton(
                            onClick = { showClearConfirm = true },
                            modifier = Modifier.weight(1f).testTag("settings_clear_all_btn")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(4.dp))
                            Text("सभी हटाएँ", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("सभी अलार्म हटाएँ?") },
            text = { Text("यह आपके सभी सहेजे गए अलार्म स्थायी रूप से हटा देगा।") },
            confirmButton = {
                Button(onClick = {
                    onDeleteAllAlarms()
                    showClearConfirm = false
                }) { Text("हटाएँ") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("रद्द करें") }
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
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
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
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
            Column {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = if (granted) "सक्रिय" else "ध्यान आवश्यक",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (granted) StatusSuccess else StatusWarning
                )
            }
        }
        if (!granted) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
