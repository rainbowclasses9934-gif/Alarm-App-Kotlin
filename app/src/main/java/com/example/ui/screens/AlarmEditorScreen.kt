package com.example.ui.screens

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AlarmCategory
import com.example.data.AlarmItem
import com.example.data.AlarmPreferences
import com.example.data.DismissalMission
import com.example.data.MathDifficulty
import com.example.data.RepeatDay
import com.example.data.TimeUtils
import com.example.data.VibrationPattern
import kotlin.math.roundToInt

private val quickLabelSuggestions = listOf("सुबह उठना", "योग / जिम", "दवाई", "ऑफ़िस", "पढ़ाई", "प्रार्थना", "यात्रा")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlarmEditorScreen(
    initialAlarm: AlarmItem,
    preferences: AlarmPreferences,
    onSave: (AlarmItem) -> Unit,
    onCancel: () -> Unit,
    onDelete: (AlarmItem) -> Unit,
    onPreviewRinging: (AlarmItem) -> Unit,
    onPreviewRingtone: (String) -> Unit,
    onStopRingtonePreview: () -> Unit,
    onPreviewVibration: (VibrationPattern) -> Unit
) {
    BackHandler { onCancel() }

    val context = LocalContext.current
    var draft by remember(initialAlarm.id) { mutableStateOf(initialAlarm) }
    val timePickerState = rememberTimePickerState(
        initialHour = draft.hour,
        initialMinute = draft.minute,
        is24Hour = preferences.use24HourFormat
    )
    var useDialMode by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showRingtoneDialog by remember { mutableStateOf(false) }
    var isPlayingPreview by remember { mutableStateOf(false) }

    val customAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val displayName = resolveFileName(context, uri) ?: "कस्टम ऑडियो"
            draft = draft.copy(ringtoneUri = uri.toString(), ringtoneTitle = displayName)
        }
    }

    val currentDraft = draft.copy(hour = timePickerState.hour, minute = timePickerState.minute)
    val nextTriggerText = TimeUtils.formatCountdownHindi(TimeUtils.computeNextTriggerMillis(currentDraft))
    val orderedDays = remember(preferences.startOfWeek) { RepeatDay.orderedFrom(preferences.startOfWeek) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onCancel, modifier = Modifier.testTag("editor_cancel_button")) {
                    Icon(Icons.Rounded.Close, contentDescription = "रद्द करें")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (initialAlarm.id == 0) "नया अलार्म" else "अलार्म संपादित करें",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = nextTriggerText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Button(
                    onClick = { onSave(currentDraft) },
                    modifier = Modifier.testTag("editor_save_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("सहेजें")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Time Picker Card
                item {
                    EditorSectionCard(title = "समय चुनें", icon = Icons.Rounded.Alarm) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (useDialMode) {
                                TimePicker(state = timePickerState)
                            } else {
                                TimeInput(state = timePickerState)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { useDialMode = !useDialMode },
                                    modifier = Modifier.testTag("toggle_time_picker_mode")
                                ) {
                                    Text(if (useDialMode) "कीबोर्ड से लिखें" else "डायल घड़ी दिखाएँ")
                                }
                                TextButton(
                                    onClick = { onPreviewRinging(currentDraft) },
                                    modifier = Modifier.testTag("editor_preview_ringing")
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("पूर्वावलोकन")
                                }
                            }
                        }
                    }
                }

                // Label, Notes & Category
                item {
                    EditorSectionCard(title = "लेबल और श्रेणी", icon = Icons.Rounded.EditNote) {
                        OutlinedTextField(
                            value = draft.label,
                            onValueChange = { draft = draft.copy(label = it) },
                            label = { Text("अलार्म का नाम / लेबल") },
                            placeholder = { Text("जैसे: सुबह योग, दवाई, मीटिंग") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_label_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            quickLabelSuggestions.forEach { suggestion ->
                                FilterChip(
                                    selected = draft.label == suggestion,
                                    onClick = { draft = draft.copy(label = suggestion) },
                                    label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("श्रेणी (रंग टैग)", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AlarmCategory.entries.forEach { cat ->
                                val selected = draft.category == cat
                                val color = Color(cat.colorHex)
                                FilterChip(
                                    selected = selected,
                                    onClick = { draft = draft.copy(categoryName = cat.name) },
                                    label = { Text(cat.labelHi) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                        )
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = draft.notes,
                            onValueChange = { draft = draft.copy(notes = it) },
                            label = { Text("रिंगिंग नोट्स (वैकल्पिक)") },
                            placeholder = { Text("उठने पर स्क्रीन पर दिखने वाला संदेश") },
                            shape = RoundedCornerShape(14.dp),
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Repeat Schedule & Specific Date
                item {
                    EditorSectionCard(title = "दोहराने का समय और तारीख", icon = Icons.Rounded.CalendarMonth) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = draft.repeatDaysMask == 0 && draft.specificDateMillis == null,
                                onClick = { draft = draft.copy(repeatDaysMask = 0, specificDateMillis = null) },
                                label = { Text("एक बार") }
                            )
                            FilterChip(
                                selected = draft.repeatDaysMask == RepeatDay.EVERYDAY_MASK,
                                onClick = { draft = draft.copy(repeatDaysMask = RepeatDay.EVERYDAY_MASK, specificDateMillis = null) },
                                label = { Text("हर दिन") }
                            )
                            FilterChip(
                                selected = draft.repeatDaysMask == RepeatDay.WEEKDAYS_MASK,
                                onClick = { draft = draft.copy(repeatDaysMask = RepeatDay.WEEKDAYS_MASK, specificDateMillis = null) },
                                label = { Text("सोम-शुक्र") }
                            )
                            FilterChip(
                                selected = draft.repeatDaysMask == RepeatDay.WEEKENDS_MASK,
                                onClick = { draft = draft.copy(repeatDaysMask = RepeatDay.WEEKENDS_MASK, specificDateMillis = null) },
                                label = { Text("सप्ताहांत") }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            orderedDays.forEach { day ->
                                val selected = draft.isDaySelected(day)
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape
                                        )
                                        .clickable { draft = draft.toggleDay(day) }
                                        .testTag("editor_day_${day.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.shortHi,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = draft.specificDateMillis?.let { "तारीख: ${TimeUtils.formatDateHindi(it)}" } ?: "भविष्य की विशिष्ट तारीख चुनें",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.testTag("editor_date_picker_btn")) {
                                Text(if (draft.specificDateMillis != null) "बदलें" else "तारीख चुनें")
                            }
                        }
                    }
                }

                // Sound, Custom Audio & Volume
                item {
                    EditorSectionCard(title = "ध्वनि, रिंगटोन और वॉल्यूम", icon = Icons.Rounded.MusicNote) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { showRingtoneDialog = true }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("चयनित रिंगटोन", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = draft.ringtoneTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (isPlayingPreview) {
                                        onStopRingtonePreview()
                                        isPlayingPreview = false
                                    } else {
                                        onPreviewRingtone(draft.ringtoneUri)
                                        isPlayingPreview = true
                                    }
                                },
                                modifier = Modifier.testTag("editor_preview_sound_btn")
                            ) {
                                Icon(
                                    imageVector = if (isPlayingPreview) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = "रिंगटोन सुनें",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showRingtoneDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("सिस्टम टोन")
                            }
                            OutlinedButton(
                                onClick = { customAudioLauncher.launch(arrayOf("audio/*")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("editor_pick_audio_btn")
                            ) {
                                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("फ़ोन से गाना")
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("अलार्म वॉल्यूम", style = MaterialTheme.typography.titleSmall)
                            }
                            Text("${draft.volumePercent}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = draft.volumePercent.toFloat(),
                            onValueChange = { draft = draft.copy(volumePercent = it.roundToInt()) },
                            valueRange = 10f..100f
                        )

                        Spacer(Modifier.height(6.dp))
                        Text("धीरे-धीरे तेज़ वॉल्यूम (Fade-in)", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "बंद", 15 to "15 से.", 30 to "30 से.", 60 to "1 मि.", 120 to "2 मि.").forEach { (sec, label) ->
                                FilterChip(
                                    selected = draft.gradualVolumeSeconds == sec,
                                    onClick = { draft = draft.copy(gradualVolumeSeconds = sec) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                // Vibration & Pattern
                item {
                    EditorSectionCard(title = "वाइब्रेशन और पैटर्न", icon = Icons.Rounded.Vibration) {
                        ToggleSettingRow(
                            title = "अलार्म के साथ वाइब्रेट करें",
                            checked = draft.vibrationEnabled,
                            onCheckedChange = { draft = draft.copy(vibrationEnabled = it) }
                        )
                        if (draft.vibrationEnabled) {
                            Spacer(Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                VibrationPattern.entries.forEach { pat ->
                                    FilterChip(
                                        selected = draft.vibrationPattern == pat,
                                        onClick = {
                                            draft = draft.copy(vibrationPatternName = pat.name)
                                            onPreviewVibration(pat)
                                        },
                                        label = { Text(pat.labelHi) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Snooze Settings
                item {
                    EditorSectionCard(title = "स्नूज़ सेटिंग्स (Snooze)", icon = Icons.Rounded.Snooze) {
                        ToggleSettingRow(
                            title = "स्नूज़ की अनुमति दें",
                            checked = draft.snoozeEnabled,
                            onCheckedChange = { draft = draft.copy(snoozeEnabled = it) }
                        )
                        if (draft.snoozeEnabled) {
                            Spacer(Modifier.height(8.dp))
                            Text("स्नूज़ अंतराल", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(1, 3, 5, 10, 15, 20, 30).forEach { min ->
                                    FilterChip(
                                        selected = draft.snoozeMinutes == min,
                                        onClick = { draft = draft.copy(snoozeMinutes = min) },
                                        label = { Text("$min मि") }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("अधिकतम स्नूज़ संख्या", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(1 to "1 बार", 2 to "2 बार", 3 to "3 बार", 5 to "5 बार", 0 to "असीमित").forEach { (count, label) ->
                                    FilterChip(
                                        selected = draft.maxSnoozeCount == count,
                                        onClick = { draft = draft.copy(maxSnoozeCount = count) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Dismissal Mission
                item {
                    EditorSectionCard(title = "उठने का चैलेंज (बंद करने की विधि)", icon = Icons.Rounded.Psychology) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DismissalMission.entries.forEach { mission ->
                                val selected = draft.dismissalMission == mission
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { draft = draft.copy(dismissalMissionName = mission.name) }
                                        .testTag("editor_mission_${mission.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = selected, onClick = { draft = draft.copy(dismissalMissionName = mission.name) })
                                        Spacer(Modifier.width(6.dp))
                                        Column {
                                            Text(mission.labelHi, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(mission.descHi, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        if (draft.dismissalMission == DismissalMission.MATH) {
                            Spacer(Modifier.height(10.dp))
                            Text("कठिनाई स्तर", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MathDifficulty.entries.forEach { diff ->
                                    FilterChip(
                                        selected = draft.mathDifficulty == diff,
                                        onClick = { draft = draft.copy(mathDifficultyName = diff.name) },
                                        label = { Text(diff.labelHi) }
                                    )
                                }
                            }
                        }

                        if (draft.dismissalMission in listOf(DismissalMission.MATH, DismissalMission.SHAKE, DismissalMission.MEMORY)) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val caption = when (draft.dismissalMission) {
                                    DismissalMission.MATH -> "सवालों की संख्या: ${draft.missionCount}"
                                    DismissalMission.SHAKE -> "हिलाने की संख्या: ${draft.missionCount * 5} बार"
                                    else -> "टाइल्स की संख्या: ${(draft.missionCount + 2).coerceAtMost(6)}"
                                }
                                Text(caption, style = MaterialTheme.typography.titleSmall)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { if (draft.missionCount > 1) draft = draft.copy(missionCount = draft.missionCount - 1) }
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "कम करें")
                                    }
                                    Text("${draft.missionCount}", style = MaterialTheme.typography.titleMedium)
                                    IconButton(
                                        onClick = { if (draft.missionCount < 5) draft = draft.copy(missionCount = draft.missionCount + 1) }
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "बढ़ाएँ")
                                    }
                                }
                            }
                        }
                    }
                }

                // Extra Controls
                item {
                    EditorSectionCard(title = "स्मार्ट और अतिरिक्त विकल्प", icon = Icons.Rounded.Tune) {
                        ToggleSettingRow(
                            title = "बोलकर समय और लेबल बताएं (TTS)",
                            subtitle = "अलार्म बजने पर हिंदी आवाज़ में समय बोलेगा",
                            leadingIcon = Icons.Rounded.RecordVoiceOver,
                            checked = draft.speakTimeTts,
                            onCheckedChange = { draft = draft.copy(speakTimeTts = it) }
                        )
                        Spacer(Modifier.height(6.dp))
                        ToggleSettingRow(
                            title = "फ्लैशलाइट झपकाएँ",
                            subtitle = "गहरी नींद से जागने में सहायक",
                            leadingIcon = Icons.Rounded.FlashOn,
                            checked = draft.flashlightEnabled,
                            onCheckedChange = { draft = draft.copy(flashlightEnabled = it) }
                        )
                        Spacer(Modifier.height(6.dp))
                        ToggleSettingRow(
                            title = "वेक-अप जांच (5 मिनट बाद)",
                            subtitle = "बंद करने के 5 मिनट बाद दोबारा जांच सूचना",
                            checked = draft.wakeUpCheckEnabled,
                            onCheckedChange = { draft = draft.copy(wakeUpCheckEnabled = it) }
                        )
                        if (!draft.isRepeating) {
                            Spacer(Modifier.height(6.dp))
                            ToggleSettingRow(
                                title = "बजने के बाद ऑटो-हटाएँ",
                                subtitle = "केवल एक बार वाले अलार्म के लिए",
                                checked = draft.autoDeleteAfterRing,
                                onCheckedChange = { draft = draft.copy(autoDeleteAfterRing = it) }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("ऑटो-बंद समय (Auto-silence)", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1 to "1 मि", 5 to "5 मि", 10 to "10 मि", 15 to "15 मि", 30 to "30 मि", 0 to "कभी नहीं").forEach { (min, label) ->
                                FilterChip(
                                    selected = draft.autoDismissMinutes == min,
                                    onClick = { draft = draft.copy(autoDismissMinutes = min) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                // Delete Button (for existing alarms)
                if (initialAlarm.id > 0) {
                    item {
                        OutlinedButton(
                            onClick = { onDelete(initialAlarm) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("editor_delete_button")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text("यह अलार्म हटाएँ", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                item { Spacer(Modifier.height(32.dp)) }
            }
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = draft.specificDateMillis ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    draft = draft.copy(specificDateMillis = dateState.selectedDateMillis, repeatDaysMask = 0)
                    showDatePicker = false
                }) { Text("चुनें") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("रद्द करें") }
            }
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showRingtoneDialog) {
        val systemTones = remember { loadSystemAlarmTones(context) }
        AlertDialog(
            onDismissRequest = {
                onStopRingtonePreview()
                showRingtoneDialog = false
            },
            title = { Text("अलार्म रिंगटोन चुनें") },
            text = {
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(systemTones) { (title, uri) ->
                        val selected = draft.ringtoneUri == uri
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    draft = draft.copy(ringtoneUri = uri, ringtoneTitle = title)
                                    onPreviewRingtone(uri)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = {
                                draft = draft.copy(ringtoneUri = uri, ringtoneTitle = title)
                                onPreviewRingtone(uri)
                            })
                            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onStopRingtonePreview()
                    showRingtoneDialog = false
                }) { Text("हो गया") }
            }
        )
    }
}

@Composable
private fun EditorSectionCard(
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
private fun ToggleSettingRow(
    title: String,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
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
        Row(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun loadSystemAlarmTones(context: android.content.Context): List<Pair<String, String>> {
    val result = mutableListOf("डिफ़ॉल्ट अलार्म ध्वनि" to "")
    runCatching {
        val manager = RingtoneManager(context).apply { setType(RingtoneManager.TYPE_ALARM) }
        val cursor = manager.cursor
        while (cursor.moveToNext()) {
            val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
            val uri = manager.getRingtoneUri(cursor.position)?.toString() ?: continue
            result.add(title to uri)
        }
    }
    if (result.size == 1) {
        runCatching {
            val manager = RingtoneManager(context).apply { setType(RingtoneManager.TYPE_RINGTONE) }
            val cursor = manager.cursor
            var count = 0
            while (cursor.moveToNext() && count < 10) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                val uri = manager.getRingtoneUri(cursor.position)?.toString() ?: continue
                result.add(title to uri)
                count++
            }
        }
    }
    return result
}

private fun resolveFileName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
}
