package com.example.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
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
import kotlin.math.PI
import kotlin.math.sin

private sealed class VoiceUiState {
    data object RequestingPermission : VoiceUiState()
    data class Listening(val partialText: String = "") : VoiceUiState()
    data class Processing(val transcript: String) : VoiceUiState()
    data class Success(val message: String, val badge: String) : VoiceUiState()
    data class Error(val message: String) : VoiceUiState()
}

class VoiceAlarmActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var beepSuppressor: AudioBeepSuppressor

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
        beepSuppressor = AudioBeepSuppressor(this)
        configureClearTransparentWindow()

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

    /**
     * 100% clear transparent window — NO background dim and NO blur,
     * leaving the underlying screen completely untouched and crystal clear.
     */
    private fun configureClearTransparentWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.attributes = window.attributes.apply {
            dimAmount = 0f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags = flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                blurBehindRadius = 0
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { window.setBackgroundBlurRadius(0) }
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
                // Restore system notification volume right after the beep window passes
                mainHandler.postDelayed({ beepSuppressor.restore() }, 180L)
                // Crisp haptic vibration right when microphone starts listening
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
                // Smoothly normalize typical SpeechRecognizer -2..10 dB range into 0..1
                val normalized = ((rmsdB + 2f) / 10f).coerceIn(0f, 1f)
                rmsLevel = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                rmsLevel = 0f
                beepSuppressor.mute()
            }

            override fun onError(error: Int) {
                rmsLevel = 0f
                beepSuppressor.restore()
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
                beepSuppressor.restore()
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

        // Supports Hindi, English & Hinglish with extended 2.5s silence thresholds for natural math commands
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
            putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("en-IN", "hi-IN", "en-US"))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        }
        beepSuppressor.mute()
        runCatching { recognizer.startListening(intent) }.onFailure {
            beepSuppressor.restore()
            uiState = VoiceUiState.Error("Mic unavailable")
            scheduleAutoClose(1800L)
        }
    }

    private fun resetSilenceTimeout() {
        silenceTimerJob?.cancel()
        silenceTimerJob = lifecycleScope.launch {
            delay(5500L)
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
            val outcome = VoiceAlarmParser.parse(applicationContext, transcript)
            val parsed = outcome.alarm
            if (parsed == null) {
                val isHindi = VoiceAlarmParser.containsDevanagari(transcript)
                val errText = if (isHindi) "समय समझ नहीं आया" else "Time not recognized"
                val displayMsg = if (outcome.statusBadge.startsWith("Offline (")) {
                    "$errText • ${outcome.statusBadge}"
                } else {
                    errText
                }
                uiState = VoiceUiState.Error(displayMsg)
                speakAndClose(errText, if (isHindi) "hi" else "en")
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

            val displayText = if (parsed.language == "hi") {
                formatHindiDisplayTime(parsed.hour, parsed.minute)
            } else {
                "Alarm set for ${formatEnglish12Hour(parsed.hour, parsed.minute)}"
            }
            val spokenText = if (parsed.language == "hi") {
                formatHindiSpokenConfirmation(parsed.hour, parsed.minute)
            } else {
                "Got it, your alarm is set for ${formatEnglish12Hour(parsed.hour, parsed.minute)}."
            }

            uiState = VoiceUiState.Success(displayText, outcome.statusBadge)

            val confirmHaptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
            window.decorView.performHapticFeedback(confirmHaptic)
            speakAndClose(spokenText, parsed.language)
        }
    }

    /**
     * Natural Hindi spoken confirmation with zero AM/PM and zero duplicate "बजे-बजे".
     */
    private fun formatHindiSpokenConfirmation(hour24: Int, minute: Int): String {
        val period = hindiTimeOfDay(hour24)
        val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
        return if (minute == 0) {
            "जी बिल्कुल, $period $hour12 बजे का अलार्म सेट कर दिया गया है।"
        } else {
            "जी बिल्कुल, $period $hour12 बजकर $minute मिनट का अलार्म सेट कर दिया गया है।"
        }
    }

    private fun formatHindiDisplayTime(hour24: Int, minute: Int): String {
        val period = hindiTimeOfDay(hour24)
        val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
        val minPadded = minute.toString().padStart(2, '0')
        return if (minute == 0) {
            "$period $hour12 बजे अलार्म सेट हुआ"
        } else {
            "$period $hour12:$minPadded अलार्म सेट हुआ"
        }
    }

    private fun hindiTimeOfDay(hour24: Int): String = when (hour24) {
        in 4..11 -> "सुबह"
        in 12..15 -> "दोपहर"
        in 16..19 -> "शाम"
        else -> "रात"
    }

    private fun formatEnglish12Hour(hour24: Int, minute: Int): String =
        TimeUtils.formatTimeInline(hour24, minute, use24Hour = false)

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
            val targetLocale = if (langCode == "hi") Locale("hi", "IN") else Locale("en", "IN")
            val langResult = engine.setLanguage(targetLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
            selectPreferredMaleVoice(engine, langCode)
            engine.setSpeechRate(0.95f)
            engine.setPitch(0.95f)
            engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, "cm_voice_confirm")
            // Safety fallback in case TTS callback never fires
            scheduleAutoClose(5200L)
        } else {
            scheduleAutoClose(2200L)
        }
    }

    /**
     * Queries available TTS voices to choose a crisp, natural-sounding male voice
     * for hi-IN / en-IN (preferring Google network male voices when installed).
     */
    private fun selectPreferredMaleVoice(engine: TextToSpeech, langCode: String) {
        runCatching {
            val voices = engine.voices ?: return@runCatching
            val preferredNames = if (langCode == "hi") {
                listOf("hi-in-x-hie-network", "hi-in-x-hid-network", "hi-in-x-hie-local", "hi-in-x-hid-local")
            } else {
                listOf("en-in-x-ene-network", "en-in-x-end-network", "en-in-x-ene-local", "en-in-x-end-local")
            }

            // 1. Exact priority match against Google male voices
            for (name in preferredNames) {
                val exact = voices.firstOrNull { it.name.equals(name, ignoreCase = true) }
                if (exact != null) {
                    engine.voice = exact
                    return@runCatching
                }
            }

            // 2. Fallback heuristic: matching locale + male name tokens
            val matchingLocale = voices.filter { voice ->
                voice.locale.language.equals(langCode, ignoreCase = true)
            }
            val maleCandidate = matchingLocale
                .filter { voice ->
                    val n = voice.name.lowercase(Locale.ROOT)
                    n.contains("male") && !n.contains("female") ||
                        n.contains("m0") || n.contains("-hie-") || n.contains("-hid-") ||
                        n.contains("-ene-") || n.contains("-end-")
                }
                .sortedByDescending { it.name.contains("network", ignoreCase = true) }
                .firstOrNull()

            if (maleCandidate != null) {
                engine.voice = maleCandidate
            }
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
        beepSuppressor.restore()
        overlayAlpha = 0f
        lifecycleScope.launch {
            delay(180L)
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun destroyRecognizer() {
        val ref = speechRecognizer ?: return
        speechRecognizer = null
        runCatching {
            ref.stopListening()
            ref.cancel()
            ref.destroy()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        silenceTimerJob?.cancel()
        autoCloseJob?.cancel()
        destroyRecognizer()
        beepSuppressor.restore()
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
        animationSpec = tween(180),
        label = "overlay_fade"
    )
    // Smooth RMS strictly for internal liquid wave amplitude (orb itself never scales/moves)
    val smoothRms by animateFloatAsState(
        targetValue = when (state) {
            is VoiceUiState.Listening -> rmsLevel
            is VoiceUiState.Processing -> 0.45f
            is VoiceUiState.Success -> 0.22f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "liquid_rms"
    )

    val waveTransition = rememberInfiniteTransition(label = "liquid_phase")
    val wavePhase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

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
            .padding(bottom = 36.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {} // absorb clicks on orb column
            )
        ) {
            // Compact dark translucent speech-feedback pill right above the orb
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

            // Sleek, compact, 100% STATIONARY 68.dp Circular "CM" Orb with drop shadow
            // (NO outer ring, NO scaling, NO shaking — internal liquid wave only)
            Surface(
                shape = CircleShape,
                color = Color.White,
                shadowElevation = 14.dp,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .size(68.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOrbClick
                    )
                    .semantics { contentDescription = "CM Alarm Voice Orb" }
                    .testTag("voice_cm_orb")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0xFFFFFFFF),
                                    0.42f to Color(0xFFEBF5FF),
                                    0.78f to Color(0xFF90CAF9),
                                    1.0f to Color(0xFF4DA6FF)
                                )
                            )
                        )
                ) {
                    // Internal smooth liquid wave clipped strictly inside the circular Surface
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val amp = (h * 0.085f) * smoothRms

                        // Back soft sky-blue wave
                        val backLevel = h * (0.64f - smoothRms * 0.14f)
                        val backPath = Path().apply {
                            moveTo(0f, h)
                            lineTo(0f, backLevel)
                            val steps = 32
                            for (i in 0..steps) {
                                val x = (i.toFloat() / steps) * w
                                val theta = (x / w) * 2.0 * PI + wavePhase * 1.1 + 1.1
                                val y = backLevel + (sin(theta) * amp * 0.9f).toFloat()
                                lineTo(x, y)
                            }
                            lineTo(w, h)
                            close()
                        }
                        drawPath(
                            path = backPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF4DA6FF).copy(alpha = 0.55f),
                                    Color(0xFF1E88E5).copy(alpha = 0.78f)
                                ),
                                startY = backLevel - amp,
                                endY = h
                            )
                        )

                        // Front deeper sky-blue wave
                        val frontLevel = h * (0.70f - smoothRms * 0.11f)
                        val frontPath = Path().apply {
                            moveTo(0f, h)
                            lineTo(0f, frontLevel)
                            val steps = 32
                            for (i in 0..steps) {
                                val x = (i.toFloat() / steps) * w
                                val theta = (x / w) * 2.2 * PI - wavePhase * 1.4
                                val y = frontLevel + (sin(theta) * amp).toFloat()
                                lineTo(x, y)
                            }
                            lineTo(w, h)
                            close()
                        }
                        drawPath(
                            path = frontPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF4DA6FF).copy(alpha = 0.85f),
                                    Color(0xFF1E88E5)
                                ),
                                startY = frontLevel - amp,
                                endY = h
                            )
                        )

                        // Subtle luminous top-edge highlight inside the orb
                        drawCircle(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.65f), Color.Transparent),
                                startY = 0f,
                                endY = h * 0.45f
                            )
                        )
                    }

                    // Crisp, refined, stationary dark navy "CM" centered over the gradient
                    Text(
                        text = "CM",
                        color = Color(0xFF0D1B2A),
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        letterSpacing = (-0.9).sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
