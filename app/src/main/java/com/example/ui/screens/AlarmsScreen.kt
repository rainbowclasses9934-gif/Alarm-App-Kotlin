package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.voice.VoiceAlarmActivity
import com.example.data.AlarmCategory
import com.example.data.AlarmItem
import com.example.data.AlarmPreferences
import com.example.data.DismissalMission
import com.example.data.RepeatDay
import com.example.data.TimeUtils
import com.example.ui.components.GlowingToggleSwitch
import com.example.ui.components.PremiumElevatedCard
import com.example.ui.theme.ClockCardTime

private val quickAlarmOptions = listOf(
    10 to "+10 मि",
    20 to "नैप 20 मि",
    30 to "+30 मि",
    45 to "+45 मि",
    60 to "+1 घं"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmsScreen(
    alarms: List<AlarmItem>,
    preferences: AlarmPreferences,
    nowMillis: Long,
    onToggleAlarm: (AlarmItem, Boolean) -> Unit,
    onEditAlarm: (AlarmItem) -> Unit,
    onDuplicateAlarm: (AlarmItem) -> Unit,
    onDeleteAlarm: (AlarmItem) -> Unit,
    onSkipNext: (AlarmItem) -> Unit,
    onUndoSkip: (AlarmItem) -> Unit,
    onQuickAlarm: (Int, String) -> Unit,
    onPreviewAlarm: (AlarmItem) -> Unit,
    onCreateNew: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf<AlarmCategory?>(null) }
    val context = LocalContext.current

    val nextUpcoming = remember(alarms, nowMillis) {
        alarms.filter { it.isEnabled }
            .map { it to TimeUtils.computeNextTriggerMillis(it, nowMillis) }
            .minByOrNull { it.second }
    }

    val filteredAlarms = remember(alarms, searchQuery, selectedCategory) {
        alarms.filter { alarm ->
            val matchCategory = selectedCategory == null || alarm.category == selectedCategory
            val matchQuery = searchQuery.isBlank() ||
                alarm.label.contains(searchQuery, ignoreCase = true) ||
                alarm.notes.contains(searchQuery, ignoreCase = true)
            matchCategory && matchQuery
        }
    }

    val orderedDays = remember(preferences.startOfWeek) {
        RepeatDay.orderedFrom(preferences.startOfWeek)
    }

    val dateLabel = remember(nowMillis) {
        TimeUtils.formatDateHindi(nowMillis)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // Single optimized LazyColumn — zero nested LazyRow / nested scrolling
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header", contentType = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Cm Alarm",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                context.startActivity(Intent(context, VoiceAlarmActivity::class.java))
                            },
                            modifier = Modifier.testTag("in_app_voice_alarm_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Voice Alarm",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                showSearch = !showSearch
                                if (!showSearch) searchQuery = ""
                            },
                            modifier = Modifier.testTag("toggle_search_button")
                        ) {
                            Icon(
                                imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "खोजें",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(
                            onClick = {
                                onPreviewAlarm(
                                    nextUpcoming?.first ?: AlarmItem(
                                        label = "Cm Alarm",
                                        dismissalMissionName = DismissalMission.MATH.name
                                    )
                                )
                            },
                            modifier = Modifier.testTag("test_ring_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = "टेस्ट",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item(key = "search", contentType = "search") {
                AnimatedVisibility(visible = showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("खोजें...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alarm_search_input")
                    )
                }
            }

            item(key = "hero", contentType = "hero") {
                NextAlarmHeroCard(
                    nextAlarmPair = nextUpcoming,
                    use24Hour = preferences.use24HourFormat,
                    nowMillis = nowMillis,
                    onSkipNext = { nextUpcoming?.first?.let(onSkipNext) },
                    onPreview = {
                        onPreviewAlarm(nextUpcoming?.first ?: AlarmItem(label = "Cm Alarm"))
                    }
                )
            }

            // Quick Alarm Chips via FlowRow (zero nested scrolling)
            item(key = "quick", contentType = "quick") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "त्वरित",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    quickAlarmOptions.forEach { (mins, title) ->
                        AssistChip(
                            onClick = { onQuickAlarm(mins, title) },
                            label = { Text(title, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(Icons.Rounded.AlarmAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                leadingIconContentColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("quick_alarm_$mins")
                        )
                    }
                }
            }

            // Category Filter Chips via FlowRow (zero nested scrolling)
            item(key = "filters", contentType = "filters") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("सभी ${alarms.size}") },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("filter_all")
                    )
                    AlarmCategory.entries.forEach { cat ->
                        val count = alarms.count { it.category == cat }
                        if (count > 0 || selectedCategory == cat) {
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                label = { Text("${cat.labelHi} $count") },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("filter_${cat.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (filteredAlarms.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    EmptyAlarmsCard(onCreateNew = onCreateNew)
                }
            } else {
                items(
                    items = filteredAlarms,
                    key = { it.id },
                    contentType = { "alarm_card" }
                ) { alarm ->
                    AlarmItemCard(
                        alarm = alarm,
                        orderedDays = orderedDays,
                        use24Hour = preferences.use24HourFormat,
                        nowMillis = nowMillis,
                        onToggle = { enabled -> onToggleAlarm(alarm, enabled) },
                        onClick = { onEditAlarm(alarm) },
                        onDuplicate = { onDuplicateAlarm(alarm) },
                        onDelete = { onDeleteAlarm(alarm) },
                        onSkipNext = { onSkipNext(alarm) },
                        onUndoSkip = { onUndoSkip(alarm) },
                        onPreview = { onPreviewAlarm(alarm) }
                    )
                }
            }
        }
    }
}

