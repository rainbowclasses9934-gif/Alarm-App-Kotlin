package com.example.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.example.alarm.AlarmScheduler
import com.example.data.AlarmCategory
import com.example.data.AlarmDatabase
import com.example.data.AlarmItem
import com.example.data.PreferencesRepository
import com.example.data.TimeUtils
import com.example.ui.theme.OutfitFontFamily
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

private sealed class VoiceUiState {
    data object RequestingPermission : VoiceUiState()
    data class Listening(val partialText: String = "") : VoiceUiState()
    data class Processing(val transcript: String) : VoiceUiState()
    data class Success(val message: String, val badge: String) : VoiceUiState()
    data class Error(val message: String) : VoiceUiState()
}

class VoiceAlarmActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var silenceTimerJob: Job? = null
    private var autoCloseJob: Job? = null
    private var speechDetected = false
    private var isFinishingFlow = false

    private var uiState by mutableStateOf<VoiceUiState>(VoiceUiState.Listening())
    private var rmsLevel by mutableFloatStateOf(0f) // Normalized 0f..1f
    private var overlayAlpha by mutableFloatStateOf(1f)

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceListening()
        } else {
            uiState = VoiceUiState.Error("Microphone permission required")
            scheduleAutoClose(1900L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureTransparentWindow()

        tts = TextToSpeech(this, this)

        setContent {
            VoiceOrbOverlay(
                state = uiState,
                rmsLevel = rmsLevel,
                overlayAlpha = overlayAlpha,
                onOrbClick = {
                    when (uiState) {
                        is VoiceUiState.Listening -> finishSmoothly()
                        is VoiceUiState.Error -> startOrRequestPermission()
                        else -> Unit
                    }
                },
                onBackdropClick = { finishSmoothly() }
            )
        }

        startOrRequestPermission()
    }

    private fun configureTransparentWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.attributes = window.attributes.apply {
            dimAmount = 0.45f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = 38
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { window.setBackgroundBlurRadius(38) }
        }
    }

    private fun startOrRequestPermission() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startVoiceListening()
        } else {
            uiState = VoiceUiState.RequestingPermission
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startVoiceListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            uiState = VoiceUiState.Error("Speech service unavailable")
            scheduleAutoClose(2000L)
            return
        }

        speechDetected = false
        uiState = VoiceUiState.Listening("")
        resetSilenceTimeout()

        destroyRecognizer()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                // Crisp haptic tap right when microphone starts listening
                window.decorView.performHapticFeedback(
                    HapticFeedbackConstants.VIRTUAL_KEY,
                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                )
            }

            override fun onBeginningOfSpeech() {
                speechDetected = true
                silenceTimerJob?.cancel()
            }

            override fun onRmsChanged(rmsdB: Float) {
                // Android SpeechRecognizer typically reports roughly -2..10 dB
                val normalized = ((rmsdB + 2f) / 10f).coerceIn(0f, 1f)
                rmsLevel = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                rmsLevel = 0f
            }

            override fun onError(error: Int) {
                rmsLevel = 0f
                if (isFinishingFlow) return
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        if (!speechDetected) {
                            finishSmoothly()
                        } else {
                            uiState = VoiceUiState.Error("Didn't catch that")
                            scheduleAutoClose(1800L)
                        }
                    }
                    else -> {
                        uiState = VoiceUiState.Error("Try again")
                        scheduleAutoClose(1800L)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                silenceTimerJob?.cancel()
                rmsLevel = 0f
                val best = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (best.isEmpty()) {
                    finishSmoothly()
                } else {
                    handleFinalTranscript(best)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    speechDetected = true
                    silenceTimerJob?.cancel()
                    uiState = VoiceUiState.Listening(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        // Supports Hindi, English & Hinglish naturally with en-IN / hi-IN recognition hints
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
            putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("en-IN", "hi-IN", "en-US"))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }
        runCatching { recognizer.startListening(intent) }.onFailure {
            uiState = VoiceUiState.Error("Mic unavailable")
            scheduleAutoClose(1800L)
        }
    }

    private fun resetSilenceTimeout() {
        silenceTimerJob?.cancel()
        silenceTimerJob = lifecycleScope.launch {
            delay(5000L)
            if (!speechDetected && !isFinishingFlow) {
                destroyRecognizer()
                finishSmoothly()
            }
        }
    }

    private fun handleFinalTranscript(transcript: String) {
        uiState = VoiceUiState.Processing(transcript)
        destroyRecognizer()

        lifecycleScope.launch {
            val parsed = VoiceAlarmParser.parse(applicationContext, transcript)
            if (parsed == null) {
                val isHindi = VoiceAlarmParser.containsDevanagari(transcript)
                val errMsg = if (isHindi) "समय समझ नहीं आया" else "Time not recognized"
                uiState = VoiceUiState.Error(errMsg)
                speakAndClose(errMsg, if (isHindi) "hi" else "en")
                return@launch
            }

            val prefs = PreferencesRepository(applicationContext).preferences.first()
            val alarm = AlarmItem(
                hour = parsed.hour,
                minute = parsed.minute,
                label = parsed.label,
                isEnabled = true,
                categoryName = AlarmCategory.MORNING.name,
                volumePercent = prefs.defaultVolumePercent,
                gradualVolumeSeconds = prefs.defaultGradualSeconds,
                snoozeMinutes = prefs.defaultSnoozeMinutes,
                dismissalMissionName = prefs.defaultMission.name
            )
            val dao = AlarmDatabase.getInstance(applicationContext).alarmDao()
            val newId = dao.upsertAlarm(alarm).toInt()
            val saved = alarm.copy(id = newId)
            AlarmScheduler.scheduleAlarm(applicationContext, saved, prefs.upcomingNotificationMinutes)
            VoiceAlarmTileService.requestTileUpdate(applicationContext)

            val formattedTime = TimeUtils.formatTimeInline(parsed.hour, parsed.minute, prefs.use24HourFormat)
            val confirmText = if (parsed.language == "hi") {
                "अलार्म $formattedTime बजे सेट हो गया"
            } else {
                "Alarm set for $formattedTime"
            }
            val badge = if (parsed.source == ParseSource.GEMINI) "Gemini" else "Offline"
            uiState = VoiceUiState.Success(confirmText, badge)

            // Confirm via haptic success + calm matching-language TTS
            val confirmHaptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
            window.decorView.performHapticFeedback(confirmHaptic)
            speakAndClose(confirmText, parsed.language)
        }
    }

    override fun onInit(status: Int) {
        ttsReady = (status == TextToSpeech.SUCCESS)
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                runOnUiThread { finishSmoothly() }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                runOnUiThread { finishSmoothly() }
            }
        })
    }

    private fun speakAndClose(message: String, langCode: String) {
        val engine = tts
        if (ttsReady && engine != null) {
            val locale = if (langCode == "hi") Locale("hi", "IN") else Locale("en", "IN")
            val langResult = engine.setLanguage(locale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
            engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, "cm_voice_confirm")
            // Safety fallback in case TTS callback never fires
            scheduleAutoClose(4200L)
        } else {
            scheduleAutoClose(2000L)
        }
    }

    private fun scheduleAutoClose(delayMs: Long) {
        autoCloseJob?.cancel()
        autoCloseJob = lifecycleScope.launch {
            delay(delayMs)
            finishSmoothly()
        }
    }

    private fun finishSmoothly() {
        if (isFinishingFlow) return
        isFinishingFlow = true
        silenceTimerJob?.cancel()
        autoCloseJob?.cancel()
        destroyRecognizer()
        overlayAlpha = 0f
        lifecycleScope.launch {
            delay(220L)
            finish()
            overridePendingTransition(0, 0)
        }
    }

    private fun destroyRecognizer() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    override fun onDestroy() {
        silenceTimerJob?.cancel()
        autoCloseJob?.cancel()
        destroyRecognizer()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        super.onDestroy()
    }
}

