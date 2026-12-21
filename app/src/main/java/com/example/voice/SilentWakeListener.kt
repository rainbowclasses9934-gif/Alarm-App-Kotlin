package com.example.voice

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import androidx.core.content.ContextCompat

/**
 * Silently listens for the saved wake phrase for up to 15 seconds when MainActivity resumes.
 * Suppresses Android's SpeechRecognizer start/stop beep sound and cancels immediately
 * on any screen touch/scroll, pause, or 15-second timeout.
 */
class SilentWakeListener(private val activity: Activity) {

    private val handler = Handler(Looper.getMainLooper())
    private val beepSuppressor = AudioBeepSuppressor(activity)

    private var speechRecognizer: SpeechRecognizer? = null
    private var isActive = false
    private var hasTriggered = false
    private var windowDeadlineMs = 0L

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
                // Suppress the stop chime right as speech ends
                if (isActive) beepSuppressor.mute()
            }

            override fun onError(error: Int) {
                if (!isActive || hasTriggered) {
                    stop()
                    return
                }
                beepSuppressor.restore()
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

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
            putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("en-IN", "hi-IN", "en-US"))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }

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

        // Crisp haptic confirmation when the wake phrase opens the CM orb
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
