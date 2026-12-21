package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.components.GlowingToggleSwitch
import com.example.ui.components.PremiumElevatedCard
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.voice.AudioBeepSuppressor
import com.example.voice.VoiceAlarmActivity
import com.example.voice.VoiceAlarmParser
import com.example.voice.VoiceApiKeyStore
import com.example.voice.VoiceRecognizerIntents

@Composable
fun SmartScreen(
    onPauseSilentListener: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "smart_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                        ) {
                            Text(
                                text = "CM",
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                letterSpacing = (-0.8).sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column {
                            Text(
                                text = "स्मार्ट",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "CM Alarm • वॉइस कंट्रोल",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            onPauseSilentListener()
                            context.startActivity(Intent(context, VoiceAlarmActivity::class.java))
                        },
                        modifier = Modifier.testTag("smart_launch_orb_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "CM Alarm वॉइस अलार्म खोलें",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // 1. Expandable Gemini API Accordion Card (starts collapsed)
            item(key = "gemini_api_card") {
                SmartGeminiApiKeyCard()
            }

            // 2. Expandable Wake-Up Phrase Accordion Card (starts collapsed, toggle stays directly on header)
            item(key = "wake_phrase_card") {
                WakePhraseCard(onPauseSilentListener = onPauseSilentListener)
            }
        }
    }
}

@Composable
private fun AccordionSmartCard(
    title: String,
    icon: ImageVector,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    headerTestTag: String,
    trailingControl: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "chevron_rot"
    )

    PremiumElevatedCard(
        shape = RoundedCornerShape(22.dp),
        elevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact single-row header — tapping anywhere expands/collapses
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag(headerTestTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                trailingControl()
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "छोटा करें" else "खोलें",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(chevronRotation)
                )
            }

            if (expanded) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Column(modifier = Modifier.padding(16.dp)) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun SmartGeminiApiKeyCard() {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var apiKeyInput by remember { mutableStateOf(VoiceApiKeyStore.getApiKey(context)) }
    var hasSavedKey by remember { mutableStateOf(VoiceApiKeyStore.hasApiKey(context)) }
    var showKey by remember { mutableStateOf(false) }
    var savedStatus by remember { mutableStateOf<String?>(null) }

    AccordionSmartCard(
        title = "CM Alarm (Gemini API)",
        icon = Icons.Rounded.Key,
        expanded = expanded,
        onToggleExpand = { expanded = !expanded },
        headerTestTag = "gemini_card_header",
        trailingControl = {
            Surface(
                shape = CircleShape,
                color = if (hasSavedKey) StatusSuccess.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = if (hasSavedKey) "Active" else "Offline Mode",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (hasSavedKey) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    ) {
        Text(
            text = "Gemini API Key",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = apiKeyInput,
            onValueChange = {
                apiKeyInput = it
                savedStatus = null
            },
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
                    apiKeyInput = trimmed
                    if (trimmed.isNotEmpty()) {
                        VoiceApiKeyStore.saveApiKey(context, trimmed)
                        hasSavedKey = true
                        savedStatus = "API Key सेव हो गई"
                    } else {
                        VoiceApiKeyStore.clearApiKey(context)
                        hasSavedKey = false
                        savedStatus = "Offline Mode सक्रिय"
                    }
                },
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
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
                        savedStatus = "API Key हटा दी गई"
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("clear_gemini_key_btn")
                ) {
                    Text("Clear")
                }
            }
        }
        AnimatedVisibility(visible = savedStatus != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = if (hasSavedKey) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = savedStatus.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hasSavedKey) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Key खाली रखने पर भी बेसिक हिंदी/इंग्लिश Offline अलार्म काम करेगा।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WakePhraseCard(
    onPauseSilentListener: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val beepSuppressor = remember { AudioBeepSuppressor(context) }

    var expanded by remember { mutableStateOf(false) }
    var isEnabled by remember { mutableStateOf(VoiceApiKeyStore.isWakePhraseEnabled(context)) }
    var phraseInput by remember { mutableStateOf(VoiceApiKeyStore.getWakePhrase(context)) }
    var savedPhrase by remember { mutableStateOf(VoiceApiKeyStore.getWakePhrase(context)) }
    var isRecording by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsWarning by remember { mutableStateOf(false) }
    var recognizerRef by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun stopPhraseRecording() {
        runCatching {
            recognizerRef?.stopListening()
            recognizerRef?.cancel()
            recognizerRef?.destroy()
        }
        recognizerRef = null
        beepSuppressor.restore()
        isRecording = false
    }

    fun startPhraseRecording(offlineLanguage: String = "hi-IN", hasRetriedEn: Boolean = false) {
        onPauseSilentListener()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            statusMessage = "Speech सेवा उपलब्ध नहीं है"
            statusIsWarning = true
            return
        }
        stopPhraseRecording()
        val isOnline = VoiceAlarmParser.isNetworkAvailable(context)
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        recognizerRef = recognizer
        isRecording = true
        statusMessage = if (isOnline) "बोलिए… (जैसे: Hello CM Alarm)" else "बोलिए… (Offline)"
        statusIsWarning = false

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                beepSuppressor.restore()
                view.performHapticFeedback(
                    HapticFeedbackConstants.VIRTUAL_KEY,
                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                )
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                statusMessage = "प्रोसेस हो रहा है…"
            }

            override fun onError(error: Int) {
                if (!isOnline && !hasRetriedEn && VoiceRecognizerIntents.shouldRetryOfflineWithEnglish(error)) {
                    startPhraseRecording(offlineLanguage = "en-IN", hasRetriedEn = true)
                    return
                }
                stopPhraseRecording()
                statusMessage = "आवाज़ समझ नहीं आई, फिर से बोलें"
                statusIsWarning = true
            }

            override fun onResults(results: Bundle?) {
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                stopPhraseRecording()
                if (spoken.isNotEmpty()) {
                    phraseInput = spoken
                    savedPhrase = spoken
                    VoiceApiKeyStore.saveWakePhrase(context, spoken)
                    statusMessage = "सेव हुआ: \"$spoken\""
                    statusIsWarning = false
                } else {
                    statusMessage = "कुछ सुनाई नहीं दिया"
                    statusIsWarning = true
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    phraseInput = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = VoiceRecognizerIntents.build(
            isOnline = isOnline,
            offlineLanguage = offlineLanguage,
            silenceLengthMs = 2000L,
            maxResults = 1
        )
        beepSuppressor.mute()
        runCatching { recognizer.startListening(intent) }.onFailure {
            stopPhraseRecording()
            statusMessage = "माइक्रोफ़ोन शुरू नहीं हो पाया"
            statusIsWarning = true
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingAction?.invoke()
        } else {
            isEnabled = false
            VoiceApiKeyStore.setWakePhraseEnabled(context, false)
            statusMessage = "माइक्रोफ़ोन अनुमति आवश्यक है"
            statusIsWarning = true
        }
        pendingAction = null
    }

    fun ensureAudioPermission(onGranted: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onGranted()
        } else {
            pendingAction = onGranted
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopPhraseRecording()
        }
    }

    AccordionSmartCard(
        title = "Wake-Up Phrase (वॉइस एक्टिवेशन)",
        icon = Icons.Rounded.RecordVoiceOver,
        expanded = expanded,
        onToggleExpand = { expanded = !expanded },
        headerTestTag = "wake_phrase_card_header",
        trailingControl = {
            // Directly accessible ON/OFF switch on the collapsed header row
            GlowingToggleSwitch(
                checked = isEnabled,
                onCheckedChange = { checked ->
                    if (checked) {
                        ensureAudioPermission {
                            isEnabled = true
                            VoiceApiKeyStore.setWakePhraseEnabled(context, true)
                            statusMessage = "वॉइस एक्टिवेशन चालू है"
                            statusIsWarning = false
                        }
                    } else {
                        isEnabled = false
                        VoiceApiKeyStore.setWakePhraseEnabled(context, false)
                        onPauseSilentListener()
                        statusMessage = "वॉइस एक्टिवेशन बंद है"
                        statusIsWarning = false
                    }
                },
                modifier = Modifier.testTag("wake_phrase_toggle")
            )
        }
    ) {
        Text(
            text = "ऐप खुलने पर 15 सेकंड तक चुपचाप आपका नाम/फ्रेज़ सुनेगा। कहीं भी टच या स्क्रॉल करते ही बंद हो जाएगा।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = phraseInput,
                onValueChange = {
                    phraseInput = it
                    statusMessage = null
                },
                label = { Text("वॉइस फ्रेज़ (हिंदी या English)") },
                placeholder = { Text(VoiceApiKeyStore.DEFAULT_WAKE_PHRASE) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("wake_phrase_input")
            )
            FilledTonalIconButton(
                onClick = {
                    if (isRecording) {
                        stopPhraseRecording()
                        statusMessage = "रिकॉर्डिंग रोकी गई"
                        statusIsWarning = false
                    } else {
                        ensureAudioPermission { startPhraseRecording() }
                    }
                },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (isRecording) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (isRecording) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .size(52.dp)
                    .testTag("record_wake_phrase_icon_btn")
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = if (isRecording) "रोकें" else "बोलकर सेव करें"
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val cleaned = phraseInput.trim().ifEmpty { VoiceApiKeyStore.DEFAULT_WAKE_PHRASE }
                    phraseInput = cleaned
                    savedPhrase = cleaned
                    VoiceApiKeyStore.saveWakePhrase(context, cleaned)
                    statusMessage = "फ्रेज़ सेव हो गया: \"$cleaned\""
                    statusIsWarning = false
                },
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("save_wake_phrase_btn")
            ) {
                Text("Save Phrase")
            }
            OutlinedButton(
                onClick = {
                    if (isRecording) {
                        stopPhraseRecording()
                        statusMessage = "रिकॉर्डिंग रोकी गई"
                        statusIsWarning = false
                    } else {
                        ensureAudioPermission { startPhraseRecording() }
                    }
                },
                shape = CircleShape,
                border = BorderStroke(
                    1.dp,
                    if (isRecording) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (isRecording) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("record_wake_phrase_btn")
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isRecording) "रोकें" else "बोलकर सेव करें")
            }
        }

        AnimatedVisibility(visible = statusMessage != null) {
            Text(
                text = statusMessage.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = if (statusIsWarning) StatusWarning else StatusSuccess,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "सक्रिय: \"$savedPhrase\"",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (savedPhrase != VoiceApiKeyStore.DEFAULT_WAKE_PHRASE) {
                TextButton(
                    onClick = {
                        phraseInput = VoiceApiKeyStore.DEFAULT_WAKE_PHRASE
                        savedPhrase = VoiceApiKeyStore.DEFAULT_WAKE_PHRASE
                        VoiceApiKeyStore.saveWakePhrase(context, VoiceApiKeyStore.DEFAULT_WAKE_PHRASE)
                        statusMessage = "डिफ़ॉल्ट फ्रेज़ सेट किया गया"
                        statusIsWarning = false
                    },
                    modifier = Modifier.testTag("reset_wake_phrase_btn")
                ) {
                    Text("डिफ़ॉल्ट")
                }
            }
        }
        Text(
            text = "हिंदी और English दोनों में मैच करेगा (जैसे \"Hello CM Alarm\" ≈ \"हेलो सीएम अलार्म\")।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
        )
    }
}
