package com.example.voice

import android.content.Context
import android.content.SharedPreferences

/**
 * Private SharedPreferences store for the user's Gemini API key.
 * Keys are entered strictly by the user in Settings — never hardcoded or bundled.
 */
object VoiceApiKeyStore {
    private const val PREFS_NAME = "cm_alarm_voice_prefs"
    private const val KEY_GEMINI_API = "gemini_api_key"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getApiKey(context: Context): String =
        prefs(context).getString(KEY_GEMINI_API, "")?.trim().orEmpty()

    fun saveApiKey(context: Context, key: String) {
        prefs(context).edit().putString(KEY_GEMINI_API, key.trim()).apply()
    }

    fun clearApiKey(context: Context) {
        prefs(context).edit().remove(KEY_GEMINI_API).apply()
    }

    fun hasApiKey(context: Context): Boolean = getApiKey(context).isNotBlank()
}
