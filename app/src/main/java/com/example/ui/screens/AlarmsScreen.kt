package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AlarmCategory
import com.example.data.AlarmItem
import com.example.data.AlarmPreferences
import com.example.data.DismissalMission
import com.example.data.RepeatDay
import com.example.data.TimeUtils
import com.example.ui.theme.ClockCardTime
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DawnCoral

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

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "प्रभात अलार्म",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = TimeUtils.formatDateHindi(nowMillis),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                showSearch = !showSearch
                                if (!showSearch) searchQuery = ""
                            },
                            modifier = Modifier.testTag("toggle_search_button")
                        ) {
                            Icon(
                                imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "अलार्म खोजें",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(
                            onClick = {
                                onPreviewAlarm(
                                    nextUpcoming?.first ?: AlarmItem(
                                        label = "टेस्ट अलार्म",
                                        dismissalMissionName = DismissalMission.MATH.name
                                    )
                                )
                            },
                            modifier = Modifier.testTag("test_ring_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = "अलार्म टेस्ट करें",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Search bar
            item {
                AnimatedVisibility(visible = showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("लेबल या नोट से खोजें...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                            .testTag("alarm_search_input")
                    )
                }
            }

            // Hero Next Alarm Countdown Card
            item {
                NextAlarmHeroCard(
                    nextAlarmPair = nextUpcoming,
                    use24Hour = preferences.use24HourFormat,
                    nowMillis = nowMillis,
                    onSkipNext = { nextUpcoming?.first?.let(onSkipNext) },
                    onPreview = {
                        onPreviewAlarm(
                            nextUpcoming?.first ?: AlarmItem(label = "सुबह का अलार्म")
                        )
                    }
                )
            }

            // Quick Alarm Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "त्वरित अलार्म (Quick)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val quickOptions = listOf(
                            10 to "+10 मि",
                            20 to "पॉवर नैप 20 मि",
                            30 to "+30 मि",
                            45 to "+45 मि",
                            60 to "+1 घंटा"
                        )
                        items(quickOptions) { (mins, title) ->
                            AssistChip(
                                onClick = { onQuickAlarm(mins, title) },
                                label = { Text(title, style = MaterialTheme.typography.labelLarge) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.AlarmAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                    leadingIconContentColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("quick_alarm_$mins")
                            )
                        }
                    }
                }
            }

            // Category Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("सभी (${alarms.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("filter_all")
                        )
                    }
                    items(AlarmCategory.entries) { cat ->
                        val count = alarms.count { it.category == cat }
                        if (count > 0 || selectedCategory == cat) {
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                label = { Text("${cat.labelHi} ($count)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(cat.colorHex).copy(alpha = 0.25f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.testTag("filter_${cat.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Alarm Cards or Empty State
            if (filteredAlarms.isEmpty()) {
                item {
                    EmptyAlarmsCard(onCreateNew = onCreateNew)
                }
            } else {
                items(filteredAlarms, key = { it.id }) { alarm ->
                    AlarmItemCard(
                        alarm = alarm,
                        preferences = preferences,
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
    val secondary = MaterialTheme.colorScheme.secondary

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            primary.copy(alpha = 0.16f),
                            secondary.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            // Subtle decorative sunrise arc drawn via Canvas
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.5f)
            ) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(DawnAmber, DawnCoral, Color.Transparent)),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.58f, -size.height * 0.15f),
                    size = Size(size.height * 1.4f, size.height * 1.4f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                drawCircle(
                    color = DawnAmber.copy(alpha = 0.14f),
                    radius = size.height * 0.55f,
                    center = Offset(size.width * 0.92f, size.height * 0.25f)
                )
            }

            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (nextAlarmPair != null) "अगला सक्रिय अलार्म" else "कोई सक्रिय अलार्म नहीं",
                        style = MaterialTheme.typography.labelLarge,
                        color = primary
                    )
                }

                Spacer(Modifier.height(8.dp))

                if (nextAlarmPair != null) {
                    val (alarm, triggerMillis) = nextAlarmPair
                    Text(
                        text = TimeUtils.formatCountdownHindi(triggerMillis, nowMillis),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${TimeUtils.formatTimeInline(alarm.hour, alarm.minute, use24Hour)} • ${alarm.label.ifBlank { "अलार्म" }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = onSkipNext,
                            modifier = Modifier.testTag("hero_skip_button")
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("अगला छोड़ें")
                        }
                        TextButton(
                            onClick = onPreview,
                            modifier = Modifier.testTag("hero_preview_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("टेस्ट करें")
                        }
                    }
                } else {
                    Text(
                        text = "आराम से सोएँ",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "नया अलार्म लगाने के लिए नीचे '+' बटन दबाएँ या त्वरित अलार्म चुनें।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AlarmItemCard(
    alarm: AlarmItem,
    preferences: AlarmPreferences,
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
    val (timeText, period) = TimeUtils.formatTime(alarm.hour, alarm.minute, preferences.use24HourFormat)
    val accentColor = Color(alarm.category.colorHex)
    val orderedDays = remember(preferences.startOfWeek) { RepeatDay.orderedFrom(preferences.startOfWeek) }
    val hasActiveSkip = alarm.isEnabled && alarm.skipNextOccurrenceMillis > nowMillis

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("alarm_card_${alarm.id}"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (alarm.isEnabled) {
                MaterialTheme.colorScheme.surfaceContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Column(modifier = Modifier.padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Time & Category Badge
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (alarm.isEnabled) accentColor else MaterialTheme.colorScheme.outline)
                        )
                        Text(
                            text = alarm.label.ifBlank { alarm.category.labelHi },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (alarm.isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = timeText,
                            style = ClockCardTime,
                            color = if (alarm.isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                        if (period.isNotEmpty()) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = period,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (alarm.isEnabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                    }
                }

                // Switch + overflow menu
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = alarm.isEnabled,
                        onCheckedChange = onToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("alarm_switch_${alarm.id}")
                    )
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("alarm_menu_${alarm.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "अधिक विकल्प",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("टेस्ट करें (बजाएँ)") },
                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onPreview()
                                }
                            )
                            if (alarm.isEnabled) {
                                DropdownMenuItem(
                                    text = { Text(if (hasActiveSkip) "छोड़ना रद्द करें" else "अगला एक बार छोड़ें") },
                                    leadingIcon = { Icon(Icons.Rounded.SkipNext, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        if (hasActiveSkip) onUndoSkip() else onSkipNext()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("कॉपी बनाएँ") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onDuplicate()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("हटाएँ", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Repeat day dots + schedule label
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 6.dp),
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
                                        if (selected && alarm.isEnabled) accentColor.copy(alpha = 0.24f)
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
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Active Feature Badges
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when (alarm.dismissalMission) {
                        DismissalMission.MATH -> FeatureIconBadge(Icons.Rounded.Calculate, "गणित चैलेंज", accentColor)
                        DismissalMission.SHAKE -> FeatureIconBadge(Icons.Rounded.Vibration, "शेक चैलेंज", accentColor)
                        DismissalMission.TYPING -> FeatureIconBadge(Icons.Rounded.Keyboard, "टाइपिंग चैलेंज", accentColor)
                        DismissalMission.MEMORY -> FeatureIconBadge(Icons.Rounded.Psychology, "मेमोरी चैलेंज", accentColor)
                        DismissalMission.NONE -> Unit
                    }
                    if (alarm.gradualVolumeSeconds > 0) {
                        FeatureIconBadge(Icons.Rounded.TrendingUp, "धीरे-धीरे वॉल्यूम", MaterialTheme.colorScheme.tertiary)
                    }
                    if (alarm.speakTimeTts) {
                        FeatureIconBadge(Icons.Rounded.RecordVoiceOver, "बोलकर समय", MaterialTheme.colorScheme.secondary)
                    }
                    if (alarm.flashlightEnabled) {
                        FeatureIconBadge(Icons.Rounded.FlashOn, "फ्लैशलाइट", DawnAmber)
                    }
                    if (alarm.snoozeEnabled) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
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
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(end = 6.dp)
                ) {
                    Text(
                        text = "अगली बार का अलार्म छोड़ा गया है",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    TextButton(onClick = onUndoSkip) {
                        Text("वापस चालू करें", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (alarm.isEnabled && !hasActiveSkip) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                    Text(
                        text = "${alarm.ringtoneTitle} • ${TimeUtils.formatCountdownHindi(TimeUtils.computeNextTriggerMillis(alarm, nowMillis), nowMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureIconBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color
) {
    Icon(
        imageVector = icon,
        contentDescription = description,
        tint = tint,
        modifier = Modifier.size(16.dp)
    )
}

@Composable
private fun EmptyAlarmsCard(onCreateNew: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_sleep_empty),
                contentDescription = "कोई अलार्म नहीं",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(140.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
            Text(
                text = "अभी कोई अलार्म नहीं है",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "अपनी सुबह को व्यवस्थित करने के लिए पहला अलार्म बनाएँ।",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = onCreateNew, modifier = Modifier.testTag("empty_create_alarm_btn")) {
                Icon(Icons.Rounded.AlarmAdd, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("नया अलार्म बनाएँ")
            }
        }
    }
}
