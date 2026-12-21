package com.example.voice

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import androidx.core.content.ContextCompat

/**
 * Silently listens for the saved wake phrase for up to 15 seconds when MainActivity resumes.
 * - Online: dual-locale hi-IN + en-IN recognition so English outputs Latin and Hindi outputs Devanagari.
 * - Offline: EXTRA_PREFER_OFFLINE = true starting with hi-IN, silently retrying en-IN if unavailable.
 * - Suppresses Android's SpeechRecognizer start/stop beep sound and cancels immediately
 *   on any screen touch/scroll, pause, or 15-second timeout.
 */
class SilentWakeListener(private val activity: Activity) {

    private val handler = Handler(Looper.getMainLooper())
    private val beepSuppressor = AudioBeepSuppressor(activity)

    private var speechRecognizer: SpeechRecognizer? = null
    private var isActive = false
    private var hasTriggered = false
    private var windowDeadlineMs = 0L
    private var offlineLang = "hi-IN"
    private var hasRetriedOfflineEnglish = false

    private val timeoutRunnable = Runnable { stop() }

    private val restartRunnable = Runnable {
        if (!isActive || hasTriggered) return@Runnable
        val remaining = windowDeadlineMs - System.currentTimeMillis()
        if (remaining <= 800L) {
            stop()
            return@Runnable
        }
        startSingleCycle()
    }

    fun startIfEligible() {
        if (isActive) return
        if (!VoiceApiKeyStore.isWakePhraseEnabled(activity)) return
        val audioGranted = ContextCompat.checkSelfPermission(
            activity,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!audioGranted) return
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) return

        isActive = true
        hasTriggered = false
        offlineLang = "hi-IN"
        hasRetriedOfflineEnglish = false
        windowDeadlineMs = System.currentTimeMillis() + LISTEN_WINDOW_MS
        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, LISTEN_WINDOW_MS)
        startSingleCycle()
    }

    fun stop() {
        if (!isActive && speechRecognizer == null) {
            beepSuppressor.restore()
            return
        }
        isActive = false
        handler.removeCallbacks(timeoutRunnable)
        handler.removeCallbacks(restartRunnable)
        destroyRecognizer()
        beepSuppressor.restore()
    }

    private fun startSingleCycle() {
        if (!isActive || hasTriggered || activity.isFinishing || activity.isDestroyed) {
            stop()
            return
        }
        destroyRecognizer()

        val savedPhrase = VoiceApiKeyStore.getWakePhrase(activity)
        val isOnline = VoiceAlarmParser.isNetworkAvailable(activity)
        val recognizer = SpeechRecognizer.createSpeechRecognizer(activity)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                // Restore system/notification volume right after the start beep window passes
                handler.postDelayed({ beepSuppressor.restore() }, 180L)
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (isActive) beepSuppressor.mute()
            }

            override fun onError(error: Int) {
                if (!isActive || hasTriggered) {
                    stop()
                    return
                }
                beepSuppressor.restore()

                // Offline hi-IN pack missing/unavailable -> silently retry en-IN offline
                if (!isOnline && !hasRetriedOfflineEnglish && VoiceRecognizerIntents.shouldRetryOfflineWithEnglish(error)) {
                    hasRetriedOfflineEnglish = true
                    offlineLang = "en-IN"
                    handler.postDelayed(restartRunnable, 120L)
                    return
                }

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        if (System.currentTimeMillis() + 900L < windowDeadlineMs) {
                            handler.postDelayed(restartRunnable, 150L)
                        } else {
                            stop()
                        }
                    }
                    else -> stop()
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (!isActive || hasTriggered) return
                val candidates = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty()
                if (candidates.any { WakePhraseMatcher.matches(it, savedPhrase) }) {
                    triggerVoiceOrb()
                }
            }

            override fun onResults(results: Bundle?) {
                if (!isActive || hasTriggered) return
                val candidates = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty()
                if (candidates.any { WakePhraseMatcher.matches(it, savedPhrase) }) {
                    triggerVoiceOrb()
                } else if (System.currentTimeMillis() + 900L < windowDeadlineMs) {
                    beepSuppressor.restore()
                    handler.postDelayed(restartRunnable, 150L)
                } else {
                    stop()
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = VoiceRecognizerIntents.build(
            isOnline = isOnline,
            offlineLanguage = offlineLang,
            silenceLengthMs = 1500L,
            maxResults = 3
        )

        beepSuppressor.mute()
        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            stop()
        }
    }

    private fun triggerVoiceOrb() {
        if (hasTriggered) return
        hasTriggered = true
        stop()

        // Crisp haptic pulse when the wake phrase opens the CM orb
        activity.window.decorView.performHapticFeedback(
            HapticFeedbackConstants.VIRTUAL_KEY,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
        val launchIntent = Intent(activity, VoiceAlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        activity.startActivity(launchIntent)
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(0, 0)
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

    companion object {
        const val LISTEN_WINDOW_MS = 15_000L
    }
}
