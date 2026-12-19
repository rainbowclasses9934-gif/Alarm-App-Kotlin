package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AlarmPreferences
import com.example.data.TimeUtils
import com.example.data.WorldCities
import com.example.ui.theme.ClockDisplayMedium
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.HorizonTeal
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClockBedtimeScreen(
    preferences: AlarmPreferences,
    onCreateBedtimeAlarm: (Int, Int, String) -> Unit,
    onUpdateWorldZones: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    var liveMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            liveMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    var targetWakeHour by remember { mutableIntStateOf(6) }
    var targetWakeMinute by remember { mutableIntStateOf(30) }
    var showCityPicker by remember { mutableStateOf(false) }

    val cal = remember(liveMillis) { Calendar.getInstance().apply { timeInMillis = liveMillis } }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    val second = cal.get(Calendar.SECOND)
    val (digitalTime, period) = TimeUtils.formatTime(hour, minute, preferences.use24HourFormat)

    val bedtimes = remember(targetWakeHour, targetWakeMinute) {
        TimeUtils.calculateBedtimesForWake(targetWakeHour, targetWakeMinute)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = "घड़ी और नींद चक्र",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Live Analog + Digital Clock Card
            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnalogClockCanvas(
                            hour = hour,
                            minute = minute,
                            second = second,
                            modifier = Modifier.size(168.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(text = digitalTime, style = ClockDisplayMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                text = ":${String.format(java.util.Locale.US, "%02d", second)}",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            if (period.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = period,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }
                        }
                        Text(
                            text = TimeUtils.formatDateHindi(liveMillis),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Sleep Cycle / Bedtime Calculator
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = HorizonTeal)
                            Text("नींद कैलकुलेटर (90-मिनट चक्र)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "यदि आप नीचे दिए गए समय पर जागना चाहते हैं, तो किस समय सोएँ?",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = {
                                    val c = Calendar.getInstance().apply {
                                        set(Calendar.HOUR_OF_DAY, targetWakeHour)
                                        set(Calendar.MINUTE, targetWakeMinute)
                                        add(Calendar.MINUTE, -15)
                                    }
                                    targetWakeHour = c.get(Calendar.HOUR_OF_DAY)
                                    targetWakeMinute = c.get(Calendar.MINUTE)
                                },
                                modifier = Modifier.testTag("bedtime_minus_btn")
                            ) { Icon(Icons.Rounded.Remove, contentDescription = "15 मिनट कम") }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("जागने का समय", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = TimeUtils.formatTimeInline(targetWakeHour, targetWakeMinute, preferences.use24HourFormat),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = DawnAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            IconButton(
                                onClick = {
                                    val c = Calendar.getInstance().apply {
                                        set(Calendar.HOUR_OF_DAY, targetWakeHour)
                                        set(Calendar.MINUTE, targetWakeMinute)
                                        add(Calendar.MINUTE, 15)
                                    }
                                    targetWakeHour = c.get(Calendar.HOUR_OF_DAY)
                                    targetWakeMinute = c.get(Calendar.MINUTE)
                                },
                                modifier = Modifier.testTag("bedtime_plus_btn")
                            ) { Icon(Icons.Rounded.Add, contentDescription = "15 मिनट ज़्यादा") }
                        }

                        Spacer(Modifier.height(12.dp))
                        val cycleLabels = listOf("9 घंटे (6 चक्र • सर्वोत्तम)", "7.5 घंटे (5 चक्र • आदर्श)", "6 घंटे (4 चक्र)", "4.5 घंटे (3 चक्र)")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            bedtimes.forEachIndexed { idx, (bh, bm) ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (idx <= 1) HorizonTeal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .clickable {
                                            onCreateBedtimeAlarm(bh, bm, "सोने का समय (Bedtime)")
                                        }
                                        .testTag("bedtime_slot_$idx")
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Text(
                                            text = TimeUtils.formatTimeInline(bh, bm, preferences.use24HourFormat),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (idx <= 1) HorizonTeal else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(cycleLabels[idx], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = { onCreateBedtimeAlarm(targetWakeHour, targetWakeMinute, "सुबह जागने का समय") },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.Rounded.AlarmAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("जागने का अलार्म बनाएँ")
                        }
                    }
                }
            }

            // World Clocks Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("विश्व घड़ी", style = MaterialTheme.typography.titleLarge)
                    }
                    OutlinedButton(
                        onClick = { showCityPicker = true },
                        modifier = Modifier.testTag("add_world_city_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("शहर जोड़ें")
                    }
                }
            }

            items(preferences.worldClockZoneIds, key = { it }) { zoneId ->
                val city = WorldCities.find(zoneId)
                val (zTime, zDate, zDiff) = TimeUtils.formatZoneTime(zoneId, preferences.use24HourFormat, liveMillis)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = city?.nameHi ?: zoneId.substringAfterLast("/"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$zDate • $zDiff",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = zTime,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (preferences.worldClockZoneIds.size > 1) {
                            IconButton(
                                onClick = {
                                    onUpdateWorldZones(preferences.worldClockZoneIds.filterNot { it == zoneId })
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "शहर हटाएँ",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCityPicker) {
        AlertDialog(
            onDismissRequest = { showCityPicker = false },
            title = { Text("विश्व घड़ी शहर चुनें") },
            text = {
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    items(WorldCities.all) { city ->
                        val selected = city.zoneId in preferences.worldClockZoneIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val next = if (selected) {
                                        preferences.worldClockZoneIds.filterNot { it == city.zoneId }
                                    } else {
                                        preferences.worldClockZoneIds + city.zoneId
                                    }
                                    onUpdateWorldZones(next)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = selected, onCheckedChange = { checked ->
                                val next = if (checked) {
                                    (preferences.worldClockZoneIds + city.zoneId).distinct()
                                } else {
                                    preferences.worldClockZoneIds.filterNot { it == city.zoneId }
                                }
                                onUpdateWorldZones(next)
                            })
                            Column {
                                Text(city.nameHi, style = MaterialTheme.typography.bodyLarge)
                                Text(city.countryHi, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCityPicker = false }) { Text("हो गया") }
            }
        )
    }
}

@Composable
private fun AnalogClockCanvas(
    hour: Int,
    minute: Int,
    second: Int,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val outline = MaterialTheme.colorScheme.outline

    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        // Outer ring
        drawCircle(
            color = outline.copy(alpha = 0.45f),
            radius = radius - 4.dp.toPx(),
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )

        // Hour ticks
        for (i in 0..11) {
            val angle = (i * 30.0 - 90.0) * (PI / 180.0)
            val isCardinal = i % 3 == 0
            val startR = radius - (if (isCardinal) 18.dp.toPx() else 12.dp.toPx())
            val endR = radius - 7.dp.toPx()
            drawLine(
                color = if (isCardinal) primary else outline,
                start = Offset(
                    center.x + (cos(angle) * startR).toFloat(),
                    center.y + (sin(angle) * startR).toFloat()
                ),
                end = Offset(
                    center.x + (cos(angle) * endR).toFloat(),
                    center.y + (sin(angle) * endR).toFloat()
                ),
                strokeWidth = if (isCardinal) 3.dp.toPx() else 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Hour hand
        val hourAngle = (((hour % 12) + minute / 60f) * 30f - 90f) * (PI / 180.0)
        drawLine(
            color = onSurface,
            start = center,
            end = Offset(
                center.x + (cos(hourAngle) * radius * 0.46f).toFloat(),
                center.y + (sin(hourAngle) * radius * 0.46f).toFloat()
            ),
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Minute hand
        val minuteAngle = ((minute + second / 60f) * 6f - 90f) * (PI / 180.0)
        drawLine(
            color = onSurface.copy(alpha = 0.9f),
            start = center,
            end = Offset(
                center.x + (cos(minuteAngle) * radius * 0.68f).toFloat(),
                center.y + (sin(minuteAngle) * radius * 0.68f).toFloat()
            ),
            strokeWidth = 3.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Second hand
        val secondAngle = (second * 6f - 90f) * (PI / 180.0)
        drawLine(
            color = secondary,
            start = center,
            end = Offset(
                center.x + (cos(secondAngle) * radius * 0.78f).toFloat(),
                center.y + (sin(secondAngle) * radius * 0.78f).toFloat()
            ),
            strokeWidth = 1.8.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Center pivot
        drawCircle(color = primary, radius = 5.dp.toPx(), center = center)
    }
}
