package com.example.voice

import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Shared SpeechRecognizer intent builder tuned for stable recognition on
 * Samsung One UI and cellular (5G+/VoNR) networks:
 * - Online: clean hi-IN preference with en-IN alternate (avoids unstable
 *   Android 14+ LANGUAGE_SWITCH_HIGH_PRECISION stalls & premature NO_MATCH).
 * - Offline: EXTRA_PREFER_OFFLINE = true, trying hi-IN first and retrying
 *   en-IN silently if the Hindi offline pack is unavailable.
 */
object VoiceRecognizerIntents {

    private const val EXTRA_SUPPORTED_LANGUAGES_LEGACY = "android.speech.extra.EXTRA_SUPPORTED_LANGUAGES"

    fun build(
        isOnline: Boolean,
        offlineLanguage: String = "hi-IN",
        silenceLengthMs: Long = 2500L,
        maxResults: Int = 1
    ): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, maxResults)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceLengthMs)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silenceLengthMs)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)

        if (isOnline) {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(EXTRA_SUPPORTED_LANGUAGES_LEGACY, arrayListOf("hi-IN", "en-IN"))
        } else {
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, offlineLanguage)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, offlineLanguage)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
        }
    }

    fun shouldRetryOfflineWithEnglish(errorCode: Int): Boolean =
        errorCode == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
            errorCode == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
            errorCode == SpeechRecognizer.ERROR_NETWORK

    fun isTransientStartError(errorCode: Int): Boolean =
        errorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
            errorCode == SpeechRecognizer.ERROR_AUDIO ||
            errorCode == SpeechRecognizer.ERROR_CLIENT
}
