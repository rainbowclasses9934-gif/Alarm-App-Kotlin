package com.example.voice

import android.content.Intent
import android.os.Build
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Shared SpeechRecognizer intent builder supporting:
 * - Online dual-locale recognition (hi-IN + en-IN)
 * - True offline recognition (EXTRA_PREFER_OFFLINE = true), trying hi-IN first
 *   and retrying en-IN only if the Hindi offline pack is unavailable.
 */
object VoiceRecognizerIntents {

    private const val EXTRA_SUPPORTED_LANGUAGES_LEGACY = "android.speech.extra.EXTRA_SUPPORTED_LANGUAGES"
    private const val EXTRA_ADDITIONAL_LANGUAGES_LEGACY = "android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES"

    fun build(
        isOnline: Boolean,
        offlineLanguage: String = "hi-IN",
        silenceLengthMs: Long = 2500L,
        maxResults: Int = 3
    ): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, maxResults)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceLengthMs)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silenceLengthMs)

        if (isOnline) {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(EXTRA_SUPPORTED_LANGUAGES_LEGACY, arrayListOf("hi-IN", "en-IN"))
            putExtra(EXTRA_ADDITIONAL_LANGUAGES_LEGACY, arrayOf("hi-IN", "en-IN", "en-US"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_HIGH_PRECISION)
            }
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
}
