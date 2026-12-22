package com.example.voice

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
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
import kotlin.math.cos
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
    private var hasGenuineSpeech = false
    private var listenStartTimeMs = 0L
    private var speechStartTimeMs = 0L
    private var isFinishingFlow = false
    private var hasRetriedOfflineEnglish = false
    private var hasRetriedEarlyGlitch = false
    private var pendingStartAfterFocus = false
    private var hasStartedListeningOnce = false
    private val delayedStartRunnable = Runnable { maybeStartAfterFocus() }
    private val restoreBeepRunnable = Runnable { beepSuppressor.restore() }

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
        setFinishOnTouchOutside(false)
        configureFloatingPassThroughWindow()

        tts = TextToSpeech(this, this)

        setContent {
            VoiceOrbOverlay(
                state = uiState,
                rmsLevel = rmsLevel,
                overlayAlpha = overlayAlpha,
                onOrbClick = {
                    when (uiState) {
                        is VoiceUiState.Listening -> finishSmoothly()
                        is VoiceUiState.Error -> {
                            hasRetriedOfflineEnglish = false
                            hasRetriedEarlyGlitch = false
                            startOrRequestPermission()
                        }
                        else -> Unit
                    }
                }
            )
        }

        // Wait for window focus + Quick Settings shade collapse settle delay before starting mic
        pendingStartAfterFocus = true
        mainHandler.postDelayed(delayedStartRunnable, 480L)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && pendingStartAfterFocus && !hasStartedListeningOnce) {
            mainHandler.removeCallbacks(delayedStartRunnable)
            mainHandler.postDelayed(delayedStartRunnable, 220L)
        }
    }

    private fun maybeStartAfterFocus() {
        if (!pendingStartAfterFocus || hasStartedListeningOnce || isFinishingFlow || isFinishing || isDestroyed) return
        pendingStartAfterFocus = false
        hasStartedListeningOnce = true
        startOrRequestPermission()
    }

    override fun onPause() {
        mainHandler.removeCallbacks(delayedStartRunnable)
        mainHandler.removeCallbacks(restoreBeepRunnable)
        beepSuppressor.restore()
        super.onPause()
    }

    /**
     * True edge-to-edge transparent floating overlay window that tightly wraps
     * only the pill + 3D CM orb so outside touches pass cleanly through to the
     * underlying screen/apps and top/bottom system bars remain 100% transparent.
     */
    private fun configureFloatingPassThroughWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        @Suppress("DEPRECATION")
        window.statusBarColor = AndroidColor.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = AndroidColor.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        // Remove any dim or blur completely
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { window.setBackgroundBlurRadius(0) }
        }

        // Full-screen transparent container with SOFT_INPUT_ADJUST_NOTHING so window insets
        // and changing transcript height NEVER shift or jitter the locked CM orb.
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        window.attributes = window.attributes.apply {
            dimAmount = 0f
            flags = (flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()) or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags = flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                blurBehindRadius = 0
            }
        }
    }

    private fun startOrRequestPermission() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            hasRetriedOfflineEnglish = false
            startVoiceListening(offlineLanguage = "hi-IN")
        } else {
            uiState = VoiceUiState.RequestingPermission
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startVoiceListening(offlineLanguage: String = "hi-IN") {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            uiState = VoiceUiState.Error("Speech service unavailable")
            scheduleAutoClose(2000L)
            return
        }

        val isOnline = VoiceAlarmParser.isNetworkAvailable(this)
        speechDetected = false
        hasGenuineSpeech = false
        speechStartTimeMs = 0L
        listenStartTimeMs = System.currentTimeMillis()
        uiState = VoiceUiState.Listening("")
        resetSilenceTimeout()

        mainHandler.removeCallbacks(restoreBeepRunnable)
        destroyRecognizer()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                // Keep streams muted past the start "tun-tun" earcon window (Samsung One UI safe)
                mainHandler.removeCallbacks(restoreBeepRunnable)
                mainHandler.postDelayed(restoreBeepRunnable, 550L)
                // Crisp haptic pulse right when microphone starts listening (no beep)
                window.decorView.performHapticFeedback(
                    HapticFeedbackConstants.VIRTUAL_KEY,
                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                )
            }

            override fun onBeginningOfSpeech() {
                speechDetected = true
                if (speechStartTimeMs == 0L) {
                    speechStartTimeMs = System.currentTimeMillis()
                }
                silenceTimerJob?.cancel()
            }

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 10f).coerceIn(0f, 1f)
                rmsLevel = normalized
                if (normalized > 0.42f && speechStartTimeMs > 0L && (System.currentTimeMillis() - speechStartTimeMs) > 650L) {
                    hasGenuineSpeech = true
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                rmsLevel = 0f
                mainHandler.removeCallbacks(restoreBeepRunnable)
                beepSuppressor.mute()
            }

            override fun onError(error: Int) {
                rmsLevel = 0f
                if (isFinishingFlow) {
                    beepSuppressor.restore()
                    return
                }

                // If offline hi-IN pack is missing/unavailable, silently retry en-IN offline
                if (!isOnline && !hasRetriedOfflineEnglish && VoiceRecognizerIntents.shouldRetryOfflineWithEnglish(error)) {
                    hasRetriedOfflineEnglish = true
                    destroyRecognizer()
                    mainHandler.postDelayed({
                        if (!isFinishingFlow) startVoiceListening(offlineLanguage = "en-IN")
                    }, 220L)
                    return
                }

                // Auto-retry once on transient mic busy/audio glitch or instant false NO_MATCH
                val elapsed = System.currentTimeMillis() - listenStartTimeMs
                val isEarlyFalseNoMatch = error == SpeechRecognizer.ERROR_NO_MATCH && !hasGenuineSpeech && elapsed < 2400L
                if (!hasRetriedEarlyGlitch && !hasGenuineSpeech && (VoiceRecognizerIntents.isTransientStartError(error) || isEarlyFalseNoMatch)) {
                    hasRetriedEarlyGlitch = true
                    destroyRecognizer()
                    mainHandler.postDelayed({
                        if (!isFinishingFlow) startVoiceListening(offlineLanguage = offlineLanguage)
                    }, 280L)
                    return
                }

                mainHandler.removeCallbacks(restoreBeepRunnable)
                mainHandler.postDelayed(restoreBeepRunnable, 380L)

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        if (!hasGenuineSpeech) {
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
                mainHandler.removeCallbacks(restoreBeepRunnable)
                val best = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (best.isEmpty()) {
                    finishSmoothly()
                } else {
                    hasGenuineSpeech = true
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
                    hasGenuineSpeech = true
                    silenceTimerJob?.cancel()
                    uiState = VoiceUiState.Listening(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        // Clean dual-locale intent online; EXTRA_PREFER_OFFLINE with hi-IN -> en-IN fallback offline
        val intent = VoiceRecognizerIntents.build(
            isOnline = isOnline,
            offlineLanguage = offlineLanguage,
            silenceLengthMs = 2500L,
            maxResults = 1
        )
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
            delay(6000L)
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

    /**
     * Natural Hindi pill text including "का" (e.g. "सुबह 8 बजे का अलार्म सेट हुआ").
     */
    private fun formatHindiDisplayTime(hour24: Int, minute: Int): String {
        val period = hindiTimeOfDay(hour24)
        val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
        val minPadded = minute.toString().padStart(2, '0')
        return if (minute == 0) {
            "$period $hour12 बजे का अलार्म सेट हुआ"
        } else {
            "$period $hour12:$minPadded का अलार्म सेट हुआ"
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
        // Ensure media volume is restored right before spoken confirmation
        mainHandler.removeCallbacks(restoreBeepRunnable)
        beepSuppressor.restore()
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
            scheduleAutoClose(8000L)
        } else {
            scheduleAutoClose(2400L)
        }
    }

    private fun selectPreferredMaleVoice(engine: TextToSpeech, langCode: String) {
        runCatching {
            val voices = engine.voices ?: return@runCatching
            val preferredNames = if (langCode == "hi") {
                listOf("hi-in-x-hie-network", "hi-in-x-hid-network", "hi-in-x-hie-local", "hi-in-x-hid-local")
            } else {
                listOf("en-in-x-ene-network", "en-in-x-end-network", "en-in-x-ene-local", "en-in-x-end-local")
            }

            for (name in preferredNames) {
                val exact = voices.firstOrNull { it.name.equals(name, ignoreCase = true) }
                if (exact != null) {
                    engine.voice = exact
                    return@runCatching
                }
            }

            val matchingLocale = voices.filter { voice ->
                voice.locale.language.equals(langCode, ignoreCase = true)
            }
            val maleCandidate = matchingLocale
                .filter { voice ->
                    val n = voice.name.lowercase(Locale.ROOT)
                    (n.contains("male") && !n.contains("female")) ||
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
        mainHandler.removeCallbacks(delayedStartRunnable)
        mainHandler.removeCallbacks(restoreBeepRunnable)
        silenceTimerJob?.cancel()
        autoCloseJob?.cancel()
        destroyRecognizer()
        overlayAlpha = 0f
        lifecycleScope.launch {
            // Brief grace window so closing beep stays suppressed, then always restore volume
            delay(260L)
            beepSuppressor.restore()
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun destroyRecognizer() {
        val ref = speechRecognizer ?: return
        speechRecognizer = null
        runCatching {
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
    onOrbClick: () -> Unit
) {
    val smoothedAlpha by animateFloatAsState(
        targetValue = overlayAlpha,
        animationSpec = tween(180),
        label = "overlay_fade"
    )
    val smoothRms by animateFloatAsState(
        targetValue = when (state) {
            is VoiceUiState.Listening -> rmsLevel
            is VoiceUiState.Processing -> 0.55f
            is VoiceUiState.Success -> 0.25f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "fluid_rms"
    )

    // Continuous phase accumulator so fluid swirl speeds up smoothly when speaking without jumping
    var fluidPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val speed = 0.85f + (smoothRms * 2.6f)
                    fluidPhase = (fluidPhase + dt * speed) % (200f * PI.toFloat())
                }
                lastNanos = frameNanos
            }
        }
    }

    val pillText = when (state) {
        VoiceUiState.RequestingPermission -> "Allow microphone…"
        is VoiceUiState.Listening -> state.partialText.ifBlank { "Listening…" }
        is VoiceUiState.Processing -> state.transcript
        is VoiceUiState.Success -> "${state.message}  •  ${state.badge}"
        is VoiceUiState.Error -> state.message
    }

    // Root full-screen Box: orb and transcript pill are anchored independently so changing
    // pill text height expands upward ONLY and NEVER moves or jitters the CM orb.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(smoothedAlpha)
    ) {
        // Independently bottom-anchored transcript pill above the locked orb (grows upward only)
        Surface(
            shape = CircleShape,
            color = Color(0xD40F172A),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 104.dp, start = 24.dp, end = 24.dp)
                .widthIn(min = 120.dp, max = 320.dp)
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
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        // Tight-rimmed 3D glossy pearl/glass sphere — strictly locked X/Y coordinates at bottom center
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp) // 76dp outer halo with 4dp bottom halo margin -> 68dp orb sits at 20dp!
                .size(76.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOrbClick
                )
                .semantics { contentDescription = "CM Alarm Voice Orb" }
                .testTag("voice_cm_orb")
        ) {
            // 1. Tight, uniform perimeter rim shadow (zero heavy downward drop smudge)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val outerRadius = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.82f to Color(0x38061124),
                            0.94f to Color(0x18061124),
                            1.00f to Color.Transparent
                        ),
                        center = center,
                        radius = outerRadius
                    ),
                    radius = outerRadius,
                    center = center
                )
            }

            // 2. Stationary 68.dp 3D curved sphere with flowing multi-tone aurora/fluid gradient
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val r = size.minDimension / 2f
                    val boost = 0.78f + (smoothRms * 0.22f)

                    // Base silky pearl-white to pale-sky sphere fill
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFFFFF),
                                Color(0xFFEAF7FF),
                                Color(0xFFCAE9FF)
                            ),
                            center = Offset(w * 0.38f, h * 0.30f),
                            radius = r * 1.35f
                        )
                    )

                    // Flowing aurora cloud 1: Soft luminous cyan drifting organically
                    val c1 = Offset(
                        x = w * (0.50f + 0.28f * cos(fluidPhase * 0.9f)),
                        y = h * (0.54f + 0.26f * sin(fluidPhase * 1.15f))
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF67E8F9).copy(alpha = (0.72f * boost).coerceIn(0f, 1f)),
                                Color(0xFF38BDF8).copy(alpha = 0.35f * boost),
                                Color.Transparent
                            ),
                            center = c1,
                            radius = r * (0.95f + smoothRms * 0.14f)
                        )
                    )

                    // Flowing aurora cloud 2: Rich sky blue swirling opposite direction
                    val c2 = Offset(
                        x = w * (0.50f + 0.29f * sin(fluidPhase * 0.75f + 2.1f)),
                        y = h * (0.62f + 0.24f * cos(fluidPhase * 1.05f + 1.3f))
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF4DA6FF).copy(alpha = (0.78f * boost).coerceIn(0f, 1f)),
                                Color(0xFF2563EB).copy(alpha = 0.30f * boost),
                                Color.Transparent
                            ),
                            center = c2,
                            radius = r * (0.92f + smoothRms * 0.16f)
                        )
                    )

                    // Flowing aurora cloud 3: Subtle periwinkle / indigo swirl
                    val c3 = Offset(
                        x = w * (0.48f + 0.26f * cos(fluidPhase * 0.65f + 4.0f)),
                        y = h * (0.46f + 0.28f * sin(fluidPhase * 0.85f + 3.4f))
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF818CF8).copy(alpha = (0.52f * boost).coerceIn(0f, 1f)),
                                Color(0xFF6366F1).copy(alpha = 0.20f * boost),
                                Color.Transparent
                            ),
                            center = c3,
                            radius = r * 0.88f
                        )
                    )

                    // Flowing aurora cloud 4: Luminous pearl-white sheen drifting near top-center
                    val c4 = Offset(
                        x = w * (0.42f + 0.18f * sin(fluidPhase * 1.25f + 0.6f)),
                        y = h * (0.30f + 0.14f * cos(fluidPhase * 0.95f))
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.88f),
                                Color.White.copy(alpha = 0.32f),
                                Color.Transparent
                            ),
                            center = c4,
                            radius = r * 0.78f
                        )
                    )

                    // 3D Spherical depth: subtle inner rim shading around bottom & perimeter
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.66f to Color.Transparent,
                                0.88f to Color(0x2A1E3A8A),
                                1.0f to Color(0x520D1B2A)
                            ),
                            center = Offset(w * 0.48f, h * 0.42f),
                            radius = r * 1.03f
                        )
                    )

                    // Soft bottom-edge inner bounce light for realistic curved glass pearl effect
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.36f), Color.Transparent),
                            center = Offset(w * 0.56f, h * 0.92f),
                            radius = r * 0.52f
                        )
                    )

                    // Top-left glossy specular highlight arc
                    rotate(degrees = -28f, pivot = Offset(w * 0.33f, h * 0.23f)) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.90f),
                                    Color.White.copy(alpha = 0.18f)
                                ),
                                startY = h * 0.13f,
                                endY = h * 0.31f
                            ),
                            topLeft = Offset(w * 0.18f, h * 0.15f),
                            size = Size(w * 0.30f, h * 0.14f),
                            cornerRadius = CornerRadius(r * 0.25f, r * 0.25f)
                        )
                    }

                    // Crisp glass edge perimeter highlight
                    drawCircle(
                        color = Color.White.copy(alpha = 0.65f),
                        radius = r - 0.75.dp.toPx(),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                // Crisp, extra-bold dark midnight-navy "CM" monogram with subtle pearl contrast halo
                Text(
                    text = "CM",
                    style = TextStyle(
                        color = Color(0xFF061124),
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 23.sp,
                        letterSpacing = (-1.0).sp,
                        shadow = Shadow(
                            color = Color.White.copy(alpha = 0.78f),
                            offset = Offset.Zero,
                            blurRadius = 8f
                        )
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
