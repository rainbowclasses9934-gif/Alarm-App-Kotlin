package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.TimeUtils
import com.example.ui.StopwatchState
import com.example.ui.TimerState
import com.example.ui.theme.ClockDisplayMedium
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerStopwatchScreen(
    timerState: TimerState,
    stopwatchState: StopwatchState,
    onSetTimerDuration: (Long, String) -> Unit,
    onStartTimer: () -> Unit,
    onPauseTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onDismissTimerBanner: () -> Unit,
    onToggleStopwatch: () -> Unit,
    onRecordLap: () -> Unit,
    onResetStopwatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Timer, 1 = Stopwatch

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (selectedTab == 0) "काउंटर टाइमर" else "स्टॉपवॉच",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(12.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            modifier = Modifier.testTag("tab_timer")
                        ) { Text("टाइमर") }
                        SegmentedButton(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            modifier = Modifier.testTag("tab_stopwatch")
                        ) { Text("स्टॉपवॉच") }
                    }
                }
            }

            if (selectedTab == 0) {
                item {
                    AnimatedVisibility(visible = timerState.finishedBanner) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("टाइमर पूरा हो गया!", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                TextButton(onClick = onDismissTimerBanner) { Text("ठीक है") }
                            }
                        }
                    }
                }

                // Progress Ring
                item {
                    val progress = if (timerState.totalMs > 0) {
                        (timerState.remainingMs.toFloat() / timerState.totalMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val primary = MaterialTheme.colorScheme.primary
                    val track = MaterialTheme.colorScheme.surfaceContainerHighest

                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(230.dp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 12.dp.toPx()
                            drawArc(
                                color = track,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = primary,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = TimeUtils.formatDurationMs(timerState.remainingMs, showMillis = false),
                                style = ClockDisplayMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = timerState.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Quick presets & minute steppers
                if (!timerState.isRunning && !timerState.isPaused) {
                    item {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    1 to "1 मि",
                                    5 to "5 मि",
                                    10 to "10 मि",
                                    15 to "15 मि",
                                    25 to "पोमोडोरो 25 मि",
                                    30 to "30 मि"
                                ).forEach { (min, label) ->
                                    AssistChip(
                                        onClick = { onSetTimerDuration(min * 60_000L, label) },
                                        label = { Text(label) },
                                        modifier = Modifier.testTag("timer_preset_$min")
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        val next = (timerState.totalMs - 60_000L).coerceAtLeast(10_000L)
                                        onSetTimerDuration(next, "कस्टम टाइमर")
                                    }
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "1 मिनट कम")
                                    Spacer(Modifier.width(4.dp))
                                    Text("1 मि")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val next = (timerState.totalMs + 60_000L).coerceAtMost(6 * 3600_000L)
                                        onSetTimerDuration(next, "कस्टम टाइमर")
                                    }
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "1 मिनट जोड़ें")
                                    Spacer(Modifier.width(4.dp))
                                    Text("1 मि")
                                }
                            }
                        }
                    }
                }

                // Controls
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (timerState.isRunning || timerState.isPaused || timerState.remainingMs != timerState.totalMs) {
                            OutlinedButton(
                                onClick = onResetTimer,
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("timer_reset_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("रीसेट")
                            }
                        }
                        Button(
                            onClick = { if (timerState.isRunning) onPauseTimer() else onStartTimer() },
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("timer_start_pause_btn")
                        ) {
                            Icon(if (timerState.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    timerState.isRunning -> "रोकें"
                                    timerState.isPaused -> "जारी रखें"
                                    else -> "शुरू करें"
                                }
                            )
                        }
                    }
                }
            } else {
                // Stopwatch
                item {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 36.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = TimeUtils.formatDurationMs(stopwatchState.elapsedMs, showMillis = true),
                                style = ClockDisplayMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(18.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (stopwatchState.elapsedMs > 0L) {
                                    OutlinedButton(
                                        onClick = onResetStopwatch,
                                        modifier = Modifier.height(52.dp).testTag("stopwatch_reset_btn")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("रीसेट")
                                    }
                                    FilledTonalButton(
                                        onClick = onRecordLap,
                                        modifier = Modifier.height(52.dp).testTag("stopwatch_lap_btn")
                                    ) {
                                        Icon(Icons.Rounded.Flag, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("लैप")
                                    }
                                }
                                Button(
                                    onClick = onToggleStopwatch,
                                    modifier = Modifier.height(52.dp).testTag("stopwatch_start_pause_btn")
                                ) {
                                    Icon(if (stopwatchState.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (stopwatchState.isRunning) "रोकें" else "शुरू")
                                }
                            }
                        }
                    }
                }

                if (stopwatchState.laps.isNotEmpty()) {
                    val fastest = stopwatchState.laps.minOf { it.lapMs }
                    val slowest = stopwatchState.laps.maxOf { it.lapMs }
                    items(stopwatchState.laps, key = { it.index }) { lap ->
                        val color = when {
                            stopwatchState.laps.size < 2 -> MaterialTheme.colorScheme.onSurface
                            lap.lapMs == fastest -> StatusSuccess
                            lap.lapMs == slowest -> StatusError
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("लैप ${lap.index}", style = MaterialTheme.typography.titleSmall, color = color)
                                Text("+${TimeUtils.formatDurationMs(lap.lapMs, true)}", style = MaterialTheme.typography.bodyLarge, color = color, fontWeight = FontWeight.Medium)
                                Text(TimeUtils.formatDurationMs(lap.totalMs, true), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
