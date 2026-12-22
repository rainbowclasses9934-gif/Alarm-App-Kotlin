package com.example.voice

import android.content.Context
import android.content.SharedPreferences

/**
 * Single private SharedPreferences store shared between the Smart (CM) tab,
 * the silent foreground wake-phrase listener, and VoiceAlarmActivity.
 * Gemini API keys are strictly user-entered and trimmed on both save and read.
 */
object VoiceApiKeyStore {
    const val PREFS_NAME = "cm_alarm_voice_prefs"
    const val KEY_GEMINI_API = "gemini_api_key"
    const val KEY_CACHED_MODEL_PATH = "cached_gemini_model_path"
    const val KEY_WAKE_PHRASE_ENABLED = "wake_phrase_enabled"
    const val KEY_WAKE_PHRASE_TEXT = "wake_phrase_text"
    const val DEFAULT_WAKE_PHRASE = "Hello CM Alarm"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getApiKey(context: Context): String =
        prefs(context).getString(KEY_GEMINI_API, "")?.trim().orEmpty()

    fun saveApiKey(context: Context, key: String) {
        val trimmed = key.trim()
        val previous = getApiKey(context)
        prefs(context).edit().apply {
            putString(KEY_GEMINI_API, trimmed)
            // Clear cached model when the API key changes so the new key rediscovers its active model
            if (trimmed != previous) {
                remove(KEY_CACHED_MODEL_PATH)
            }
            apply()
        }
    }

    fun clearApiKey(context: Context) {
        prefs(context).edit()
            .remove(KEY_GEMINI_API)
            .remove(KEY_CACHED_MODEL_PATH)
            .apply()
    }

    fun hasApiKey(context: Context): Boolean = getApiKey(context).isNotBlank()

    fun getCachedModelPath(context: Context): String =
        prefs(context).getString(KEY_CACHED_MODEL_PATH, "")?.trim().orEmpty()

    fun saveCachedModelPath(context: Context, modelPath: String) {
        val clean = modelPath.trim()
        if (clean.isEmpty()) return
        prefs(context).edit().putString(KEY_CACHED_MODEL_PATH, clean).apply()
    }

    fun clearCachedModelPath(context: Context) {
        prefs(context).edit().remove(KEY_CACHED_MODEL_PATH).apply()
    }

    fun isWakePhraseEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WAKE_PHRASE_ENABLED, false)

    fun setWakePhraseEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_WAKE_PHRASE_ENABLED, enabled).apply()
    }

    fun getWakePhrase(context: Context): String =
        prefs(context).getString(KEY_WAKE_PHRASE_TEXT, DEFAULT_WAKE_PHRASE)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_WAKE_PHRASE

    fun saveWakePhrase(context: Context, phrase: String) {
        val cleaned = phrase.trim().ifEmpty { DEFAULT_WAKE_PHRASE }
        prefs(context).edit().putString(KEY_WAKE_PHRASE_TEXT, cleaned).apply()
    }
}