@Composable
private fun NextAlarmHeroCard(
    nextAlarmPair: Pair<AlarmItem, Long>?,
    use24Hour: Boolean,
    nowMillis: Long,
    onSkipNext: () -> Unit,
    onPreview: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val hasAlarm = nextAlarmPair != null

    PremiumElevatedCard(
        shape = RoundedCornerShape(22.dp),
        accentColor = primary,
        isActive = hasAlarm,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                Text(
                    text = if (hasAlarm) "अगला अलार्म" else "कोई सक्रिय अलार्म नहीं",
                    style = MaterialTheme.typography.labelLarge,
                    color = primary
                )
            }

            Spacer(Modifier.height(6.dp))

            if (nextAlarmPair != null) {
                val (alarm, triggerMillis) = nextAlarmPair
                Text(
                    text = TimeUtils.formatCountdownHindi(triggerMillis, nowMillis),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${TimeUtils.formatTimeInline(alarm.hour, alarm.minute, use24Hour)} • ${alarm.label.ifBlank { "अलार्म" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onSkipNext, modifier = Modifier.testTag("hero_skip_button")) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("छोड़ें")
                    }
                    TextButton(onClick = onPreview, modifier = Modifier.testTag("hero_preview_button")) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("टेस्ट")
                    }
                }
            } else {
                Text(
                    text = "शांत नींद",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun AlarmItemCard(
    alarm: AlarmItem,
    orderedDays: List<RepeatDay>,
    use24Hour: Boolean,
    nowMillis: Long,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onSkipNext: () -> Unit,
    onUndoSkip: () -> Unit,
    onPreview: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val (timeText, period) = remember(alarm.hour, alarm.minute, use24Hour) {
        TimeUtils.formatTime(alarm.hour, alarm.minute, use24Hour)
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentColor = remember(alarm.categoryName, isDark) {
        if (isDark) Color(alarm.category.colorHex)
        else when (alarm.category) {
            AlarmCategory.GENERAL, AlarmCategory.MORNING -> Color(0xFF2563EB)
            AlarmCategory.WORK -> Color(0xFF0284C7)
            AlarmCategory.HEALTH -> Color(0xFF059669)
            AlarmCategory.STUDY -> Color(0xFF7C3AED)
            AlarmCategory.TRAVEL -> Color(0xFFDC2626)
        }
    }
    val hasActiveSkip = alarm.isEnabled && alarm.skipNextOccurrenceMillis > nowMillis

    PremiumElevatedCard(
        shape = RoundedCornerShape(22.dp),
        accentColor = accentColor,
        isActive = alarm.isEnabled,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alarm_card_${alarm.id}")
    ) {
        Column(modifier = Modifier.padding(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (alarm.isEnabled) accentColor else MaterialTheme.colorScheme.outline)
                        )
                        Text(
                            text = alarm.label.ifBlank { alarm.category.labelHi },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (alarm.isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = timeText,
                            style = ClockCardTime,
                            color = if (alarm.isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        )
                        if (period.isNotEmpty()) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = period,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (alarm.isEnabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlowingToggleSwitch(
                        checked = alarm.isEnabled,
                        onCheckedChange = onToggle,
                        activeColor = accentColor,
                        modifier = Modifier.testTag("alarm_switch_${alarm.id}")
                    )
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("alarm_menu_${alarm.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "विकल्प",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("टेस्ट") },
                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                                onClick = { menuExpanded = false; onPreview() }
                            )
                            if (alarm.isEnabled) {
                                DropdownMenuItem(
                                    text = { Text(if (hasActiveSkip) "चालू करें" else "एक बार छोड़ें") },
                                    leadingIcon = { Icon(Icons.Rounded.SkipNext, contentDescription = null) },
                                    onClick = { menuExpanded = false; if (hasActiveSkip) onUndoSkip() else onSkipNext() }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("कॉपी") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                onClick = { menuExpanded = false; onDuplicate() }
                            )
                            DropdownMenuItem(
                                text = { Text("हटाएँ", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menuExpanded = false; onDelete() }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (alarm.isRepeating) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        orderedDays.forEach { day ->
                            val selected = alarm.isDaySelected(day)
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected && alarm.isEnabled) accentColor.copy(alpha = 0.14f)
                                        else if (selected) MaterialTheme.colorScheme.surfaceContainerHighest
                                        else Color.Transparent
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = day.shortHi,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected && alarm.isEnabled) accentColor
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (selected) 0.9f else 0.45f)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = TimeUtils.formatRepeatSummaryHindi(alarm),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when (alarm.dismissalMission) {
                        DismissalMission.MATH -> Icon(Icons.Rounded.Calculate, "गणित", tint = accentColor, modifier = Modifier.size(16.dp))
                        DismissalMission.SHAKE -> Icon(Icons.Rounded.Vibration, "शेक", tint = accentColor, modifier = Modifier.size(16.dp))
                        DismissalMission.TYPING -> Icon(Icons.Rounded.Keyboard, "टाइप", tint = accentColor, modifier = Modifier.size(16.dp))
                        DismissalMission.MEMORY -> Icon(Icons.Rounded.Psychology, "मेमोरी", tint = accentColor, modifier = Modifier.size(16.dp))
                        DismissalMission.NONE -> Unit
                    }
                    if (alarm.gradualVolumeSeconds > 0) {
                        Icon(Icons.Rounded.TrendingUp, "फेड-इन", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                    }
                    if (alarm.speakTimeTts) {
                        Icon(Icons.Rounded.RecordVoiceOver, "बोलकर", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                    }
                    if (alarm.flashlightEnabled) {
                        Icon(Icons.Rounded.FlashOn, "फ्लैश", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }
                    if (alarm.snoozeEnabled) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(3.dp))
                                Text("${alarm.snoozeMinutes}म", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (hasActiveSkip) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(end = 6.dp, top = 4.dp)
                ) {
                    Text("अगला छोड़ा गया", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    TextButton(onClick = onUndoSkip) {
                        Text("चालू करें", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAlarmsCard(onCreateNew: () -> Unit) {
    PremiumElevatedCard(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_sleep_empty),
                contentDescription = "कोई अलार्म नहीं",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(132.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Text("कोई अलार्म नहीं", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onCreateNew, modifier = Modifier.testTag("empty_create_alarm_btn")) {
                Icon(Icons.Rounded.AlarmAdd, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("नया अलार्म")
            }
        }
    }
}