@Composable
private fun VoiceOrbOverlay(
    state: VoiceUiState,
    rmsLevel: Float,
    overlayAlpha: Float,
    onOrbClick: () -> Unit,
    onBackdropClick: () -> Unit
) {
    val smoothedAlpha by animateFloatAsState(
        targetValue = overlayAlpha,
        animationSpec = tween(220),
        label = "overlay_fade"
    )
    val isListening = state is VoiceUiState.Listening
    val isSuccess = state is VoiceUiState.Success
    val isProcessing = state is VoiceUiState.Processing

    // Voice-reactive spring scale
    val targetScale = when (state) {
        is VoiceUiState.Listening -> 1f + (rmsLevel * 0.17f)
        is VoiceUiState.Processing -> 1.04f
        is VoiceUiState.Success -> 1.09f
        else -> 1f
    }
    val orbScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "orb_scale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "cm_orb_spin")
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isProcessing) 1400 else 3200,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_angle"
    )

    val ringColors = remember(state, rmsLevel > 0.35f) {
        when {
            isSuccess -> listOf(Color(0xFF10B981), Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFF10B981))
            state is VoiceUiState.Error -> listOf(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFEF4444))
            isListening && rmsLevel > 0.35f -> listOf(
                Color(0xFF38BDF8), Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFFFB347), Color(0xFF38BDF8)
            )
            else -> listOf(
                Color(0xFF4285F4), Color(0xFF9B72CB), Color(0xFFD96570), Color(0xFF38BDF8), Color(0xFF4285F4)
            )
        }
    }

    val cmTextBrush = remember(isSuccess) {
        if (isSuccess) {
            Brush.linearGradient(listOf(Color(0xFF6EE7B7), Color(0xFFFFFFFF), Color(0xFF7DD3FC)))
        } else {
            Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFB3D4FF), Color(0xFFE0B3FF)))
        }
    }

    val pillText = when (state) {
        VoiceUiState.RequestingPermission -> "Allow microphone…"
        is VoiceUiState.Listening -> state.partialText.ifBlank { "Listening…" }
        is VoiceUiState.Processing -> state.transcript
        is VoiceUiState.Success -> "${state.message}  •  ${state.badge}"
        is VoiceUiState.Error -> state.message
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(smoothedAlpha)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onBackdropClick
            )
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 44.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {} // absorb clicks on orb column
            )
        ) {
            // Compact Live Speech Transcript Pill
            Surface(
                shape = CircleShape,
                color = Color(0xCC0F172A),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier = Modifier
                    .widthIn(min = 120.dp, max = 300.dp)
                    .padding(horizontal = 20.dp)
                    .testTag("voice_transcript_pill")
            ) {
                AnimatedContent(
                    targetState = pillText,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                    label = "pill_text"
                ) { text ->
                    Text(
                        text = text,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }

            // Sleek Circular Floating "CM" Orb — NO clock or mic icons inside
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(124.dp)
                    .scale(orbScale)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOrbClick
                    )
                    .testTag("voice_cm_orb")
            ) {
                // Continuous rotating Gemini-inspired glowing multi-color gradient ring
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val glowStroke = (10f + rmsLevel * 12f).dp.toPx()
                    val crispStroke = (3.5f + rmsLevel * 2.5f).dp.toPx()
                    val sweep = Brush.sweepGradient(ringColors)

                    rotate(degrees = ringRotation) {
                        // Soft outer aura
                        drawCircle(
                            brush = sweep,
                            radius = size.minDimension / 2f - glowStroke / 2f,
                            alpha = 0.26f + (rmsLevel * 0.28f),
                            style = Stroke(width = glowStroke, cap = StrokeCap.Round)
                        )
                        // Sharp glowing ring border
                        drawCircle(
                            brush = sweep,
                            radius = size.minDimension / 2f - 10.dp.toPx(),
                            style = Stroke(width = crispStroke, cap = StrokeCap.Round)
                        )
                    }
                }

                // Deep sleek circular core with bold tight-kerned uppercase "CM"
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(Color(0xFF1A2544), Color(0xFF0B1020))
                            )
                        )
                ) {
                    Text(
                        text = "CM",
                        style = TextStyle(
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 36.sp,
                            letterSpacing = (-2.4).sp,
                            brush = cmTextBrush
                        )
                    )
                }
            }
        }
    }
}
