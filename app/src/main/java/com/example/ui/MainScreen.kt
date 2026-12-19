package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.backdropBlurIf
import com.example.ui.screens.AlarmEditorScreen
import com.example.ui.screens.AlarmsScreen
import com.example.ui.screens.ClockBedtimeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TimerStopwatchScreen

private sealed class MainTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Alarms : MainTab("alarms", "अलार्म", Icons.Rounded.Alarm, Icons.Outlined.Alarm)
    data object Clock : MainTab("clock", "घड़ी", Icons.Rounded.Bedtime, Icons.Outlined.Bedtime)
    data object Timer : MainTab("timer", "टाइमर", Icons.Rounded.Timer, Icons.Outlined.Timer)
    data object Settings : MainTab("settings", "सेटिंग्स", Icons.Rounded.Settings, Icons.Outlined.Settings)

    companion object {
        val all = listOf(Alarms, Clock, Timer, Settings)
    }
}

@Composable
fun MainScreen(
    viewModel: AlarmViewModel,
    onRequestNotificationPermission: () -> Unit
) {
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowMillis.collectAsStateWithLifecycle()
    val editingAlarm by viewModel.editingAlarm.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val stopwatchState by viewModel.stopwatchState.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentDest = navBackStack?.destination
    val isOnAlarmsTab = currentDest?.hierarchy?.any { it.route == MainTab.Alarms.route } == true
    val isEditorOpen = editingAlarm != null

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Main app content blurs smoothly ONLY while the glass Alarm Editor overlay is open
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .backdropBlurIf(isEditorOpen, radius = 20.dp)
        ) {
            val useRail = maxWidth >= 700.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                floatingActionButton = {
                    if (isOnAlarmsTab && !isEditorOpen) {
                        ExtendedFloatingActionButton(
                            onClick = { viewModel.openNewAlarmEditor() },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            text = { Text("नया अलार्म") },
                            modifier = Modifier.testTag("fab_add_alarm")
                        )
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            MainTab.all.forEach { tab ->
                                val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            MainTab.all.forEach { tab ->
                                val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = MainTab.Alarms.route,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(MainTab.Alarms.route) {
                            AlarmsScreen(
                                alarms = alarms,
                                preferences = preferences,
                                nowMillis = nowMillis,
                                onToggleAlarm = viewModel::toggleAlarm,
                                onEditAlarm = viewModel::openEditAlarm,
                                onDuplicateAlarm = viewModel::duplicateAlarm,
                                onDeleteAlarm = viewModel::deleteAlarm,
                                onSkipNext = viewModel::skipNextOccurrence,
                                onUndoSkip = viewModel::undoSkip,
                                onQuickAlarm = viewModel::addQuickAlarm,
                                onPreviewAlarm = viewModel::previewAlarmRinging,
                                onCreateNew = viewModel::openNewAlarmEditor
                            )
                        }
                        composable(MainTab.Clock.route) {
                            ClockBedtimeScreen(
                                preferences = preferences,
                                onCreateBedtimeAlarm = viewModel::openAlarmEditorWithTime,
                                onUpdateWorldZones = { zones ->
                                    viewModel.updatePreferences { it.copy(worldClockZoneIds = zones) }
                                }
                            )
                        }
                        composable(MainTab.Timer.route) {
                            TimerStopwatchScreen(
                                timerState = timerState,
                                stopwatchState = stopwatchState,
                                onSetTimerDuration = viewModel::setTimerDuration,
                                onStartTimer = viewModel::startOrResumeTimer,
                                onPauseTimer = viewModel::pauseTimer,
                                onResetTimer = viewModel::resetTimer,
                                onDismissTimerBanner = viewModel::dismissTimerBanner,
                                onToggleStopwatch = viewModel::toggleStopwatch,
                                onRecordLap = viewModel::recordLap,
                                onResetStopwatch = viewModel::resetStopwatch
                            )
                        }
                        composable(MainTab.Settings.route) {
                            SettingsScreen(
                                preferences = preferences,
                                onUpdatePreferences = viewModel::updatePreferences,
                                onDeleteAllAlarms = viewModel::deleteAllAlarms,
                                onAddSampleAlarms = viewModel::addSampleAlarms,
                                onRequestNotificationPermission = onRequestNotificationPermission
                            )
                        }
                    }
                }
            }
        }

        // Glassmorphic Alarm Editor overlay over frosted blurred background
        AnimatedVisibility(
            visible = isEditorOpen,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut()
        ) {
            editingAlarm?.let { alarm ->
                AlarmEditorScreen(
                    initialAlarm = alarm,
                    preferences = preferences,
                    onSave = viewModel::saveAlarm,
                    onCancel = viewModel::closeAlarmEditor,
                    onDelete = {
                        viewModel.deleteAlarm(it)
                        viewModel.closeAlarmEditor()
                    },
                    onPreviewRinging = viewModel::previewAlarmRinging,
                    onPreviewRingtone = viewModel::previewRingtone,
                    onStopRingtonePreview = viewModel::stopRingtonePreview,
                    onPreviewVibration = viewModel::previewVibration
                )
            }
        }
    }
}
